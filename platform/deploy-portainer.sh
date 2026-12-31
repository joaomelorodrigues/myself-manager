#!/usr/bin/env bash
#
# Deploys the Myself Manager platform to a Docker host through Portainer's API, as the stack "myself-manager": builds
# the images there (so the computer's CPU doesn't matter), then creates or updates the stack.
#
#   platform/deploy-portainer.sh             everything
#   platform/deploy-portainer.sh api         builds only the images of the services named
#   CHECK_ONLY=1 platform/deploy-portainer.sh   checks the settings and the host; changes nothing
#
# It reads, none of them in git:
#   deploy.env          PORTAINER_URL
#   .env.production     the platform's settings (see .env.example); they become the stack's variables.
#                       DATA_DIR is a folder on the host, in one that is there already.
#   ~/.portainer-token  an access token (Portainer → My account → Access tokens), or $PORTAINER_TOKEN

set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
STACK=myself-manager
SERVICES="${*:-website db keycloak api}"

if [[ -r "$HERE/deploy.env" ]]; then
  set -a; . "$HERE/deploy.env"; set +a
fi
: "${PORTAINER_URL:?Set PORTAINER_URL in platform/deploy.env}"
. "$HERE/settings.sh"
DATA_DIR="$(setting DATA_DIR)"
if [[ ! "$DATA_DIR" =~ ^/[^/:]+/[^:]+[^/:]$ ]]; then
  echo "DATA_DIR must be a full path on the host, not '${DATA_DIR}'" >&2
  exit 1
fi
if [[ -z "${PORTAINER_TOKEN:-}" && -r "$HOME/.portainer-token" ]]; then
  PORTAINER_TOKEN="$(<"$HOME/.portainer-token")"
fi
: "${PORTAINER_TOKEN:?Set PORTAINER_TOKEN, or save it in ~/.portainer-token}"
command -v jq >/dev/null || { echo "This needs jq." >&2; exit 1; }

# The token goes in through a file descriptor, not the command line, where other programs would see it.
api() { curl -sSk --fail-with-body -H @<(printf 'X-API-Key: %s' "$PORTAINER_TOKEN") "$@"; }

ENDPOINT="$(api "$PORTAINER_URL/api/endpoints" | jq -r 'first(.[] | select(.Type == 1 or .Type == 2) | .Id) // empty')"
[[ -n "$ENDPOINT" ]] || { echo "Portainer has no Docker environment." >&2; exit 1; }
DOCKER="$PORTAINER_URL/api/endpoints/$ENDPOINT/docker"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

containers() { api "$DOCKER/containers/json?all=1"; }

echo "→ Checking the host"
api "$DOCKER/version" | jq -r '"  Docker \(.Version), \(.Arch)"'
for name in SITE_PORT API_PORT AUTH_PORT; do
  port="$(setting "$name")"
  [[ "$port" =~ ^[0-9]+$ ]] || { echo "${name} is not set to a port in .env.production" >&2; exit 1; }
  owner="$(containers | jq -r --argjson port "$port" --arg stack "$STACK" \
    'first(.[] | select(.Labels["com.docker.compose.project"] != $stack) | select(any(.Ports[]?; .PublicPort == $port)) | .Names[0]) // empty')"
  [[ -z "$owner" ]] || { echo "${name} ${port} is taken by ${owner#/}" >&2; exit 1; }
done
STACK_ID="$(api "$PORTAINER_URL/api/stacks" | jq -r --arg name "$STACK" --argjson ep "$ENDPOINT" 'first(.[] | select(.Name == $name and .EndpointId == $ep) | .Id) // empty')"
echo "  the ports are free; the stack ${STACK} $([[ -n "$STACK_ID" ]] && echo "is there and will be updated" || echo "will be made")"
if [[ -n "${CHECK_ONLY:-}" ]]; then
  echo "✓ Checked; nothing changed."
  exit 0
fi

# build <image> <context, from the repository's root> <Dockerfile, in it> <files, in it…>
build() {
  local image="$1" context="$ROOT/$2" dockerfile="$3" code
  shift 3
  echo "→ Building ${image}"
  # The images it starts from, brought first: over the API, BuildKit only builds from those that are there.
  sed -nE 's/^FROM +(--[^ ]+ +)*([^ ]+).*/\2/p' "$context/$dockerfile" | sort -u > "$TMP/bases"
  while read -r base; do
    api -N -X POST -o "$TMP/pull.log" "$DOCKER/images/create?fromImage=$(jq -rn --arg i "$base" '$i | @uri')" </dev/null
    if jq -e 'select(.errorDetail)' "$TMP/pull.log" >/dev/null; then
      echo "${base} couldn't be brought: $(jq -r 'select(.errorDetail) | .errorDetail.message' "$TMP/pull.log")" >&2; exit 1
    fi
  done < "$TMP/bases"
  # The files git knows, and new ones it doesn't ignore.
  (cd "$context" && git ls-files -z --cached --others --exclude-standard -- "$@" \
    | while IFS= read -r -d '' f; do [[ -e "$f" ]] && printf '%s\0' "$f"; done \
    | COPYFILE_DISABLE=1 tar --null --no-xattrs -T - -czf -) > "$TMP/context.tar.gz"
  # version=2 is BuildKit, which the api's Dockerfile needs for its cache.
  api -N -X POST -H 'Content-Type: application/x-tar' --data-binary @"$TMP/context.tar.gz" -o "$TMP/build.log" \
    "$DOCKER/build?version=2&t=${image}:latest&dockerfile=${dockerfile}&labels=%7B%22com.docker.compose.project%22%3A%22${STACK}%22%7D" \
    || { echo "The build of ${image} was refused:" >&2; tail -c 2000 "$TMP/build.log" >&2; exit 1; }
  if jq -e 'select(.errorDetail)' "$TMP/build.log" >/dev/null || ! jq -e 'select(.id == "moby.image.id")' "$TMP/build.log" >/dev/null; then
    echo "The build of ${image} failed:" >&2
    # What it wrote is in BuildKit's own format: the readable lines of it.
    jq -r 'select(.id == "moby.buildkit.trace") | .aux' "$TMP/build.log" | while read -r line; do base64 -d <<<"$line" 2>/dev/null; done | strings -n 8 | tail -40 >&2
    jq -r 'select(.errorDetail) | .errorDetail.message' "$TMP/build.log" >&2
    exit 1
  fi
}
for service in $SERVICES; do
  case "$service" in
    website) build myself-manager-website apps/site Dockerfile . ;;
    db) build myself-manager-db apps/server/db Dockerfile . ;;
    keycloak) build myself-manager-keycloak apps/server/keycloak Dockerfile . ;;
    api) build myself-manager-server . apps/server/Dockerfile gradlew gradle libs/sharelink/src/commonMain modules/workout/src/commonMain/composeResources/files/catalog/exercises.json apps/server ;;
    *) echo "No image to build for '${service}': website, db, keycloak, api" >&2; exit 1 ;;
  esac
done

echo "→ Making the data's folders in ${DATA_DIR}"
# Not every Docker makes the folder of a bind mount (Synology's doesn't).
MAKER="$(jq -n --arg parent "$(dirname "$DATA_DIR")" --arg name "$(basename "$DATA_DIR")" '{
    Image: "myself-manager-db:latest", Entrypoint: ["mkdir", "-p", "/host/\($name)/postgres", "/host/\($name)/minio", "/host/\($name)/backups"], Cmd: [],
    HostConfig: {Binds: ["\($parent):/host"], NetworkMode: "none"}
  }' | api -X POST -H 'Content-Type: application/json' -d @- "$DOCKER/containers/create" | jq -r .Id)"
api -X POST "$DOCKER/containers/$MAKER/start"
made="$(api -X POST "$DOCKER/containers/$MAKER/wait" | jq -r .StatusCode)"
api -X DELETE "$DOCKER/containers/$MAKER?force=true"
[[ "$made" == 0 ]] || { echo "The folders couldn't be made: is $(dirname "$DATA_DIR") on the host?" >&2; exit 1; }

# The settings as the stack's variables, from the file, so that no secret is on a command line.
jq -Rn '[inputs | select(test("^[A-Z][A-Z0-9_]*=")) | capture("^(?<name>[^=]+)=(?<value>.*)$") | select(.value != "")]' "$ENV_FILE" > "$TMP/env.json"
# Portainer has no code to build from, and the images are there by now: the same stack, without its builds.
awk '/^    build:/ {inside = 1; next} inside && /^      / {next} {inside = 0; print}' "$HERE/docker-compose.yml" > "$TMP/stack.yml"
if [[ -z "$STACK_ID" ]]; then
  echo "→ Making the stack ${STACK}"
  request=(-X POST "$PORTAINER_URL/api/stacks/create/standalone/string?endpointId=$ENDPOINT")
else
  echo "→ Updating the stack ${STACK}"
  request=(-X PUT "$PORTAINER_URL/api/stacks/$STACK_ID?endpointId=$ENDPOINT")
fi
jq -n --arg name "$STACK" --rawfile file "$TMP/stack.yml" --slurpfile env "$TMP/env.json" \
    '{name: $name, stackFileContent: $file, env: $env[0], prune: true, pullImage: false}' \
  | api -H 'Content-Type: application/json' -d @- -o "$TMP/stack.json" "${request[@]}" \
  || { echo "Portainer refused the stack: $(jq -r '.details // .message // .' "$TMP/stack.json")" >&2; exit 1; }

STACK_ID="$(jq -r .Id "$TMP/stack.json")"

echo "→ Waiting for it to be ready"
deadline=$((SECONDS + 600))
while :; do
  api "$PORTAINER_URL/api/stacks/$STACK_ID" > "$TMP/state.json"
  error="$(jq -r 'select(.Status == 4) | .DeploymentStatus[-1].Message // "no reason given"' "$TMP/state.json")"
  [[ -z "$error" ]] || { echo "Portainer couldn't start the stack: ${error}" >&2; exit 1; }
  containers | jq -c --arg stack "$STACK" '[.[] | select(.Labels["com.docker.compose.project"] == $stack) | {name: .Labels["com.docker.compose.service"], image: .Image, id: .ImageID, state: .State, status: .Status}]' > "$TMP/now.json"
  # Each is healthy (the backup, which has no check, is running), and "folders" did its work.
  waiting="$(jq -r '.[] | select((.status | test("\\(healthy\\)|^Exited \\(0\\)")) or (.name == "backup" and .state == "running") | not) | "\(.name): \(.status)"' "$TMP/now.json")"
  # Until Portainer is done (1), these are still the containers from before.
  if [[ -z "$waiting" ]] && jq -e '.Status == 1' "$TMP/state.json" >/dev/null && (( $(jq length "$TMP/now.json") >= 7 )); then break; fi
  if (( SECONDS > deadline )); then
    echo "Not ready after 10 minutes. See their logs in Portainer:" >&2
    echo "${waiting:-$(cat "$TMP/now.json")}" >&2
    exit 1
  fi
  sleep 5
done
for service in $SERVICES; do
  image="myself-manager-${service/api/server}:latest"
  newest="$(api "$DOCKER/images/$image/json" | jq -r .Id)"
  jq -e --arg name "$service" --arg id "$newest" 'any(.[]; .name == $name and .id == $id)' "$TMP/now.json" >/dev/null \
    || { echo "${service} still runs its old image: recreate it in Portainer." >&2; exit 1; }
done
jq -r '.[] | "  \(.name): \(.status)"' "$TMP/now.json"
api -X POST "$DOCKER/images/prune?filters=%7B%22dangling%22%3A%5B%22true%22%5D%2C%22label%22%3A%5B%22com.docker.compose.project%3D${STACK}%22%5D%7D" -o /dev/null

echo "→ Checking it from here"
while read -r url expected; do
  got="$(curl -s --max-time 15 "$url" || true)"
  if [[ "$got" == *"$expected"* ]]; then echo "  ${url} answers"; else echo "  ${url} doesn't answer yet: its DNS record or the proxy's host for it may not be there. See platform/README.md."; fi
done <<EOF
$(setting SITE_URL)/ <title>
$(setting API_URL)/health {"status":"ok"}
$(setting AUTH_URL)/realms/myself-manager/.well-known/openid-configuration "issuer":"$(setting AUTH_URL)/realms/myself-manager"
EOF
echo "✓ The platform is deployed"

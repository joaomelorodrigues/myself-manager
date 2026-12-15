#!/usr/bin/env bash
#
# Publishes the Myself Server on the NAS through the Portainer API, as the stack "myself-server":
# the api, Keycloak, PostgreSQL and the daily dump. It is the same apps/server/docker-compose.yml as on the Mac.
#
# Use:
#   apps/server/deploy-portainer.sh                 build and publish
#   CHECK_ONLY=1 apps/server/deploy-portainer.sh    only check the token, Portainer, the ports and the settings; changes nothing
#
# What it does:
#   1. builds the api (./gradlew :server:installDist);
#   2. packs apps/server/, apps/server/db/ and apps/server/keycloak/ and builds the images myself-server, myself-db
#      and myself-keycloak on the NAS itself, so the Mac's architecture doesn't matter;
#   3. creates the stack the first time, or updates it after that, with the variables of
#      apps/server/.env.production (see apps/server/env.example);
#   4. waits until the api and Keycloak are healthy.
#
# The Portainer token comes from $PORTAINER_TOKEN or ~/.portainer-token. apps/server/.env.production
# (not in git) has PORTAINER_URL and every variable of apps/server/env.example. The VPN must be on, and jq installed.
# The script makes DATA_DIR's folders (everything the stack keeps, the backups too): no folder to make first.

set -euo pipefail

STACK="${STACK:-myself-server}"
IMAGES=(myself-server:latest myself-db:latest myself-keycloak:latest)

SERVER_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT_DIR="$(cd "$SERVER_DIR/../.." && pwd)"
ENV_FILE="$SERVER_DIR/.env.production"
[[ -f "$ENV_FILE" ]] || { echo "apps/server/.env.production is missing: copy apps/server/env.example and fill it in" >&2; exit 1; }
set -a; source "$ENV_FILE"; set +a

: "${PORTAINER_URL:?Set PORTAINER_URL in apps/server/.env.production}"
for name in PUBLIC_URL AUTH_URL API_PORT AUTH_PORT DATA_DIR APP_UID APP_GID \
            POSTGRES_PASSWORD MYSELF_DB_PASSWORD KEYCLOAK_DB_PASSWORD KEYCLOAK_ADMIN KEYCLOAK_ADMIN_PASSWORD \
            MINIO_ROOT_USER MINIO_ROOT_PASSWORD; do
  [[ -n "${!name:-}" ]] || { echo "Set ${name} in apps/server/.env.production" >&2; exit 1; }
done
for name in POSTGRES_PASSWORD MYSELF_DB_PASSWORD KEYCLOAK_DB_PASSWORD KEYCLOAK_ADMIN_PASSWORD MINIO_ROOT_PASSWORD; do
  [[ "${!name}" != "change-me" && "${!name}" =~ ^[A-Za-z0-9]{16,}$ ]] || { echo "${name} must be 16 or more letters and digits" >&2; exit 1; }
done
[[ "$DATA_DIR" == /* && "$DATA_DIR" != */homes/* ]] || { echo "DATA_DIR must be an absolute path on the NAS, outside /homes" >&2; exit 1; }
# Keycloak answers only on HTTPS, with the stack's own certificate (the certs service).
[[ "$AUTH_URL" == https://* ]] || { echo "AUTH_URL must be https:// (Keycloak serves HTTPS with the stack's own certificate): see \"Keycloak on HTTPS\" in apps/server/README.md" >&2; exit 1; }

if [[ -z "${PORTAINER_TOKEN:-}" && -r "$HOME/.portainer-token" ]]; then
  PORTAINER_TOKEN="$(<"$HOME/.portainer-token")"
fi
: "${PORTAINER_TOKEN:?Set PORTAINER_TOKEN or keep it in ~/.portainer-token (Portainer → My account → Access tokens)}"
command -v jq >/dev/null || { echo "jq is missing (brew install jq)" >&2; exit 1; }

api() {
  # -k: Portainer uses a self-signed certificate.
  curl -sSk -H "X-API-Key: ${PORTAINER_TOKEN}" "$@"
}

if [[ -z "${PORTAINER_ENDPOINT_ID:-}" ]]; then
  PORTAINER_ENDPOINT_ID="$(api "${PORTAINER_URL}/api/endpoints" | jq -r 'first(.[] | select(.Type == 1 or .Type == 2) | .Id)')"
  [[ -n "$PORTAINER_ENDPOINT_ID" && "$PORTAINER_ENDPOINT_ID" != "null" ]] || { echo "No Docker environment found in Portainer (is the VPN on?)" >&2; exit 1; }
fi
DOCKER="${PORTAINER_URL}/api/endpoints/${PORTAINER_ENDPOINT_ID}/docker"

# Refuse a port another stack's container already publishes.
for port in "$API_PORT" "$AUTH_PORT"; do
  owner="$(api "${DOCKER}/containers/json?all=1" | jq -r --argjson port "$port" --arg stack "$STACK" \
    'first(.[] | select(.Labels["com.docker.compose.project"] != $stack) | select(any(.Ports[]?; .PublicPort == $port)) | .Names[0]) // empty')"
  [[ -z "$owner" ]] || { echo "The port ${port} is already used by the container ${owner#/}. Choose another in apps/server/.env.production." >&2; exit 1; }
done

STACK_ID="$(api "${PORTAINER_URL}/api/stacks" | jq -r --arg name "$STACK" --argjson ep "$PORTAINER_ENDPOINT_ID" \
  'first(.[] | select(.Name == $name and .EndpointId == $ep) | .Id) // empty')"

if [[ "${CHECK_ONLY:-}" == "1" ]]; then
  echo "✓ Check OK: Portainer answers (environment ${PORTAINER_ENDPOINT_ID}), the ports ${API_PORT} and ${AUTH_PORT} are free, the settings are complete."
  echo "  Stack ${STACK}: $([[ -n "$STACK_ID" ]] && echo "exists (id ${STACK_ID}), will be updated" || echo 'does not exist yet, will be created')"
  echo "  The api at ${PUBLIC_URL}, Keycloak at ${AUTH_URL}"
  exit 0
fi

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

echo "→ Building the api"
(cd "$ROOT_DIR" && ./gradlew -q :server:installDist)

# Without macOS extended attributes (e.g. com.apple.provenance): the Docker builder
# refuses them with "lsetxattr ... operation not supported".
TAR_NO_META=(--no-xattrs)
tar --version 2>/dev/null | grep -q bsdtar && TAR_NO_META+=(--no-mac-metadata --no-acls --no-fflags)
pack() { # tar name, folder, entries…
  local name="$1" dir="$2"; shift 2
  COPYFILE_DISABLE=1 tar -C "$dir" -czf "$TMP/$name.tar.gz" "${TAR_NO_META[@]}" --exclude=.DS_Store "$@"
}
pack api "$SERVER_DIR" Dockerfile build/install/myself-server
pack db "$SERVER_DIR/db" Dockerfile init.sh backup.sh certs.sh
pack keycloak "$SERVER_DIR/keycloak" Dockerfile myself-realm.json themes

build() { # tar name, image
  echo "→ Building the image $2 on the NAS"
  local log="$TMP/$1.log"
  api -N -X POST -H "Content-Type: application/x-tar" --data-binary @"$TMP/$1.tar.gz" \
    "${DOCKER}/build?t=$2&dockerfile=Dockerfile&pull=1&rm=1&forcerm=1" > "$log"
  if grep -q '"errorDetail"' "$log" || ! grep -q "Successfully tagged $2" "$log"; then
    echo "The build of $2 failed. Last lines:" >&2
    jq -rj '.stream // .error // empty' "$log" 2>/dev/null | tail -30 >&2 || tail -c 3000 "$log" >&2
    exit 1
  fi
}
build api myself-server:latest
build db myself-db:latest
build keycloak myself-keycloak:latest

# Synology's Docker doesn't make a missing bind mount's folder, as plain Docker does: make DATA_DIR's
# folders first, from a container that only runs mkdir and goes.
make_folders() {
  local top body id code
  top="/$(cut -d/ -f2 <<<"$DATA_DIR")"
  body="$(jq -n --arg top "$top" --arg dir "/host${DATA_DIR}" \
    '{Image: "myself-db:latest", Entrypoint: ["mkdir", "-p"],
      Cmd: [($dir + "/postgres"), ($dir + "/minio"), ($dir + "/certs"), ($dir + "/backups")],
      HostConfig: {Binds: ["\($top):/host\($top)"]}}')"
  id="$(api -X POST -H "Content-Type: application/json" "${DOCKER}/containers/create" -d "$body" | jq -r '.Id // empty')"
  [[ -n "$id" ]] || { echo "Couldn't make the container that makes ${DATA_DIR}'s folders" >&2; exit 1; }
  api -X POST "${DOCKER}/containers/${id}/start" -o /dev/null
  code="$(api -X POST "${DOCKER}/containers/${id}/wait" | jq -r '.StatusCode')"
  api -X DELETE "${DOCKER}/containers/${id}?force=true" -o /dev/null
  [[ "$code" == "0" ]] || { echo "Making ${DATA_DIR}'s folders failed (exit ${code})" >&2; exit 1; }
}
echo "→ Making ${DATA_DIR}'s folders"
make_folders

# The stack's variables (interpolated into docker-compose.yml by Portainer).
STACK_ENV="$(jq -n \
  --arg PUBLIC_URL "$PUBLIC_URL" --arg AUTH_URL "$AUTH_URL" --arg API_PORT "$API_PORT" --arg AUTH_PORT "$AUTH_PORT" \
  --arg DATA_DIR "$DATA_DIR" --arg CERT_NAMES "${CERT_NAMES:-}" \
  --arg APP_UID "$APP_UID" --arg APP_GID "$APP_GID" \
  --arg POSTGRES_PASSWORD "$POSTGRES_PASSWORD" --arg MYSELF_DB_PASSWORD "$MYSELF_DB_PASSWORD" --arg KEYCLOAK_DB_PASSWORD "$KEYCLOAK_DB_PASSWORD" \
  --arg KEYCLOAK_ADMIN "$KEYCLOAK_ADMIN" --arg KEYCLOAK_ADMIN_PASSWORD "$KEYCLOAK_ADMIN_PASSWORD" \
  --arg MINIO_ROOT_USER "$MINIO_ROOT_USER" --arg MINIO_ROOT_PASSWORD "$MINIO_ROOT_PASSWORD" \
  --arg TZ "${TZ:-Europe/Lisbon}" --arg KEEP_DAYS "${KEEP_DAYS:-14}" \
  '$ARGS.named | to_entries | map({name: .key, value: .value}) + [{name: "BIND", value: "0.0.0.0"}]')"

stack_request() { # method, URL; JSON body on stdin
  local res
  res="$(api -X "$1" -H "Content-Type: application/json" "$2" -d @-)"
  if ! jq -e '.Id' >/dev/null 2>&1 <<<"$res"; then
    echo "Portainer refused the stack: $(jq -r '.details // .message // .' <<<"$res" 2>/dev/null || echo "$res")" >&2
    exit 1
  fi
  jq -r '.Id' <<<"$res"
}

# Portainer applies the stack in the background: the request answers with the stack
# in state 3 (applying) before docker compose has made the containers.
wait_stack() {
  local deadline=$((SECONDS + 900)) st=""
  while (( SECONDS < deadline )); do
    st="$(api "${PORTAINER_URL}/api/stacks/${STACK_ID}" | jq -r '.Status // empty' || true)"
    [[ -n "$st" && "$st" != "3" ]] && break
    sleep 3
  done
  [[ "$st" == "1" ]] || { echo "Portainer didn't finish applying the stack (state '${st}'). See the stack ${STACK} in Portainer." >&2; exit 1; }
}

deploy_stack() {
  if [[ -z "$STACK_ID" ]]; then
    echo "→ Creating the stack ${STACK}"
    STACK_ID="$(jq -n --arg name "$STACK" --rawfile file "$SERVER_DIR/docker-compose.yml" --argjson env "$STACK_ENV" \
      '{name: $name, stackFileContent: $file, env: $env}' |
      stack_request POST "${PORTAINER_URL}/api/stacks/create/standalone/string?endpointId=${PORTAINER_ENDPOINT_ID}")"
  else
    echo "→ Updating the stack ${STACK} (id ${STACK_ID})"
    jq -n --rawfile file "$SERVER_DIR/docker-compose.yml" --argjson env "$STACK_ENV" \
      '{stackFileContent: $file, env: $env, prune: true, pullImage: false}' |
      stack_request PUT "${PORTAINER_URL}/api/stacks/${STACK_ID}?endpointId=${PORTAINER_ENDPOINT_ID}" >/dev/null
  fi
  wait_stack
}

container() { # service → this stack's container id
  local filters
  filters="$(jq -rn --arg p "$STACK" --arg s "$1" '{label: ["com.docker.compose.project=\($p)", "com.docker.compose.service=\($s)"]} | @uri')"
  api "${DOCKER}/containers/json?all=1&filters=${filters}" | jq -r 'first(.[].Id) // empty'
}

image_of() { api "${DOCKER}/images/$1/json" | jq -r '.Id'; }

deploy_stack
# docker compose only recreates a container when its image tag changed: recreate those that
# still run an older build of the same tag.
stale=0
for pair in api:myself-server:latest keycloak:myself-keycloak:latest db:myself-db:latest backup:myself-db:latest certs:myself-db:latest; do
  service="${pair%%:*}"; image="${pair#*:}"
  id="$(container "$service")"
  if [[ -n "$id" && "$(api "${DOCKER}/containers/${id}/json" | jq -r '.Image')" != "$(image_of "$image")" ]]; then
    echo "→ ${service} still runs the previous image; recreating it"
    api -X DELETE "${DOCKER}/containers/${id}?force=true" -o /dev/null
    stale=1
  fi
done
(( stale == 0 )) || deploy_stack

echo "→ Removing old untagged images"
api -X POST "${DOCKER}/images/prune?filters=%7B%22dangling%22%3A%5B%22true%22%5D%7D" -o /dev/null || true

echo "→ Waiting for Keycloak and the api"
deadline=$((SECONDS + 420)); states=""
while (( SECONDS < deadline )); do
  states=""
  for service in keycloak api; do
    id="$(container "$service" || true)"
    states+="${service}=$([[ -n "$id" ]] && api "${DOCKER}/containers/${id}/json" | jq -r '.State.Health.Status // .State.Status' || echo missing) "
  done
  [[ "$states" == "keycloak=healthy api=healthy " ]] && break
  sleep 5
done
if [[ "$states" == "keycloak=healthy api=healthy " ]]; then
  echo "✓ Published. The api answers at ${PUBLIC_URL}, Keycloak at ${AUTH_URL} (console: ${AUTH_URL}/admin)."
else
  echo "The stack started but is not healthy after 7 min (${states}). See the logs in Portainer: stack ${STACK}." >&2
  exit 1
fi

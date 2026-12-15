#!/usr/bin/env bash
#
# Publishes the Myself landing page on the NAS through the Portainer API, as a stack
# (docker compose), like the NAS's other sites. It is the same apps/site/docker-compose.yml as on the Mac.
#
# Use:
#   apps/site/deploy-portainer.sh                 build and publish
#   CHECK_ONLY=1 apps/site/deploy-portainer.sh    only check the token, Portainer and the port; changes nothing
#
# What it does:
#   1. packs apps/site/ and builds the image myself-website:latest on the NAS itself
#      (apps/site/Dockerfile), so the Mac's architecture doesn't matter;
#   2. creates the stack "myself" in Portainer the first time, or updates it after that.
#
# The Portainer token comes from $PORTAINER_TOKEN or ~/.portainer-token.
# The address and the port come from apps/site/.env.production (not in git):
#   PORTAINER_URL   required
#   HOST_PORT       the site's port on the NAS
#
# Each setting below can be replaced by an environment variable of the same name.

set -euo pipefail

# ── The site's settings ────────────────────────────────────────────────────
STACK="${STACK:-myself}"                     # the stack's name in Portainer (= docker compose project)
IMAGE="${IMAGE:-myself-website:latest}"      # must match the website service's "image:"
SERVICE="${SERVICE:-website}"                # the compose service that serves the site
# ───────────────────────────────────────────────────────────────────────────

SITE_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SITE_DIR"
ENV_FILE="$SITE_DIR/.env.production"
if [[ -f "$ENV_FILE" ]]; then
  set -a; source "$ENV_FILE"; set +a
fi

: "${PORTAINER_URL:?Set PORTAINER_URL in apps/site/.env.production}"
: "${HOST_PORT:?Set HOST_PORT in apps/site/.env.production}"
if [[ -z "${PORTAINER_TOKEN:-}" && -r "$HOME/.portainer-token" ]]; then
  PORTAINER_TOKEN="$(<"$HOME/.portainer-token")"
fi
: "${PORTAINER_TOKEN:?Set PORTAINER_TOKEN or keep it in ~/.portainer-token (Portainer → My account → Access tokens)}"
command -v jq >/dev/null || { echo "jq is missing (brew install jq)" >&2; exit 1; }

if ! [[ "$HOST_PORT" =~ ^[0-9]+$ ]] || (( HOST_PORT < 1 || HOST_PORT > 65535 )); then
  echo "HOST_PORT must be a port from 1 to 65535 (it is ${HOST_PORT})" >&2
  exit 1
fi

COMPOSE_FILE="$SITE_DIR/docker-compose.yml"
grep -q "image: ${IMAGE}\$" "$COMPOSE_FILE" || { echo "The ${SERVICE} service in apps/site/docker-compose.yml doesn't use the image ${IMAGE}" >&2; exit 1; }
[[ -f "$SITE_DIR/Dockerfile" && -f "$SITE_DIR/public/index.html" ]] || { echo "apps/site/Dockerfile or apps/site/public/index.html is missing" >&2; exit 1; }

api() {
  # -k: Portainer uses a self-signed certificate.
  curl -sSk -H "X-API-Key: ${PORTAINER_TOKEN}" "$@"
}

if [[ -z "${PORTAINER_ENDPOINT_ID:-}" ]]; then
  PORTAINER_ENDPOINT_ID="$(api "${PORTAINER_URL}/api/endpoints" | jq -r 'first(.[] | select(.Type == 1 or .Type == 2) | .Id)')"
  [[ -n "$PORTAINER_ENDPOINT_ID" && "$PORTAINER_ENDPOINT_ID" != "null" ]] || { echo "No Docker environment found in Portainer (is the VPN on?)" >&2; exit 1; }
fi
DOCKER="${PORTAINER_URL}/api/endpoints/${PORTAINER_ENDPOINT_ID}/docker"

# Refuse a port another container already publishes (this stack's own containers don't count).
PORT_OWNER="$(api "${DOCKER}/containers/json?all=1" | jq -r --argjson port "$HOST_PORT" --arg stack "$STACK" \
  'first(.[] | select(.Labels["com.docker.compose.project"] != $stack) | select(any(.Ports[]?; .PublicPort == $port)) | .Names[0]) // empty')"
if [[ -n "$PORT_OWNER" ]]; then
  echo "The site's port (${HOST_PORT}) is already used by the container ${PORT_OWNER#/}. Set another with HOST_PORT." >&2
  exit 1
fi

STACK_ID="$(api "${PORTAINER_URL}/api/stacks" | jq -r --arg name "$STACK" --argjson ep "$PORTAINER_ENDPOINT_ID" \
  'first(.[] | select(.Name == $name and .EndpointId == $ep) | .Id) // empty')"

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

echo "→ Packing apps/site/"
# Without macOS extended attributes (e.g. com.apple.provenance): the Docker builder
# refuses them with "lsetxattr ... operation not supported".
TAR_NO_META=(--no-xattrs)
tar --version 2>/dev/null | grep -q bsdtar && TAR_NO_META+=(--no-mac-metadata --no-acls --no-fflags)
COPYFILE_DISABLE=1 tar -C "$SITE_DIR" -czf "$TMP/context.tar.gz" "${TAR_NO_META[@]}" \
  --exclude=.env --exclude='.env.*' --exclude='*.log' --exclude=.DS_Store \
  Dockerfile nginx.conf public
echo "  context of $(du -h "$TMP/context.tar.gz" | cut -f1)"

if [[ "${CHECK_ONLY:-}" == "1" ]]; then
  echo "✓ Check OK: Portainer answers (environment ${PORTAINER_ENDPOINT_ID}) and the port is free."
  echo "  Stack ${STACK}: $([[ -n "$STACK_ID" ]] && echo "exists (id ${STACK_ID}), will be updated" || echo 'does not exist yet, will be created')"
  echo "  The site on the NAS's port ${HOST_PORT}"
  exit 0
fi

echo "→ Building the image ${IMAGE} on the NAS"
BUILD_LOG="$TMP/build.log"
api -N -X POST -H "Content-Type: application/x-tar" \
  --data-binary @"$TMP/context.tar.gz" \
  "${DOCKER}/build?t=${IMAGE}&dockerfile=Dockerfile&pull=1&rm=1&forcerm=1" > "$BUILD_LOG"
if grep -q '"errorDetail"' "$BUILD_LOG" || ! grep -q "Successfully tagged ${IMAGE}" "$BUILD_LOG"; then
  echo "The build failed. Last lines:" >&2
  jq -rj '.stream // .error // empty' "$BUILD_LOG" 2>/dev/null | tail -30 >&2 || tail -c 3000 "$BUILD_LOG" >&2
  exit 1
fi
IMAGE_ID="$(api "${DOCKER}/images/${IMAGE}/json" | jq -r '.Id')"

# The stack's variables (interpolated into docker-compose.yml by Portainer).
STACK_ENV="$(jq -n --arg port "$HOST_PORT" '[
  {name: "SITE_PORT", value: $port},
  {name: "SITE_BIND", value: "0.0.0.0"}
]')"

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
  local deadline=$((SECONDS + 600)) st=""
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
    STACK_ID="$(jq -n --arg name "$STACK" --rawfile file "$COMPOSE_FILE" --argjson env "$STACK_ENV" \
      '{name: $name, stackFileContent: $file, env: $env}' |
      stack_request POST "${PORTAINER_URL}/api/stacks/create/standalone/string?endpointId=${PORTAINER_ENDPOINT_ID}")"
  else
    echo "→ Updating the stack ${STACK} (id ${STACK_ID})"
    jq -n --rawfile file "$COMPOSE_FILE" --argjson env "$STACK_ENV" \
      '{stackFileContent: $file, env: $env, prune: true, pullImage: false}' |
      stack_request PUT "${PORTAINER_URL}/api/stacks/${STACK_ID}?endpointId=${PORTAINER_ENDPOINT_ID}" >/dev/null
  fi
  wait_stack
}

site_container() { # the id of this stack's site container
  local filters
  filters="$(jq -rn --arg p "$STACK" --arg s "$SERVICE" '{label: ["com.docker.compose.project=\($p)", "com.docker.compose.service=\($s)"]} | @uri')"
  api "${DOCKER}/containers/json?all=1&filters=${filters}" | jq -r 'first(.[].Id) // empty'
}

deploy_stack
# docker compose only recreates the site if the image changed; check it has the new one.
SITE="$(site_container)"
if [[ -n "$SITE" && "$(api "${DOCKER}/containers/${SITE}/json" | jq -r '.Image')" != "$IMAGE_ID" ]]; then
  echo "→ The site still runs the previous image; recreating it"
  api -X DELETE "${DOCKER}/containers/${SITE}?force=true" -o /dev/null
  deploy_stack
  SITE="$(site_container)"
fi
[[ -n "$SITE" ]] || { echo "The stack was applied but the site's container doesn't show. See the stack ${STACK} in Portainer." >&2; exit 1; }

echo "→ Removing old untagged images"
api -X POST "${DOCKER}/images/prune?filters=%7B%22dangling%22%3A%5B%22true%22%5D%7D" -o /dev/null || true

echo "→ Waiting for the site"
deadline=$((SECONDS + 120)); status=""
while (( SECONDS < deadline )); do
  SITE="$(site_container || true)"  # look again: compose may have replaced it
  status=""
  [[ -n "$SITE" ]] && status="$(api "${DOCKER}/containers/${SITE}/json" | jq -r '.State.Health.Status // .State.Status' || true)"
  [[ "$status" == "healthy" ]] && break
  sleep 5
done
if [[ "$status" == "healthy" ]]; then
  echo "✓ Published. The stack ${STACK} serves the site on the NAS's port ${HOST_PORT}."
else
  echo "The site started but is '${status}' after 2 min. See the logs in Portainer: stack ${STACK} → ${SERVICE} → Logs." >&2
  exit 1
fi

#!/usr/bin/env bash
#
# Deploys the Myself platform to a Linux server with Docker, over SSH: sends what the images are built
# from, builds them there (so the computer's CPU doesn't matter) and starts the stack.
#
#   platform/deploy.sh             everything
#   platform/deploy.sh api         only the services named
#   CHECK_ONLY=1 platform/deploy.sh   checks the settings and the server; changes nothing
#
# It reads two files beside it, neither in git:
#   deploy.env        where to: DEPLOY_HOST, DEPLOY_USER (ubuntu), DEPLOY_SSH_KEY, REMOTE_DIR (myself)
#   .env.production   the platform's settings on the server (see .env.example), sent there as its .env
#
# On the server everything goes in ~/REMOTE_DIR, which the script empties first but for
# platform/.env and platform/data: keep DATA_DIR there or, better, outside it.

set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
SERVICES="$*"
MIN_FREE_GB=4

if [[ -r "$HERE/deploy.env" ]]; then
  set -a; . "$HERE/deploy.env"; set +a
fi
: "${DEPLOY_HOST:?Set DEPLOY_HOST in platform/deploy.env}"
: "${DEPLOY_USER:=ubuntu}"
: "${DEPLOY_SSH_KEY:?Set DEPLOY_SSH_KEY in platform/deploy.env}"
: "${REMOTE_DIR:=myself}"
if [[ ! "$REMOTE_DIR" =~ ^[A-Za-z0-9][A-Za-z0-9._-]*$ ]]; then
  echo "REMOTE_DIR must be one folder name, not '${REMOTE_DIR}'" >&2
  exit 1
fi

ENV_FILE="$HERE/.env.production"
if [[ ! -r "$ENV_FILE" ]]; then
  echo "platform/.env.production is missing: copy platform/.env.example to it and fill it in." >&2
  exit 1
fi

# The settings, read in a subshell so they don't mix with this script's.
setting() { (set -a; . "$ENV_FILE"; set +a; printf '%s' "${!1:-}"); }
missing=()
for name in SITE_URL API_URL AUTH_URL POSTGRES_PASSWORD MYSELF_DB_PASSWORD KEYCLOAK_DB_PASSWORD KEYCLOAK_ADMIN KEYCLOAK_ADMIN_PASSWORD MINIO_ROOT_USER MINIO_ROOT_PASSWORD; do
  [[ -n "$(setting "$name")" ]] || missing+=("$name")
done
if (( ${#missing[@]} )); then
  echo "Not set in platform/.env.production: ${missing[*]}" >&2
  exit 1
fi
for name in SITE_URL API_URL AUTH_URL; do
  value="$(setting "$name")"
  if [[ "$value" != https://* || "$value" == *example.com* ]]; then
    echo "${name} must be the platform's own https:// address, not '${value}'" >&2
    exit 1
  fi
done
SITE_PORT="$(setting SITE_PORT)"; SITE_PORT="${SITE_PORT:-4012}"
API_PORT="$(setting API_PORT)"; API_PORT="${API_PORT:-4010}"
AUTH_PORT="$(setting AUTH_PORT)"; AUTH_PORT="${AUTH_PORT:-4011}"
API_URL="$(setting API_URL)"
AUTH_URL="$(setting AUTH_URL)"

SSH=(ssh -i "$DEPLOY_SSH_KEY" -o ConnectTimeout=15 "$DEPLOY_USER@$DEPLOY_HOST")

echo "→ Checking the server (${DEPLOY_HOST})"
FREE_GB="$("${SSH[@]}" "df -BG --output=avail / | tail -1 | tr -dc 0-9")"
if (( FREE_GB < MIN_FREE_GB )); then
  echo "Only ${FREE_GB} GB free on the server; the build needs about ${MIN_FREE_GB}. Free some space first." >&2
  exit 1
fi
"${SSH[@]}" bash -s -- "$REMOTE_DIR" <<'REMOTE'
set -euo pipefail
dir="$HOME/$1"
# Never empty a folder that isn't this platform's (another project's, say).
if [ -e "$dir" ] && [ ! -f "$dir/platform/docker-compose.yml" ]; then
  echo "~/$1 exists and is not the Myself platform: choose another REMOTE_DIR." >&2
  exit 1
fi
docker compose version >/dev/null
REMOTE
echo "  ${FREE_GB} GB free, Docker Compose there"
if [[ -n "${CHECK_ONLY:-}" ]]; then
  echo "✓ Checked; nothing changed."
  exit 0
fi

echo "→ Sending what the images are built from to ~/${REMOTE_DIR}"
"${SSH[@]}" bash -s -- "$REMOTE_DIR" <<'REMOTE'
set -euo pipefail
dir="$HOME/$1"
mkdir -p "$dir/platform"
find "$dir" -mindepth 1 -maxdepth 1 ! -name platform -exec rm -rf {} +
find "$dir/platform" -mindepth 1 -maxdepth 1 ! -name .env ! -name data -exec rm -rf {} +
REMOTE
# The files git knows (and new ones it doesn't ignore) of the parts the stack builds.
(cd "$ROOT" && git ls-files -z --cached --others --exclude-standard -- \
    platform apps/server apps/site libs/sharelink/src/commonMain gradle gradlew \
  | while IFS= read -r -d '' f; do [[ -e "$f" ]] && printf '%s\0' "$f"; done \
  | COPYFILE_DISABLE=1 tar --null --no-xattrs -T - -czf -) \
  | "${SSH[@]}" "tar --warning=no-unknown-keyword -xzf - -C ${REMOTE_DIR}"
"${SSH[@]}" "umask 077 && cat > ${REMOTE_DIR}/platform/.env" < "$ENV_FILE"

echo "→ Building and starting the platform${SERVICES:+ (${SERVICES})}"
"${SSH[@]}" "cd ${REMOTE_DIR}/platform && docker compose build --pull ${SERVICES} && docker compose up -d --wait --remove-orphans ${SERVICES} && docker image prune -f --filter label=com.docker.compose.project=myself >/dev/null"

echo "→ Checking it on the server"
"${SSH[@]}" bash -s -- "$SITE_PORT" "$API_PORT" "$AUTH_PORT" "$AUTH_URL" <<'REMOTE'
set -u
site="$(curl -s -o /dev/null -w '%{http_code}' "http://127.0.0.1:$1/")"
api="$(curl -s "http://127.0.0.1:$2/health")"
issuer="$(curl -s -H 'X-Forwarded-Proto: https' "http://127.0.0.1:$3/realms/myself/.well-known/openid-configuration" | sed -n 's/.*"issuer":"\([^"]*\)".*/\1/p')"
echo "  website ${site}, api ${api}, Keycloak's issuer ${issuer:-none}"
[ "$site" = 200 ] && [ "$api" = '{"status":"ok"}' ] && [ "$issuer" = "$4/realms/myself" ]
REMOTE

echo "→ Checking it from here"
if code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 10 "${API_URL}/health")" && [[ "$code" == 200 ]]; then
  echo "  ${API_URL} answers"
else
  echo "  ${API_URL} doesn't answer yet (${code:-nothing}): its DNS record or the proxy's host for it isn't there yet. See platform/README.md."
fi
echo "✓ The platform is deployed"

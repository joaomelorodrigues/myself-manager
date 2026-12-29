# The platform's settings for the server, read and checked: for deploy.sh and deploy-portainer.sh.
# HERE is this folder.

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

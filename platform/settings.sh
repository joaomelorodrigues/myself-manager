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
for name in SITE_URL API_URL AUTH_URL POSTGRES_PASSWORD MYSELF_MANAGER_DB_PASSWORD KEYCLOAK_DB_PASSWORD KEYCLOAK_ADMIN KEYCLOAK_ADMIN_PASSWORD MINIO_ROOT_USER MINIO_ROOT_PASSWORD KEYCLOAK_API_SECRET; do
  [[ -n "$(setting "$name")" ]] || missing+=("$name")
done
if (( ${#missing[@]} )); then
  echo "Not set in platform/.env.production: ${missing[*]}" >&2
  exit 1
fi
[[ -z "$(setting OFFSITE_REPOSITORY)" || -n "$(setting OFFSITE_PASSWORD)" ]] || { echo "OFFSITE_REPOSITORY needs OFFSITE_PASSWORD" >&2; exit 1; }
[[ -n "$(setting SMTP_HOST)" ]] || echo "! No SMTP_HOST: no one can get back in after forgetting their password." >&2
[[ -n "$(setting OFFSITE_REPOSITORY)" ]] || echo "! No OFFSITE_REPOSITORY: the backups are only on the machine they back up." >&2
if grep -q '\[\[' "$HERE/../apps/site/public/privacy.html"; then
  echo "apps/site/public/privacy.html has blanks to fill in: $(grep -oE '\[\[[^]]*\]\]' "$HERE/../apps/site/public/privacy.html" | sort -u | tr '\n' ' ')" >&2
  exit 1
fi
for name in SITE_URL API_URL AUTH_URL; do
  value="$(setting "$name")"
  if [[ "$value" != https://* || "$value" == *example.com* ]]; then
    echo "${name} must be the platform's own https:// address, not '${value}'" >&2
    exit 1
  fi
done

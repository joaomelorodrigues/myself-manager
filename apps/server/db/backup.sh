#!/bin/sh
# Once a day, after BACKUP_HOUR, a dump of every database (the api's and Keycloak's) to
# /backups/myself-manager-<day>.sql.gz; dumps older than KEEP_DAYS go. Restore with:
#   gunzip -c myself-manager-<day>.sql.gz | psql -U postgres -d postgres
# With RESTIC_REPOSITORY, /backups (the files' copy too) then goes there, encrypted. Get it back with:
#   restic restore latest --target /restored
# pipefail: a pg_dumpall that fails must not pass for gzip's success.
set -uo pipefail
mkdir -p /backups

# A copy of /backups somewhere else: daily ones for as long as here, then weekly ones to 30 days.
offsite() {
  restic cat config >/dev/null 2>&1 || restic init || return 1
  restic backup --quiet --host myself-manager --exclude '*.tmp' --exclude '.offsite-*' /backups &&
    restic forget --quiet --host myself-manager --keep-within-daily "${KEEP_DAYS:-14}d" --keep-within-weekly 30d --prune
}

while true; do
  day="$(date +%F)"
  file="/backups/myself-manager-${day}.sql.gz"
  if [ ! -f "$file" ] && [ "$(date +%H)" -ge "${BACKUP_HOUR:-4}" ]; then
    if pg_dumpall --clean --if-exists | gzip > "${file}.tmp"; then
      mv "${file}.tmp" "$file"
      echo "Backed up to ${file}"
    else
      rm -f "${file}.tmp"
      echo "The backup failed" >&2
    fi
    # Also after a failed one, which a full disk may be why; but never the last there are.
    if [ -n "$(find /backups -name 'myself-manager-*.sql.gz' ! -mtime +"${KEEP_DAYS:-14}")" ]; then
      find /backups -name 'myself-manager-*.sql.gz' -mtime +"${KEEP_DAYS:-14}" -delete
    fi
  fi
  # Tried again every hour until it works.
  if [ -n "${RESTIC_REPOSITORY:-}" ] && [ -f "$file" ] && [ ! -f "/backups/.offsite-${day}" ]; then
    if offsite; then
      rm -f /backups/.offsite-*
      touch "/backups/.offsite-${day}"
      echo "Copied to the other place"
    else
      echo "The copy to the other place failed" >&2
    fi
  fi
  sleep 3600
done

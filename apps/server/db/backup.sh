#!/bin/sh
# Once a day, after BACKUP_HOUR, a dump of every database (the api's and Keycloak's) to
# /backups/myself-<day>.sql.gz; dumps older than KEEP_DAYS go. Restore with:
#   gunzip -c myself-<day>.sql.gz | psql -U postgres -d postgres
# pipefail: a pg_dumpall that fails must not pass for gzip's success.
set -uo pipefail
mkdir -p /backups
while true; do
  day="$(date +%F)"
  file="/backups/myself-${day}.sql.gz"
  if [ ! -f "$file" ] && [ "$(date +%H)" -ge "${BACKUP_HOUR:-4}" ]; then
    if pg_dumpall --clean --if-exists | gzip > "${file}.tmp"; then
      mv "${file}.tmp" "$file"
      echo "Backed up to ${file}"
      # Only after a good dump: while they fail, the last good ones stay.
      find /backups -name 'myself-*.sql.gz' -mtime +"${KEEP_DAYS:-14}" -delete
    else
      rm -f "${file}.tmp"
      echo "The backup failed" >&2
    fi
  fi
  sleep 3600
done

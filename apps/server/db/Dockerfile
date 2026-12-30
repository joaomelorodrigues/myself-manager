# PostgreSQL for the Myself Manager Server: the api's database and Keycloak's, each with its own user,
# made the first time the data folder is empty; and the daily dump (the "backup" service).
#   docker build -t myself-manager-db apps/server/db

FROM postgres:18.7-alpine
# For the copy of the backups somewhere else.
RUN apk add --no-cache restic
COPY init.sh /docker-entrypoint-initdb.d/10-myself-manager.sh
COPY backup.sh /usr/local/bin/myself-manager-backup.sh

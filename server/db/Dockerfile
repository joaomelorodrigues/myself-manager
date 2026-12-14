# PostgreSQL for the Myself Server: the api's database and Keycloak's, each with its own user,
# made the first time the data folder is empty; and the daily dump (the "backup" service).
#   docker build -t myself-db:latest server/db

FROM postgres:18.7-alpine
COPY init.sh /docker-entrypoint-initdb.d/10-myself.sh
COPY backup.sh /usr/local/bin/myself-backup.sh

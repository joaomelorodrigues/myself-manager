# PostgreSQL for the Myself Server: the api's database and Keycloak's, each with its own user,
# made the first time the data folder is empty; the daily dump (the "backup" service); and
# Keycloak's certificate on the VPN (the "certs" service, with openssl).
#   docker build -t myself-db:latest apps/server/db

FROM postgres:18.7-alpine
RUN apk add --no-cache openssl
COPY init.sh /docker-entrypoint-initdb.d/10-myself.sh
COPY backup.sh /usr/local/bin/myself-backup.sh
COPY certs.sh /usr/local/bin/myself-certs.sh

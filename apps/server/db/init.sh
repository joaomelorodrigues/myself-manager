#!/bin/sh
# Runs once, when the database starts on an empty data folder.
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
  -v myself_pw="$MYSELF_DB_PASSWORD" -v keycloak_pw="$KEYCLOAK_DB_PASSWORD" <<'EOSQL'
CREATE USER myself WITH PASSWORD :'myself_pw';
CREATE DATABASE myself OWNER myself;
CREATE USER keycloak WITH PASSWORD :'keycloak_pw';
CREATE DATABASE keycloak OWNER keycloak;
EOSQL

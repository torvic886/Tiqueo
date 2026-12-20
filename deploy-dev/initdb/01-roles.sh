#!/bin/bash
# Crea los dos usuarios de base de datos (D-32) y la base "tiqueo".
#   tiqueo_owner: dueño del esquema; lo usa Flyway.
#   tiqueo_app:   permisos limitados; lo usa la aplicación (sin DELETE ni UPDATE en auditoría).
# Los permisos de cada tabla los otorga cada migración Flyway.
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" \
     -v owner_pw="$TIQUEO_DB_OWNER_PASSWORD" -v app_pw="$TIQUEO_DB_APP_PASSWORD" <<'EOSQL'
CREATE ROLE tiqueo_owner LOGIN PASSWORD :'owner_pw';
CREATE ROLE tiqueo_app   LOGIN PASSWORD :'app_pw';
CREATE DATABASE tiqueo OWNER tiqueo_owner ENCODING 'UTF8' TEMPLATE template0;
REVOKE ALL ON DATABASE tiqueo FROM PUBLIC;
GRANT CONNECT ON DATABASE tiqueo TO tiqueo_app;
EOSQL

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname tiqueo <<'EOSQL'
ALTER SCHEMA public OWNER TO tiqueo_owner;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO tiqueo_app;
EOSQL

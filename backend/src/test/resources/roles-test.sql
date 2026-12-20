-- Roles de las pruebas de integración (equivalente a deploy-dev/initdb/01-roles.sh). Datos sintéticos.
CREATE ROLE tiqueo_owner LOGIN PASSWORD 'owner_test';
CREATE ROLE tiqueo_app   LOGIN PASSWORD 'app_test';
ALTER SCHEMA public OWNER TO tiqueo_owner;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO tiqueo_app;

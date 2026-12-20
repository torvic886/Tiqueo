-- Roles de las pruebas de integración (equivalente a deploy-dev/initdb/01-roles.sh). Datos sintéticos.
CREATE ROLE tiqueo_owner LOGIN PASSWORD 'owner_test';
CREATE ROLE tiqueo_app   LOGIN PASSWORD 'app_test';
ALTER SCHEMA public OWNER TO tiqueo_owner;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO tiqueo_app;
-- Como en producción, tiqueo_owner es dueño de la base y puede crear extensiones "trusted" (pg_trgm, unaccent).
DO $$ BEGIN EXECUTE format('GRANT CREATE ON DATABASE %I TO tiqueo_owner', current_database()); END $$;

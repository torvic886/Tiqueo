-- Usuarios y base de Tiqueo (D-32), igual que deploy-dev/initdb. Se puede repetir sin daño.
-- Las contraseñas llegan por variables de entorno para que no se vean en la lista de procesos.
\set ON_ERROR_STOP on
\getenv clave_owner TIQUEO_CLAVE_OWNER
\getenv clave_app TIQUEO_CLAVE_APP

SELECT 'CREATE ROLE tiqueo_owner LOGIN' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'tiqueo_owner') \gexec
SELECT 'CREATE ROLE tiqueo_app LOGIN' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'tiqueo_app') \gexec
ALTER ROLE tiqueo_owner PASSWORD :'clave_owner';
ALTER ROLE tiqueo_app PASSWORD :'clave_app';

SELECT 'CREATE DATABASE tiqueo OWNER tiqueo_owner ENCODING ''UTF8'' TEMPLATE template0'
 WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'tiqueo') \gexec
REVOKE ALL ON DATABASE tiqueo FROM PUBLIC;
GRANT CONNECT ON DATABASE tiqueo TO tiqueo_app;

\connect tiqueo
ALTER SCHEMA public OWNER TO tiqueo_owner;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO tiqueo_app;

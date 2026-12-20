-- Tiqueo · V2 · Clientes e importaciones (F3)
-- Ver 03_MODELO_DATOS §3.2 y §3.11. Se ejecuta como ${rolOwner}; la aplicación usa ${rolApp}.

-- ───────────── Búsqueda por texto (cédula parcial, nombre o apellido) ─────────────
-- pg_trgm acelera LIKE '%texto%'; unaccent permite buscar "Perez" y encontrar "Pérez".
-- Ambas son extensiones "trusted": las crea el dueño de la base sin ser superusuario.
CREATE EXTENSION IF NOT EXISTS pg_trgm  WITH SCHEMA public;
CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA public;

-- unaccent() no es IMMUTABLE (depende del diccionario); esta envoltura fija el diccionario para
-- poder usarla en un índice. Minúsculas y sin tildes.
CREATE FUNCTION tq_normalizar(texto text) RETURNS text
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
    RETURN lower(public.unaccent('public.unaccent'::regdictionary, texto));

-- ───────────────────────── importaciones (RF-IMP-06) ─────────────────────────
-- Solo el resumen de cada importación; el detalle fila por fila no se guarda (datos personales).
CREATE TABLE importaciones (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    archivo_nombre  varchar(255) NOT NULL,
    hoja            varchar(100) NOT NULL,
    mapeo_columnas  jsonb        NOT NULL,
    total_filas     int          NOT NULL,
    creados         int          NOT NULL,
    actualizados    int          NOT NULL,
    omitidos        int          NOT NULL,
    con_error       int          NOT NULL,
    usuario_id      bigint       NOT NULL REFERENCES usuarios (id) ON DELETE RESTRICT,
    creado_en       timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_importaciones_conteos CHECK (
        total_filas >= 0 AND creados >= 0 AND actualizados >= 0 AND omitidos >= 0 AND con_error >= 0)
);

-- ───────────────────────── clientes (RF-CLI, RN-CLI) ─────────────────────────
CREATE TABLE clientes (
    id                 bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cedula             varchar(10) NOT NULL,
    nombres            varchar(80) NOT NULL,
    apellidos          varchar(80) NOT NULL,
    telefono           varchar(10) NOT NULL,
    activo             boolean     NOT NULL DEFAULT true,
    autoriza_datos_en  timestamptz,
    creado_en          timestamptz NOT NULL DEFAULT now(),
    creado_por         bigint      NOT NULL REFERENCES usuarios (id) ON DELETE RESTRICT,
    importacion_id     bigint      REFERENCES importaciones (id) ON DELETE RESTRICT,
    actualizado_en     timestamptz NOT NULL DEFAULT now(),
    version            int         NOT NULL DEFAULT 0,
    -- RN-CLI-01: única, solo dígitos, de 4 a 10 cifras.
    CONSTRAINT uq_clientes_cedula    UNIQUE (cedula),
    CONSTRAINT ck_clientes_cedula    CHECK (cedula ~ '^[0-9]{4,10}$'),
    -- RN-CLI-02: obligatorios, sin espacios sobrantes; teléfono de 7 a 10 dígitos.
    CONSTRAINT ck_clientes_nombres   CHECK (nombres <> '' AND nombres = btrim(nombres)),
    CONSTRAINT ck_clientes_apellidos CHECK (apellidos <> '' AND apellidos = btrim(apellidos)),
    CONSTRAINT ck_clientes_telefono  CHECK (telefono ~ '^[0-9]{7,10}$')
);

-- La búsqueda exacta por cédula (Generar, RNF-01) usa el índice de uq_clientes_cedula.
CREATE INDEX ix_clientes_busqueda ON clientes
    USING gin (tq_normalizar(cedula || ' ' || nombres || ' ' || apellidos) gin_trgm_ops);
CREATE INDEX ix_clientes_orden ON clientes (apellidos, nombres, id);

-- ─────────────── Permisos del usuario de la aplicación (D-32) ───────────────
-- Ningún cliente se borra (RN-CLI-04): sin DELETE.
GRANT SELECT, INSERT, UPDATE ON clientes      TO ${rolApp};
GRANT SELECT, INSERT         ON importaciones TO ${rolApp};

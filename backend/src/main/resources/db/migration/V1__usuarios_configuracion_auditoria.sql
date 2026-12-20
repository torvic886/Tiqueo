-- Tiqueo · V1 · Usuarios, configuración y auditoría (F2)
-- Ver 03_MODELO_DATOS §3.1, §3.13 y §3.14. Se ejecuta como ${rolOwner}; la aplicación usa ${rolApp}.

-- ───────────────────────── usuarios (RF-SEG) ─────────────────────────
CREATE TABLE usuarios (
    id                     bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario                varchar(40)  NOT NULL,
    nombre_completo        varchar(120) NOT NULL,
    password_hash          varchar(100) NOT NULL,
    rol                    varchar(3)   NOT NULL,
    activo                 boolean      NOT NULL DEFAULT true,
    debe_cambiar_password  boolean      NOT NULL DEFAULT false,
    intentos_fallidos      smallint     NOT NULL DEFAULT 0,
    bloqueado_hasta        timestamptz,
    creado_en              timestamptz  NOT NULL DEFAULT now(),
    actualizado_en         timestamptz  NOT NULL DEFAULT now(),
    version                int          NOT NULL DEFAULT 0,
    CONSTRAINT uq_usuarios_usuario UNIQUE (usuario),
    CONSTRAINT ck_usuarios_usuario CHECK (usuario = lower(usuario) AND usuario ~ '^[a-z0-9._-]{3,40}$'),
    CONSTRAINT ck_usuarios_nombre  CHECK (btrim(nombre_completo) <> ''),
    CONSTRAINT ck_usuarios_rol     CHECK (rol IN ('ADM', 'OPE')),
    CONSTRAINT ck_usuarios_intentos CHECK (intentos_fallidos >= 0)
);

-- ─────────────────────── configuracion (RF-CFG-01) ───────────────────────
CREATE TABLE configuracion (
    clave            varchar(60) PRIMARY KEY,
    valor_texto      text,
    valor_binario    bytea,
    actualizado_en   timestamptz NOT NULL DEFAULT now(),
    actualizado_por  bigint REFERENCES usuarios (id) ON DELETE RESTRICT
);

INSERT INTO configuracion (clave, valor_texto) VALUES
    ('nombre_visible',             'Tiqueo'),
    ('mensaje_agradecimiento',     '¡Gracias por participar!'),
    ('confirmar_cantidad_mayor_a', '20');

-- ───────────────────────── auditoria (RF-CFG-06) ─────────────────────────
CREATE TABLE auditoria (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ocurrido_en timestamptz NOT NULL DEFAULT now(),
    usuario_id  bigint REFERENCES usuarios (id) ON DELETE RESTRICT,
    accion      varchar(40) NOT NULL,
    entidad     varchar(40) NOT NULL,
    entidad_id  bigint,
    detalle     jsonb
);

CREATE INDEX ix_auditoria_entidad    ON auditoria (entidad, entidad_id);
CREATE INDEX ix_auditoria_ocurrido   ON auditoria (ocurrido_en);

-- ─────────────── Permisos del usuario de la aplicación (D-32) ───────────────
-- Nada de negocio se borra (RNF-15): sin DELETE. La auditoría solo admite INSERT y SELECT.
GRANT SELECT, INSERT, UPDATE ON usuarios      TO ${rolApp};
GRANT SELECT, INSERT, UPDATE ON configuracion TO ${rolApp};
GRANT SELECT, INSERT         ON auditoria     TO ${rolApp};

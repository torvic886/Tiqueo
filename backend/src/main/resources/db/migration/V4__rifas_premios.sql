-- Tiqueo · V4 · Rifas y premios (F4)
-- Ver 03_MODELO_DATOS §3.3 y §3.4. Se ejecuta como ${rolOwner}; la aplicación usa ${rolApp}.

-- ───────────────────────── rifas (RF-RIF, RN-RIF) ─────────────────────────
CREATE TABLE rifas (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre          varchar(120) NOT NULL,
    descripcion     varchar(1000),
    fecha_sorteo    date         NOT NULL,
    autorizacion    varchar(120),
    estado          varchar(10)  NOT NULL DEFAULT 'BORRADOR',
    -- D-12: contador de la rifa. Lo actualiza la entrega de boletas (F5) con una sola instrucción.
    ultimo_numero   bigint       NOT NULL DEFAULT 0,
    creado_en       timestamptz  NOT NULL DEFAULT now(),
    creado_por      bigint       NOT NULL REFERENCES usuarios (id) ON DELETE RESTRICT,
    actualizado_en  timestamptz  NOT NULL DEFAULT now(),
    version         int          NOT NULL DEFAULT 0,
    CONSTRAINT ck_rifas_nombre        CHECK (nombre <> '' AND nombre = btrim(nombre)),
    CONSTRAINT ck_rifas_autorizacion  CHECK (autorizacion IS NULL OR (autorizacion <> '' AND autorizacion = btrim(autorizacion))),
    CONSTRAINT ck_rifas_estado        CHECK (estado IN ('BORRADOR', 'ACTIVA', 'CERRADA', 'SORTEADA', 'CANCELADA')),
    CONSTRAINT ck_rifas_ultimo_numero CHECK (ultimo_numero >= 0)
);

CREATE INDEX ix_rifas_estado ON rifas (estado, fecha_sorteo);

-- ───────────────────────── premios (D-23, RN-RIF-04) ─────────────────────────
-- Nada de negocio se borra (RNF-15): un premio sin boletas se "retira" y deja de ofrecerse.
CREATE TABLE premios (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rifa_id      bigint       NOT NULL REFERENCES rifas (id) ON DELETE RESTRICT,
    nombre       varchar(120) NOT NULL,
    descripcion  varchar(500),
    orden        smallint     NOT NULL,
    retirado_en  timestamptz,
    creado_en    timestamptz  NOT NULL DEFAULT now(),
    actualizado_en timestamptz NOT NULL DEFAULT now(),
    version      int          NOT NULL DEFAULT 0,
    CONSTRAINT uq_premios_orden    UNIQUE (rifa_id, orden),
    -- Permite que entregas y boletas exijan con una FK compuesta que el premio sea de esa rifa (§3.4).
    CONSTRAINT uq_premios_id_rifa  UNIQUE (id, rifa_id),
    CONSTRAINT ck_premios_nombre   CHECK (nombre <> '' AND nombre = btrim(nombre)),
    CONSTRAINT ck_premios_orden    CHECK (orden > 0)
);

GRANT SELECT, INSERT, UPDATE ON rifas   TO ${rolApp};
GRANT SELECT, INSERT, UPDATE ON premios TO ${rolApp};

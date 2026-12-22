-- Tiqueo · V8 · Estación de impresión y trabajos cancelados (F6)
-- Ver 03_MODELO_DATOS §3.7 y §3.8. Se ejecuta como ${rolOwner}; la aplicación usa ${rolApp}.

-- ───────────────────────── estaciones_impresion (RNF-10) ─────────────────────────
-- El agente se identifica con un token; aquí solo está su hash.
CREATE TABLE estaciones_impresion (
    id               bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre           varchar(60)  NOT NULL UNIQUE,
    token_hash       varchar(100) NOT NULL,
    -- Nombre de la impresora en Windows; vacío hasta que el ADM la elige.
    impresora_nombre varchar(120) NOT NULL DEFAULT '',
    activa           boolean      NOT NULL DEFAULT true,
    creado_en        timestamptz  NOT NULL DEFAULT now()
);

ALTER TABLE trabajos_impresion
    ADD CONSTRAINT fk_trabajos_estacion FOREIGN KEY (estacion_id) REFERENCES estaciones_impresion (id) ON DELETE RESTRICT;

-- CANCELADO: la boleta se anuló antes de imprimirse, el ADM vació la cola o se restauró un respaldo.
ALTER TABLE trabajos_impresion DROP CONSTRAINT ck_trabajos_estado;
ALTER TABLE trabajos_impresion ADD CONSTRAINT ck_trabajos_estado
    CHECK (estado IN ('PENDIENTE', 'EN_PROCESO', 'IMPRESO', 'FALLIDO', 'CANCELADO'));

-- Para el aviso de boletas sin imprimir en la barra superior.
CREATE INDEX ix_trabajos_fallidos ON trabajos_impresion (id) WHERE estado = 'FALLIDO';

GRANT SELECT, INSERT, UPDATE ON estaciones_impresion TO ${rolApp};

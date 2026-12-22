-- Tiqueo · V6 · Anulaciones de boletas (F7)
-- Ver 03_MODELO_DATOS §3.9. Se ejecuta como ${rolOwner}; la aplicación usa ${rolApp}.

CREATE TABLE anulaciones (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    -- UNIQUE: una boleta se anula una sola vez.
    boleta_id   bigint       NOT NULL UNIQUE REFERENCES boletas (id) ON DELETE RESTRICT,
    motivo      varchar(300) NOT NULL,
    usuario_id  bigint       NOT NULL REFERENCES usuarios (id) ON DELETE RESTRICT,
    creado_en   timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_anulaciones_motivo CHECK (btrim(motivo) <> '')
);

-- Historial: boletas y entregas por fecha.
CREATE INDEX ix_boletas_creado  ON boletas (creado_en);
CREATE INDEX ix_entregas_creado ON entregas (creado_en);

-- Irreversible (RN-ANU-01): la aplicación solo puede insertar y leer.
GRANT SELECT, INSERT ON anulaciones TO ${rolApp};

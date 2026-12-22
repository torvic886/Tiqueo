-- Tiqueo · V7 · Ganadores del sorteo (F8)
-- Ver 03_MODELO_DATOS §3.10. Se ejecuta como ${rolOwner}; la aplicación usa ${rolApp}.

CREATE TABLE ganadores (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rifa_id        bigint      NOT NULL,
    -- Un ganador por premio (RN-GAN-04) y una boleta gana una sola vez.
    premio_id      bigint      NOT NULL UNIQUE,
    boleta_id      bigint      NOT NULL UNIQUE,
    cliente_id     bigint      NOT NULL,
    numero_copia   smallint    NOT NULL,
    -- false: se digitó el número y no se pudo comprobar la firma; consta en el acta.
    verificado_qr  boolean     NOT NULL,
    usuario_id     bigint      NOT NULL REFERENCES usuarios (id) ON DELETE RESTRICT,
    creado_en      timestamptz NOT NULL DEFAULT now(),
    -- La base de datos impide que gane una boleta de otro premio (RN-GAN-02).
    CONSTRAINT fk_ganadores_boleta FOREIGN KEY (boleta_id, rifa_id, premio_id, cliente_id)
        REFERENCES boletas (id, rifa_id, premio_id, cliente_id) ON DELETE RESTRICT,
    CONSTRAINT ck_ganadores_copia CHECK (numero_copia >= 1)
);
CREATE INDEX ix_ganadores_rifa ON ganadores (rifa_id);

-- Registro del sorteo y acta: eventos de una rifa.
CREATE INDEX ix_auditoria_sorteo ON auditoria (entidad_id, id)
    WHERE accion IN ('SORTEO_BOLETA_DEVUELTA', 'SORTEO_BOLETA_RECHAZADA', 'GANADOR_REGISTRADO');

-- Un ganador registrado no se modifica ni se borra.
GRANT SELECT, INSERT ON ganadores TO ${rolApp};

-- Tiqueo · V5 · Entregas, boletas, claves de firma y cola de impresión (F5)
-- Ver 03_MODELO_DATOS §3.5, §3.6, §3.7 y §3.12. Se ejecuta como ${rolOwner}; la aplicación usa ${rolApp}.

-- ───────────────────────── claves_firma (D-13) ─────────────────────────
-- La clave vive en la base de datos para que el respaldo diario la incluya. Se crea al firmar la primera boleta.
CREATE TABLE claves_firma (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    clave      bytea       NOT NULL,
    activa     boolean     NOT NULL DEFAULT true,
    creado_en  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_claves_firma_largo CHECK (octet_length(clave) = 32)
);
-- Solo una clave activa a la vez.
CREATE UNIQUE INDEX uq_claves_firma_activa ON claves_firma (activa) WHERE activa;

-- ───────────────────────── entregas (RN-NUM-05) ─────────────────────────
-- Una fila por operación de "imprima N boletas" (D-11).
CREATE TABLE entregas (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rifa_id       bigint      NOT NULL,
    premio_id     bigint      NOT NULL,
    cliente_id    bigint      NOT NULL REFERENCES clientes (id) ON DELETE RESTRICT,
    usuario_id    bigint      NOT NULL REFERENCES usuarios (id) ON DELETE RESTRICT,
    cantidad      int         NOT NULL,
    numero_desde  bigint      NOT NULL,
    numero_hasta  bigint      NOT NULL,
    creado_en     timestamptz NOT NULL DEFAULT now(),
    -- El premio pertenece a la rifa de la entrega.
    CONSTRAINT fk_entregas_premio FOREIGN KEY (premio_id, rifa_id) REFERENCES premios (id, rifa_id) ON DELETE RESTRICT,
    CONSTRAINT ck_entregas_cantidad CHECK (cantidad > 0),
    CONSTRAINT ck_entregas_rango    CHECK (numero_desde > 0 AND numero_hasta - numero_desde + 1 = cantidad),
    CONSTRAINT uq_entregas_compuesta UNIQUE (id, rifa_id, premio_id, cliente_id)
);
CREATE INDEX ix_entregas_rifa_fecha ON entregas (rifa_id, creado_en DESC);
CREATE INDEX ix_entregas_usuario    ON entregas (usuario_id, creado_en DESC);

-- ───────────────────────── boletas (núcleo, RN-NUM-01 y 02) ─────────────────────────
CREATE TABLE boletas (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    entrega_id      bigint      NOT NULL,
    rifa_id         bigint      NOT NULL,
    premio_id       bigint      NOT NULL,
    cliente_id      bigint      NOT NULL,
    numero          bigint      NOT NULL,
    estado          varchar(8)  NOT NULL DEFAULT 'EMITIDA',
    copia_actual    smallint    NOT NULL DEFAULT 1,
    clave_firma_id  bigint      NOT NULL REFERENCES claves_firma (id) ON DELETE RESTRICT,
    creado_en       timestamptz NOT NULL DEFAULT now(),
    -- La rifa, el premio y el cliente de la boleta son los de su entrega.
    CONSTRAINT fk_boletas_entrega FOREIGN KEY (entrega_id, rifa_id, premio_id, cliente_id)
        REFERENCES entregas (id, rifa_id, premio_id, cliente_id) ON DELETE RESTRICT,
    -- Última barrera contra números repetidos dentro de una rifa.
    CONSTRAINT uq_boletas_numero      UNIQUE (rifa_id, numero),
    -- La usará la FK de ganadores (F7) para exigir que la boleta sea del premio sorteado.
    CONSTRAINT uq_boletas_compuesta   UNIQUE (id, rifa_id, premio_id, cliente_id),
    CONSTRAINT ck_boletas_numero      CHECK (numero > 0),
    CONSTRAINT ck_boletas_estado      CHECK (estado IN ('EMITIDA', 'ANULADA')),
    CONSTRAINT ck_boletas_copia       CHECK (copia_actual >= 1)
);
CREATE INDEX ix_boletas_cliente_rifa ON boletas (cliente_id, rifa_id);
CREATE INDEX ix_boletas_rifa_premio  ON boletas (rifa_id, premio_id);
CREATE INDEX ix_boletas_entrega      ON boletas (entrega_id);

-- ───────────────────────── trabajos_impresion (RF-PRN) ─────────────────────────
-- En F5 solo se crean (PENDIENTE). El agente que los toma y la tabla estaciones_impresion llegan en F6.
CREATE TABLE trabajos_impresion (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    boleta_id       bigint       REFERENCES boletas (id) ON DELETE RESTRICT,
    tipo            varchar(11)  NOT NULL,
    numero_copia    smallint,
    motivo          varchar(200),
    estado          varchar(10)  NOT NULL DEFAULT 'PENDIENTE',
    intentos        smallint     NOT NULL DEFAULT 0,
    estacion_id     bigint,
    tomado_en       timestamptz,
    vence_en        timestamptz,
    finalizado_en   timestamptz,
    error_detalle   varchar(500),
    solicitado_por  bigint       NOT NULL REFERENCES usuarios (id) ON DELETE RESTRICT,
    creado_en       timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT uq_trabajos_copia  UNIQUE (boleta_id, numero_copia),
    CONSTRAINT ck_trabajos_tipo   CHECK (tipo IN ('ORIGINAL', 'REIMPRESION', 'PRUEBA')),
    CONSTRAINT ck_trabajos_estado CHECK (estado IN ('PENDIENTE', 'EN_PROCESO', 'IMPRESO', 'FALLIDO')),
    CONSTRAINT ck_trabajos_coherencia CHECK (
        (tipo = 'ORIGINAL'    AND boleta_id IS NOT NULL AND numero_copia = 1 AND motivo IS NULL) OR
        (tipo = 'REIMPRESION' AND boleta_id IS NOT NULL AND numero_copia > 1 AND motivo IS NOT NULL AND motivo <> '') OR
        (tipo = 'PRUEBA'      AND boleta_id IS NULL     AND numero_copia IS NULL))
);
-- Cola del agente: instantánea aunque haya millones de trabajos históricos.
CREATE INDEX ix_trabajos_cola ON trabajos_impresion (id) WHERE estado IN ('PENDIENTE', 'EN_PROCESO');
CREATE INDEX ix_trabajos_boleta ON trabajos_impresion (boleta_id);

-- ───────────────────────── vista para imprimir (04_ARQUITECTURA §3.1) ─────────────────────────
-- El módulo de impresión arma la boleta con esta vista, sin depender del código de entregas.
CREATE VIEW vista_boleta_impresion AS
SELECT b.id            AS boleta_id,
       b.numero,
       b.estado,
       b.copia_actual,
       b.clave_firma_id,
       b.creado_en     AS entregada_en,
       r.id            AS rifa_id,
       r.nombre        AS rifa,
       r.fecha_sorteo,
       r.autorizacion,
       p.nombre        AS premio,
       c.cedula,
       c.nombres,
       c.apellidos
  FROM boletas b
  JOIN rifas r    ON r.id = b.rifa_id
  JOIN premios p  ON p.id = b.premio_id
  JOIN clientes c ON c.id = b.cliente_id;

GRANT SELECT, INSERT          ON claves_firma       TO ${rolApp};
GRANT SELECT, INSERT          ON entregas           TO ${rolApp};
GRANT SELECT, INSERT, UPDATE  ON boletas            TO ${rolApp};
GRANT SELECT, INSERT, UPDATE  ON trabajos_impresion TO ${rolApp};
GRANT SELECT                  ON vista_boleta_impresion TO ${rolApp};

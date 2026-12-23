# Tiqueo · Modelo de datos (entidad-relación)

| Campo | Valor |
|---|---|
| Documento | 03 · Modelo entidad-relación |
| Fecha | 2026-12-19 |
| Estado | **Aprobado el 2026-12-19**, incluidas las decisiones de la sección 8 (D-32). |
| Base | [02_REQUISITOS.md](02_REQUISITOS.md) (aprobado) y [01_DECISIONES.md](01_DECISIONES.md) (D-01 a D-31) |
| Motor | PostgreSQL 17 |

---

## 1. Principios del modelo

1. **Flyway es la única autoridad del esquema.** Hibernate solo **valida** (`ddl-auto=validate`) desde el primer día y nunca crea ni modifica tablas.
2. **Las reglas críticas viven también en la base de datos.** Si un error del código intenta duplicar un número, asignar un premio de otra rifa o dar dos ganadores al mismo premio, PostgreSQL lo rechaza.
3. **Nada de negocio se borra** (RNF-15). Los registros se desactivan o cambian de estado, y las claves foráneas usan `ON DELETE RESTRICT`.
4. **Convenciones:**
   - Tablas y columnas en español y `snake_case`.
   - Claves primarias `bigint GENERATED ALWAYS AS IDENTITY`.
   - Fechas y horas en `timestamptz`, mostradas en la zona horaria de Colombia. La fecha del sorteo es `date`.
   - Estados en `varchar` con `CHECK` (más fáciles de migrar que los `enum` de PostgreSQL).
   - Columna `version` para el bloqueo optimista en las tablas que se editan desde formularios.

---

## 2. Diagrama

```mermaid
erDiagram
  usuarios ||--o{ clientes : "registra"
  usuarios ||--o{ entregas : "realiza"
  rifas ||--|{ premios : "tiene"
  rifas ||--o{ entregas : ""
  premios ||--o{ entregas : ""
  clientes ||--o{ entregas : "recibe"
  entregas ||--|{ boletas : "agrupa"
  boletas ||--|{ trabajos_impresion : "se imprime en"
  boletas ||--o| anulaciones : "puede tener"
  premios ||--o| ganadores : "tiene a lo sumo uno"
  boletas ||--o| ganadores : "puede ser"
  estaciones_impresion ||--o{ trabajos_impresion : "procesa"
  usuarios ||--o{ importaciones : "ejecuta"
  claves_firma ||--o{ boletas : "firma"

  rifas {
    bigint id PK
    varchar nombre
    date fecha_sorteo
    varchar autorizacion "opcional (D-19)"
    varchar estado "BORRADOR..CANCELADA"
    bigint ultimo_numero "contador (D-12)"
  }
  premios {
    bigint id PK
    bigint rifa_id FK
    varchar nombre
    smallint orden
  }
  clientes {
    bigint id PK
    varchar cedula UK "4 a 10 dígitos"
    varchar nombres
    varchar apellidos
    varchar telefono
    boolean activo
    timestamptz autoriza_datos_en
  }
  entregas {
    bigint id PK
    bigint rifa_id FK
    bigint premio_id FK
    bigint cliente_id FK
    bigint usuario_id FK
    int cantidad
    bigint numero_desde
    bigint numero_hasta
  }
  boletas {
    bigint id PK
    bigint entrega_id FK
    bigint rifa_id FK
    bigint premio_id FK
    bigint cliente_id FK
    bigint numero "UK con rifa_id"
    varchar estado "EMITIDA | ANULADA"
    smallint copia_actual
  }
  trabajos_impresion {
    bigint id PK
    bigint boleta_id FK
    varchar tipo
    smallint numero_copia
    varchar estado
    timestamptz vence_en
  }
  ganadores {
    bigint id PK
    bigint premio_id UK
    bigint boleta_id UK
  }
```

Además hay cuatro tablas sin relaciones de negocio: `configuracion`, `auditoria`, `claves_firma` y `estaciones_impresion` (detalladas abajo).

---

## 3. Tablas

### 3.1 `usuarios` (RF-SEG)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| usuario | varchar(40) | NOT NULL, **UNIQUE** (en minúsculas) |
| nombre_completo | varchar(120) | NOT NULL |
| password_hash | varchar(100) | NOT NULL (BCrypt) |
| rol | varchar(3) | NOT NULL, CHECK `IN ('ADM','OPE')` |
| activo | boolean | NOT NULL DEFAULT true |
| debe_cambiar_password | boolean | NOT NULL DEFAULT false |
| password_temporal_vence_en | timestamptz | NULL si no hay contraseña temporal; al usarla para entrar queda vencida (V3, D-42) |
| intentos_fallidos | smallint | NOT NULL DEFAULT 0. Añadida en F2 para el bloqueo tras 5 intentos (RF-SEG-05): así el bloqueo sobrevive a un reinicio del servicio. |
| bloqueado_hasta | timestamptz | NULL. Fin del bloqueo temporal (5 minutos). Añadida en F2. |
| creado_en / actualizado_en | timestamptz | NOT NULL |
| version | int | NOT NULL |

### 3.2 `clientes` (RF-CLI, RN-CLI)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| cedula | varchar(10) | NOT NULL, **UNIQUE**, CHECK `cedula ~ '^[0-9]{4,10}$'` (RN-CLI-01) |
| nombres | varchar(80) | NOT NULL, CHECK no vacío |
| apellidos | varchar(80) | NOT NULL, CHECK no vacío |
| telefono | varchar(10) | NOT NULL, CHECK `telefono ~ '^[0-9]{7,10}$'` (RN-CLI-02) |
| activo | boolean | NOT NULL DEFAULT true |
| autoriza_datos_en | timestamptz | NULL = sin autorización (RN-CLI-05, D-25) |
| creado_en | timestamptz | NOT NULL |
| creado_por | bigint | NOT NULL, FK → usuarios (el operador que lo registró o el administrador que hizo la importación) |
| importacion_id | bigint | FK → importaciones, NULL |
| actualizado_en | timestamptz | NOT NULL |
| version | int | NOT NULL |

**Índices:** el `UNIQUE (cedula)` resuelve la búsqueda exacta de Generar (RNF-01). Para buscar por cédula parcial, nombre o apellido se usa `pg_trgm` con un índice GIN sobre `tq_normalizar(cedula || ' ' || nombres || ' ' || apellidos)`. `tq_normalizar` (V2) pasa el texto a minúsculas y le quita las tildes con `unaccent`, así que "perez" encuentra "Pérez". Ambas extensiones vienen incluidas en PostgreSQL para Windows y las puede crear el dueño de la base. Además, `ix_clientes_orden (apellidos, nombres, id)` sirve al orden de la lista.

**Medido en F3** con 50 000 clientes sintéticos: búsqueda por cédula exacta 15–30 ms y por texto 22–63 ms a través de la API (meta: < 300 ms). La consulta por texto usa el índice y tarda 0,5 ms en PostgreSQL.

### 3.3 `rifas` (RF-RIF, RN-RIF)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| nombre | varchar(120) | NOT NULL |
| descripcion | text | NULL |
| fecha_sorteo | date | NOT NULL |
| autorizacion | varchar(120) | NULL (D-19) |
| estado | varchar(10) | NOT NULL, CHECK `IN ('BORRADOR','ACTIVA','CERRADA','SORTEADA','CANCELADA')` |
| ultimo_numero | bigint | NOT NULL DEFAULT 0, CHECK `>= 0` (D-12) |
| creado_en / actualizado_en | timestamptz | NOT NULL |
| creado_por | bigint | FK → usuarios |
| version | int | NOT NULL |

Las transiciones válidas de estado (RN-RIF-02) se controlan en el servicio, porque un `CHECK` no conoce el estado anterior.

### 3.4 `premios` (D-23)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| rifa_id | bigint | NOT NULL, FK → rifas |
| nombre | varchar(120) | NOT NULL |
| descripcion | text | NULL |
| orden | smallint | NOT NULL, **UNIQUE (rifa_id, orden)** |
| imagen | bytea | NULL (solo para pantalla; máximo 1 MB, controlado en el servicio). **No incluida en V4**: se añadirá cuando se construya (ver decisiones de F4). |
| retirado_en | timestamptz | NULL. Un premio sin boletas se retira en lugar de borrarse (RNF-15, V4) |
| creado_en / actualizado_en | timestamptz | NOT NULL (V4) |
| version | int | NOT NULL |

**Restricción clave:** `UNIQUE (id, rifa_id)`. Permite que otras tablas exijan con una FK compuesta que **el premio pertenezca a la rifa**.

### 3.5 `entregas` (antes llamadas "emisiones") · RN-NUM-05

Una fila por operación de "imprime N boletas" (D-11).

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| rifa_id | bigint | NOT NULL |
| premio_id | bigint | NOT NULL, **FK (premio_id, rifa_id) → premios (id, rifa_id)** |
| cliente_id | bigint | NOT NULL, FK → clientes |
| usuario_id | bigint | NOT NULL, FK → usuarios |
| cantidad | int | NOT NULL, CHECK `> 0` |
| numero_desde | bigint | NOT NULL |
| numero_hasta | bigint | NOT NULL, CHECK `numero_hasta - numero_desde + 1 = cantidad` |
| creado_en | timestamptz | NOT NULL |

**Restricción clave:** `UNIQUE (id, rifa_id, premio_id, cliente_id)`, que se usa en la FK de `boletas`.

### 3.6 `boletas` (núcleo)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| entrega_id | bigint | NOT NULL |
| rifa_id | bigint | NOT NULL |
| premio_id | bigint | NOT NULL |
| cliente_id | bigint | NOT NULL |
| numero | bigint | NOT NULL, CHECK `> 0`, **UNIQUE (rifa_id, numero)** (RN-NUM-01 y 02) |
| estado | varchar(8) | NOT NULL, CHECK `IN ('EMITIDA','ANULADA')` |
| copia_actual | smallint | NOT NULL DEFAULT 1, CHECK `>= 1` (RN-PRN-03) |
| clave_firma_id | bigint | NOT NULL, FK → claves_firma |
| creado_en | timestamptz | NOT NULL |

**FK compuesta:** `(entrega_id, rifa_id, premio_id, cliente_id) → entregas`. Así se garantiza que la rifa, el premio y el cliente de la boleta coincidan con los de su entrega.

**Por qué se repiten `rifa_id`, `premio_id` y `cliente_id`:** las consultas más frecuentes (conteo por cliente de D-22, boletas por rifa o por premio, validación del ganador) no necesitan unir tablas. La FK compuesta impide que esos datos se contradigan.

**Índices:** `(cliente_id, rifa_id)` para el conteo por persona; `(rifa_id, premio_id)` para los reportes; `(entrega_id)`.

**Estado de impresión:** no se guarda en la boleta. Se obtiene de sus trabajos, para que un fallo de impresión nunca toque la boleta (RN-PRN-01).

### 3.7 `trabajos_impresion` (RF-PRN)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| boleta_id | bigint | FK → boletas. NULL solo si `tipo = 'PRUEBA'` |
| tipo | varchar(11) | NOT NULL, CHECK `IN ('ORIGINAL','REIMPRESION','PRUEBA')` |
| numero_copia | smallint | NULL si es PRUEBA; si no, NOT NULL |
| motivo | varchar(200) | Obligatorio si `tipo = 'REIMPRESION'` (CHECK) |
| estado | varchar(10) | NOT NULL, CHECK `IN ('PENDIENTE','EN_PROCESO','IMPRESO','FALLIDO','CANCELADO')`. CANCELADO: se anuló la boleta, se vació la cola o se restauró un respaldo (F6) |
| intentos | smallint | NOT NULL DEFAULT 0 |
| estacion_id | bigint | FK → estaciones_impresion, NULL |
| tomado_en | timestamptz | NULL |
| vence_en | timestamptz | NULL (plazo de 60 s, RN-PRN-02) |
| finalizado_en | timestamptz | NULL |
| error_detalle | varchar(500) | NULL |
| solicitado_por | bigint | NOT NULL, FK → usuarios |
| creado_en | timestamptz | NOT NULL |

**Restricciones:**

- `UNIQUE (boleta_id, numero_copia)`: una copia corresponde a un solo trabajo. Un reintento reutiliza el mismo trabajo (RF-PRN-04).
- CHECK de coherencia por tipo: un ORIGINAL tiene `numero_copia = 1`, una REIMPRESION `> 1` con motivo, y una PRUEBA no tiene boleta.

**Índice parcial** para la cola: `(id) WHERE estado IN ('PENDIENTE','EN_PROCESO')`. La consulta del agente es instantánea aunque haya millones de trabajos históricos. Otro índice parcial, `(id) WHERE estado = 'FALLIDO'`, sirve para el aviso de la barra superior.

### 3.8 `estaciones_impresion`

Control de acceso del agente (RNF-10).

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| nombre | varchar(60) | NOT NULL, UNIQUE |
| token_hash | varchar(100) | NOT NULL (el token nunca se guarda en claro) |
| impresora_nombre | varchar(120) | NOT NULL DEFAULT '' (nombre de la impresora en Windows; vacío hasta que el ADM la elige) |
| activa | boolean | NOT NULL DEFAULT true |
| creado_en | timestamptz | NOT NULL |

El último contacto del agente (RF-PRN-08) se guarda en memoria: cambia cada 5 s y no hace falta conservarlo.

### 3.9 `anulaciones` (RF-HIS-03, RN-ANU)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| boleta_id | bigint | NOT NULL, **UNIQUE**, FK → boletas |
| motivo | varchar(300) | NOT NULL, CHECK no vacío |
| usuario_id | bigint | NOT NULL, FK → usuarios |
| creado_en | timestamptz | NOT NULL |

La anulación cambia `boletas.estado` a `ANULADA` y se registra aquí **en la misma transacción**. Como es irreversible (RN-ANU-01), no hay operación para deshacerla.

### 3.10 `ganadores` (RF-GAN, RN-GAN)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| rifa_id | bigint | NOT NULL |
| premio_id | bigint | NOT NULL, **UNIQUE**: un ganador por premio (RN-GAN-04) |
| boleta_id | bigint | NOT NULL, **UNIQUE**: una boleta gana una sola vez |
| cliente_id | bigint | NOT NULL |
| numero_copia | smallint | NOT NULL: la copia que salió de la urna |
| verificado_qr | boolean | NOT NULL: `false` si se digitó el número y no se comprobó la firma; consta en el acta |
| usuario_id | bigint | NOT NULL, FK → usuarios |
| creado_en | timestamptz | NOT NULL |

**FK compuesta:** `(boleta_id, rifa_id, premio_id, cliente_id) → boletas (id, rifa_id, premio_id, cliente_id)`, con su `UNIQUE` correspondiente en boletas. Así **la base de datos impide** registrar como ganadora una boleta de otro premio (RN-GAN-02).

`cliente_id` no es único: un cliente puede ganar varios premios (RN-GAN-04).

Las demás validaciones (firma correcta, boleta no anulada, copia vigente) se hacen en el servicio. Las boletas devueltas a la urna y las rechazadas durante el sorteo quedan en `auditoria`, para el acta PDF (RF-GAN-07).

### 3.11 `importaciones` (RF-IMP-06)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| archivo_nombre | varchar(255) | NOT NULL (solo el nombre, no el contenido) |
| hoja | varchar(100) | NOT NULL |
| mapeo_columnas | jsonb | NOT NULL (también se usa para recordar la relación, RF-IMP-02) |
| total_filas, creados, actualizados, omitidos, con_error | int | NOT NULL |
| usuario_id | bigint | NOT NULL, FK → usuarios |
| creado_en | timestamptz | NOT NULL |

No se guarda fila por fila: el detalle se descarga en el momento (RF-IMP-05). Así no se acumulan datos personales innecesarios.

### 3.12 `claves_firma` (D-13)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| clave | bytea | NOT NULL (32 bytes aleatorios) |
| activa | boolean | NOT NULL. Solo una activa: índice único parcial `WHERE activa` |
| creado_en | timestamptz | NOT NULL |

Cada boleta guarda con qué clave se firmó. Así la clave se puede **rotar** sin invalidar las boletas ya impresas, y como está en la base de datos, **el respaldo diario la incluye automáticamente** (RF-CFG-04).

### 3.13 `configuracion` (RF-CFG-01)

| Columna | Tipo | Restricción |
|---|---|---|
| clave | varchar(60) | PK (por ejemplo, `nombre_visible`, `mensaje_agradecimiento`, `logo`, `carpeta_respaldos`, `confirmar_cantidad_mayor_a`) |
| valor_texto | text | NULL |
| valor_binario | bytea | NULL (logo ya convertido a monocromo) |
| actualizado_en | timestamptz | NOT NULL |
| actualizado_por | bigint | FK → usuarios |

### 3.14 `auditoria` (RF-CFG-06)

| Columna | Tipo | Restricción |
|---|---|---|
| id | bigint identity | PK |
| ocurrido_en | timestamptz | NOT NULL |
| usuario_id | bigint | NULL (eventos del sistema o del agente) |
| accion | varchar(40) | NOT NULL (por ejemplo, `CLIENTE_ACTIVADO`, `RIFA_EDITADA`, `SORTEO_BOLETA_DEVUELTA`) |
| entidad | varchar(40) | NOT NULL |
| entidad_id | bigint | NULL |
| detalle | jsonb | NULL (valores antes y después) |

**Índices:** `(entidad, entidad_id)` y `(ocurrido_en)`. Solo se insertan filas: el usuario de base de datos de la aplicación **no tiene permiso** de `UPDATE` ni `DELETE` sobre esta tabla.

Esto requiere **dos usuarios de PostgreSQL**: `tiqueo_owner`, dueño del esquema, que usa Flyway, y `tiqueo_app`, con permisos limitados, que usa la aplicación en tiempo de ejecución.

---

## 4. Operaciones críticas

### 4.1 Asignar N números (RN-NUM-03, RF-GEN-07)

Todo en **una transacción**:

```sql
-- 1. Reservar el bloque: una sola sentencia atómica, con bloqueo implícito de la fila
UPDATE rifas
   SET ultimo_numero = ultimo_numero + :n, actualizado_en = now()
 WHERE id = :rifa AND estado = 'ACTIVA'
RETURNING ultimo_numero;          -- hasta = valor devuelto; desde = hasta - n + 1
-- Si no devuelve filas → la rifa no está activa → se aborta.

-- 2. INSERT en entregas (desde, hasta)
-- 3. INSERT de N boletas (numero = desde..hasta, copia_actual = 1, clave activa)
-- 4. INSERT de N trabajos_impresion ORIGINAL/PENDIENTE
```

- Si dos operadores confirman a la vez, el segundo espera unos milisegundos al primero y recibe el bloque siguiente. **No hay duplicados ni huecos.**
- Si algo falla, el `ROLLBACK` deshace también el contador.
- El `UNIQUE (rifa_id, numero)` queda como última barrera.

### 4.2 Tomar trabajos (agente)

```sql
UPDATE trabajos_impresion t
   SET estado = 'EN_PROCESO', estacion_id = :e, tomado_en = now(),
       vence_en = now() + interval '60 seconds', intentos = intentos + 1
 WHERE t.id IN (SELECT id FROM trabajos_impresion
                 WHERE estado = 'PENDIENTE'
                    OR (estado = 'EN_PROCESO' AND vence_en < now())
                 ORDER BY id
                 LIMIT :lote
                 FOR UPDATE SKIP LOCKED)
RETURNING *;
```

Recupera automáticamente los trabajos vencidos (RN-PRN-02) y está preparada para varias estaciones en el futuro.

### 4.3 Reimprimir (RF-PRN-05)

En una transacción: se verifica que la boleta esté EMITIDA, se ejecuta `UPDATE boletas SET copia_actual = copia_actual + 1`, se inserta un trabajo REIMPRESION con el nuevo `numero_copia` y el motivo, y se registra en la auditoría.

### 4.4 Conteo de boletas por persona (D-22)

```sql
SELECT count(*) FILTER (WHERE rifa_id = :rifa) AS en_rifa, count(*) AS total
  FROM boletas WHERE cliente_id = :cliente AND estado = 'EMITIDA';
```

El índice `(cliente_id, rifa_id)` lo resuelve; no hace falta guardar un contador aparte.

---

## 5. Trazabilidad de requisitos a tablas

| Regla o requisito | Dónde se garantiza |
|---|---|
| Cédula única y válida (RN-CLI-01) | `UNIQUE` + `CHECK` en clientes |
| Número único por rifa (RN-NUM-01 y 02) | `UNIQUE (rifa_id, numero)` + contador |
| Asignación atómica (RN-NUM-03) | Transacción 4.1 |
| El premio pertenece a la rifa (D-23) | FK compuesta entregas → premios |
| Boleta coherente con su entrega | FK compuesta boletas → entregas |
| Un ganador por premio (RN-GAN-04) | `UNIQUE (premio_id)` en ganadores |
| Solo gana el premio impreso (RN-GAN-02) | FK compuesta ganadores → boletas |
| Copia vigente (RN-PRN-03) | `boletas.copia_actual` + `ganadores.numero_copia` |
| Anulación con trazabilidad (RN-ANU-01) | Tabla anulaciones + estado + auditoría |
| Fallo de impresión sin tocar la numeración (RN-PRN-01) | El estado vive en trabajos_impresion |
| Ningún trabajo perdido (RNF-13) | Cola en base de datos + plazo de expiración |
| La clave de firma entra en el respaldo (RF-CFG-04) | Tabla claves_firma |
| Auditoría inalterable | Sin permisos UPDATE ni DELETE para la aplicación |

---

## 6. Volumen estimado

Supuesto: 500 boletas al día durante un año ≈ 180 000 boletas y 190 000 trabajos. Eso son menos de 100 MB con índices, una carga trivial para PostgreSQL. Un respaldo con `pg_dump` comprimido pesa unos pocos MB.

---

## 7. Migraciones iniciales propuestas (Flyway)

| Versión | Contenido |
|---|---|
| V1 | usuarios, configuracion, auditoria (con sus permisos) |
| V2 | clientes, importaciones, extensiones `pg_trgm` y `unaccent`, función `tq_normalizar` |
| V3 | `usuarios.password_temporal_vence_en` |
| V4 | rifas, premios |
| V5 | claves_firma, entregas, boletas, trabajos_impresion (sin la FK a estaciones, que llega en F6) y la vista `vista_boleta_impresion` |
| V6 | anulaciones |
| V7 | ganadores |
| V8 | estaciones_impresion, estado CANCELADO en trabajos_impresion (F6) |
| V9 | `premios.imagen` (JPG de hasta 800 px, opcional) y `uq_premios_orden` diferible, para reordenar en una sola transacción |
| Siguiente libre | V10 |

Se agrupan por módulo para que cada fase de construcción traiga su propia migración.

---

## 8. Decisiones de este documento (aprobadas como D-32)

1. **"Entregas" en lugar de "emisiones"** como nombre de la tabla de operaciones, porque son gratuitas (D-01).
2. **Se eliminan `historial_reimpresiones` y `ventas`.** Las reimpresiones están en trabajos_impresion, y no hay ventas (D-01).
3. **La clave de firma se guarda en la base de datos** (tabla `claves_firma`) para que el respaldo la incluya y se pueda rotar. *Alternativa:* un archivo aparte, más aislado, que habría que copiar al respaldo por separado.
4. **Se repiten rifa, premio y cliente en boletas**, protegidos con FK compuestas.
5. **No se guarda el detalle por fila de las importaciones**, solo los totales.
6. **Las sesiones de usuario se guardan en memoria**: si se reinicia el servicio, hay que volver a iniciar sesión. Es aceptable con un solo equipo.
7. **Las imágenes de premios** se guardan en la base de datos (máximo 1 MB) y no en carpetas.
8. **Dos usuarios de PostgreSQL**: el dueño del esquema (para las migraciones) y el de la aplicación (sin permisos de borrar ni de modificar la auditoría).

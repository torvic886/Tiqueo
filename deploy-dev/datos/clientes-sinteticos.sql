-- Tiqueo · 50 000 clientes FICTICIOS para desarrollo y pruebas de rendimiento (08_PLAN_PRUEBAS §6, C-23).
-- Nombres combinados al azar y cédulas inventadas que solo cumplen el formato. Nunca usar con datos reales.
--
-- Uso (con la base de desarrollo en Docker y después de crear el administrador):
--   docker compose -f deploy-dev/compose.yml exec -T db psql -U tiqueo_owner -d tiqueo -f - < deploy-dev/datos/clientes-sinteticos.sql
-- Es idempotente: las cédulas que ya existen se omiten.

WITH
  nombres   AS (SELECT ARRAY['Juan','María','Luis','Ana','Carlos','Laura','Andrés','Diana','Jorge','Paola','Camilo',
                             'Natalia','Felipe','Sofía','Julián','Valentina','Diego','Carolina','Santiago','Daniela',
                             'José','Lucía','Miguel','Ángela','Sebastián','Mónica','David','Claudia','Óscar','Beatriz'] AS v),
  apellidos AS (SELECT ARRAY['Pérez','Gómez','Rodríguez','López','Martínez','García','Hernández','Torres','Ramírez',
                             'Vargas','Castro','Rojas','Moreno','Jiménez','Muñoz','Díaz','Ruiz','Álvarez','Romero',
                             'Suárez','Ríos','Salazar','Vélez','Cárdenas','Ortiz','Mejía','Restrepo','Zapata','Quintero',
                             'Ospina'] AS v),
  admin     AS (SELECT id FROM usuarios WHERE rol = 'ADM' ORDER BY id LIMIT 1)
INSERT INTO clientes (cedula, nombres, apellidos, telefono, activo, autoriza_datos_en, creado_en, creado_por)
SELECT
  CASE WHEN i % 3 = 0 THEN (20000000 + i * 13)::text ELSE (1000000000 + i * 97)::text END,
  n.v[1 + get_byte(h, 0) % 30] || CASE WHEN get_byte(h, 4) % 4 = 0 THEN ' ' || n.v[1 + get_byte(h, 1) % 30] ELSE '' END,
  a.v[1 + get_byte(h, 2) % 30] || ' ' || a.v[1 + get_byte(h, 3) % 30],
  '3' || lpad(((i::bigint * 7919) % 1000000000)::text, 9, '0'),
  i % 100 <> 0,
  CASE WHEN i % 20 <> 0 THEN now() - (i % 400) * interval '1 day' END,
  now() - (i % 400) * interval '1 day',
  admin.id
FROM generate_series(1, 50000) AS i
     CROSS JOIN LATERAL (SELECT decode(md5(i::text), 'hex') AS h) azar, nombres n, apellidos a, admin
ON CONFLICT (cedula) DO NOTHING;

ANALYZE clientes;
SELECT count(*) AS clientes FROM clientes;

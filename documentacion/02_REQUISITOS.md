# Tiqueo · Requisitos y reglas de negocio

| Campo | Valor |
|---|---|
| Documento | 02 · Requisitos funcionales, no funcionales y reglas de negocio |
| Fecha | 2026-12-19 |
| Estado | **Aprobado el 2026-12-19**, incluidas las 11 propuestas de la sección 5 (D-31). |
| Fuentes | Brief del proyecto, [análisis inicial](00_ANALISIS_INICIAL.md) y [registro de decisiones](01_DECISIONES.md) (D-01 a D-30) |

**Convenciones**

- **Prioridad.** **M** = obligatorio (lo pediste o se deriva de una decisión aprobada). **O** = opcional (lo propuse yo y aún no está aprobado).
- **Origen.** "Brief" es tu documento inicial; "D-nn" es una decisión aprobada. Los detalles que surgieron al redactar este documento se aprobaron como D-31.
- Los roles son **ADM** (administrador) y **OPE** (operador), según D-07 y D-15.

---

## 1. Alcance

**Dentro del alcance:** administrar rifas promocionales gratuitas con uno o varios premios; registrar clientes por cédula; entregar boletas numeradas en orden; imprimirlas en una Xprinter XP-N160II por USB; controlar la cola de impresión; reimprimir y anular con trazabilidad; registrar los ganadores del sorteo físico en urna; importar clientes desde Excel; reportes; copias de seguridad. Todo en un solo computador y sin internet.

**Fuera del alcance (por ahora):** cobros y pagos (D-01); numeración aleatoria, manual o por rangos (D-03); comprobante para el cliente (D-04); varios computadores; envío digital de boletas; acceso desde internet.

---

## 2. Requisitos funcionales

### 2.1 Acceso y usuarios (SEG)

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-SEG-01 | Iniciar sesión con usuario y contraseña. Cerrar sesión. | M | Brief, D-07 |
| RF-SEG-02 | En el **primer arranque**, crear el administrador inicial. No existen contraseñas predeterminadas. | M | Análisis 5 |
| RF-SEG-03 | ADM crea, edita, desactiva y reactiva usuarios y les asigna el rol ADM u OPE. Ningún usuario se borra. | M | D-07 |
| RF-SEG-04 | ADM restablece la contraseña de un usuario. Cada usuario puede cambiar la suya. | M | D-07 |
| RF-SEG-05 | Cada pantalla y cada acción respetan la tabla de permisos de D-15. | M | D-15 |
| RF-SEG-06 | La sesión se cierra tras **8 horas** o al cerrar sesión. Con 15 minutos de inactividad se bloquea la pantalla y se pide la contraseña. | M | D-31 |

### 2.2 Rifas y premios (RIF)

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-RIF-01 | ADM crea una rifa con nombre (obligatorio), descripción, fecha del sorteo (obligatoria) y autorización (opcional). | M | Brief, D-19 |
| RF-RIF-02 | ADM agrega **uno o varios premios** a la rifa, cada uno con nombre (obligatorio), descripción e imagen opcional (solo para pantalla). Debe existir al menos un premio para activarla. | M | D-23 |
| RF-RIF-03 | La rifa tiene estados: **BORRADOR → ACTIVA → CERRADA → SORTEADA**, y también **CANCELADA**. Las transiciones se describen en RN-RIF-02. | M | D-31 |
| RF-RIF-04 | Con boletas ya entregadas, ADM puede editar **el nombre, los premios (nombre y descripción) y la fecha**. Cada cambio queda en la auditoría con el valor anterior y el nuevo. | M | D-24 |
| RF-RIF-05 | Se pueden tener varias rifas activas a la vez. La barra superior muestra la **rifa activa de trabajo**, que el usuario elige. Se recuerda la última elegida en ese equipo. | M | Brief, D-09 |
| RF-RIF-06 | La ficha de la rifa muestra: boletas entregadas, anuladas, número de participantes, último número y entregas por premio. | M | Brief §8 |

### 2.3 Clientes (CLI)

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-CLI-01 | Registrar un cliente con **cédula, nombres, apellidos y teléfono** (todos obligatorios) y la casilla **"Autorizó el tratamiento de datos personales"**. El sistema guarda la fecha de registro, la fecha de la autorización y el usuario que lo registró. | M | D-20, D-25 |
| RF-CLI-02 | Buscar un cliente por cédula exacta y, en la lista de Clientes, por cédula parcial, nombre o apellido. | M | Brief §5 |
| RF-CLI-03 | ADM edita los datos de un cliente existente; cada cambio queda en la auditoría (los de cédula, con el valor anterior). El OPE solo registra clientes nuevos. | M | D-15 |
| RF-CLI-04 | Activar o desactivar un cliente. | M | D-21 |
| RF-CLI-05 | La ficha del cliente muestra su **historial de boletas** (rifa, premio, número, fecha, estado) y el **conteo de boletas recibidas**, por rifa y en total. | M | Brief, D-22 |

### 2.4 Importación de clientes desde Excel (IMP)

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-IMP-01 | ADM selecciona un archivo **XLSX o XLS** y, si tiene varias hojas, elige una. | M | Brief §5 |
| RF-IMP-02 | El sistema **propone la relación entre columnas** (por el nombre del encabezado) y ADM puede corregirla: cédula, nombres y apellidos (en dos columnas o el nombre completo en una) y teléfono. La relación elegida se recuerda para la próxima importación. | M | Brief §5 |
| RF-IMP-03 | **Vista previa** de todas las filas, clasificadas en: **Nueva**, **Igual** (ya existe con los mismos datos), **Con cambios** (ya existe con datos distintos), **Duplicada en el archivo**, **Incompleta** e **Inválida** (cédula mal formada). Cada fila muestra el motivo. | M | Brief §5 |
| RF-IMP-04 | Las filas "Con cambios" muestran el dato actual junto al nuevo. ADM decide **por fila o para todas**: actualizar u omitir. Por defecto se **omiten**: nada se sobrescribe sin una decisión explícita. | M | Brief §5 |
| RF-IMP-05 | Se importan las filas nuevas y las actualizaciones aceptadas. Al terminar se muestra un **resumen** (creados, actualizados, omitidos, con error). Las filas con error pueden descargarse en un Excel. | M | Brief §5 |
| RF-IMP-06 | Se guarda el **historial de importaciones**: archivo (solo el nombre, no el contenido), fecha, usuario y totales. | M | Brief §5 |
| RF-IMP-07 | Los clientes importados quedan sin la autorización de datos marcada, salvo que el archivo traiga esa columna. La primera vez que reciban boletas, Generar pide marcarla. | M | D-25, D-31 |

### 2.5 Generar boletas (GEN) · pantalla principal

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-GEN-01 | Generar es la **pantalla de inicio** y trabaja sobre la rifa activa (solo si está ACTIVA). | M | D-09 |
| RF-GEN-02 | El operador digita la cédula y pulsa Enter. Si el cliente **existe y está activo**, se muestran sus datos y cuántas boletas tiene en esta rifa. | M | Brief, D-22 |
| RF-GEN-03 | Si el cliente **no existe**, aparece un formulario en la misma pantalla para registrarlo (RF-CLI-01) y luego se continúa, sin cambiar de pantalla. | M | Brief §5 |
| RF-GEN-04 | Si el cliente está **inactivo**, aparece "El cliente está inactivo. ¿Desea activarlo?". Si se responde que sí, se activa y se continúa; si no, se cancela. | M | D-21 |
| RF-GEN-05 | El operador **selecciona el premio**. Si la rifa tiene uno solo, queda seleccionado automáticamente. Se recuerda el último premio usado. | M | D-23 |
| RF-GEN-06 | El operador digita la **cantidad** o usa los botones rápidos (1, 2, 5, 10). No hay límite. Si la cantidad supera **20**, se pide confirmar ("¿Seguro que son 50 boletas?") para evitar errores de digitación. | M | D-11, D-22 |
| RF-GEN-07 | Al confirmar (Enter o F9), el sistema **asigna los números en orden**, registra la entrega y **envía las boletas a imprimir**. Muestra los números asignados y deja la pantalla lista para la siguiente cédula. | M | D-03, D-11, D-12 |
| RF-GEN-08 | Un panel muestra **en vivo** el estado de impresión de cada boleta del lote: en cola, imprimiendo, impresa o fallida. | M | Brief §4 |
| RF-GEN-09 | Al terminar un lote, se pregunta "¿Salieron bien las N boletas?" con las opciones **[Sí]** (Enter) y **[Reimprimir alguna]**. | M | D-16 |
| RF-GEN-10 | Lista de **últimas entregas** del día, con acceso a reintentar o reimprimir. | M | Brief §6 |
| RF-GEN-11 | La pantalla se opera **completa con teclado**. Atajos: F2 (cédula), F9 (generar), Esc (cancelar), Ctrl+K (búsqueda) y Alt+R (reimprimir la última fallida). | M | Análisis 6.3, aprobado con D-09 |
| RF-GEN-12 | Si el cliente no tiene la autorización de datos (por ejemplo, porque se importó), se pide marcarla antes de entregar. | M | D-25, D-31 |

### 2.6 Impresión (PRN)

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-PRN-01 | Cada boleta genera un **trabajo de impresión**. Los trabajos se guardan en la base de datos con estado PENDIENTE, EN_PROCESO, IMPRESO o FALLIDO. | M | Brief §4 |
| RF-PRN-02 | El **agente de impresión** (servicio de Windows) pide los trabajos pendientes, imprime en la Xprinter por USB e informa el resultado y el detalle del error. | M | Brief §4, D-08 |
| RF-PRN-03 | Un error de impresión **no cambia la numeración** ni genera números nuevos. | M | Brief §4 |
| RF-PRN-04 | **Reintentar** un trabajo FALLIDO lo devuelve a PENDIENTE. | M | Brief §4 |
| RF-PRN-05 | **Reimprimir** una boleta crea un trabajo nuevo de tipo REIMPRESIÓN con el motivo (obligatorio), el usuario y el número de copia. La boleta impresa dice "REIMPRESIÓN n.º X". Antes de reimprimir, el operador confirma que retiró la boleta dañada. | M | D-06, D-14 |
| RF-PRN-06 | La barra superior muestra el **estado de la impresora**: lista, con trabajos pendientes o con error. Al hacer clic se abre la cola. | M | D-09 |
| RF-PRN-07 | **Historial de impresión** filtrable por fecha, rifa, estado y tipo (original o reimpresión). | M | Brief §4 |
| RF-PRN-08 | Si el agente no responde, la barra lo indica ("Agente de impresión sin conexión"). Los trabajos esperan en cola sin perderse. | M | Análisis 7.4 |
| RF-PRN-09 | Botón **"Prueba de impresora"** en Configuración: imprime una boleta de muestra (tildes, ñ, QR, logo y corte) sin consumir números. | M | F-04 |

### 2.7 Contenido de la boleta (BOL)

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-BOL-01 | La boleta (80 mm) contiene: logo (si está configurado), nombre visible del negocio o de la aplicación, nombre de la rifa, **premio**, **número grande**, **nombre del cliente**, **cédula**, fecha del sorteo, fecha y hora de entrega, autorización (si existe), **QR firmado**, mensaje de agradecimiento y corte. | M | Brief §4, D-19, D-23, D-26 |
| RF-BOL-02 | El QR contiene la rifa, el número, la cédula, el nombre, el número de copia y la firma HMAC. | M | D-05, D-13 |
| RF-BOL-03 | Las reimpresiones muestran "REIMPRESIÓN n.º X" de forma destacada. | M | D-14 |
| RF-BOL-04 | ADM configura el mensaje de agradecimiento y el nombre visible. | M | Brief §4, P-21 |

### 2.8 Historial y anulaciones (HIS)

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-HIS-01 | Consultar boletas por rifa, premio, número, cédula, fecha, operador y estado. | M | Brief §8 |
| RF-HIS-02 | Ver el detalle de una boleta: entrega, cliente, trabajos de impresión, reimpresiones y anulación. | M | Brief §8 |
| RF-HIS-03 | ADM **anula** una boleta indicando un motivo (obligatorio). La boleta queda ANULADA, se conserva y su número **no se reutiliza**. | M | D-03, D-15 |
| RF-HIS-04 | Consultar las entregas (operación de N boletas) con sus boletas. | M | Brief §11 |

### 2.9 Sorteo y ganadores (GAN)

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-GAN-01 | ADM elige la rifa y **el premio que se está sorteando**. | M | D-18, D-29 |
| RF-GAN-02 | ADM **escanea el QR** de la boleta sacada de la urna o digita el número. | M | D-18 |
| RF-GAN-03 | El sistema **verifica** la firma del QR, que la boleta exista y no esté anulada, que sea la **copia válida** (la más reciente) y que corresponda al **premio que se sortea**. | M | D-13, D-14, D-29 |
| RF-GAN-04 | Si la boleta es de **otro premio**, el sistema dice: "Esta boleta es del premio X: devuélvala a la urna". | M | D-29 |
| RF-GAN-05 | Si es **falsa, anulada o una copia superada**, se muestra la alerta con el motivo y no se acepta. | M | D-13, D-14 |
| RF-GAN-06 | Si es válida, muestra el cliente y ADM **confirma el ganador**. Queda registrado (premio, boleta, fecha y usuario). Cuando todos los premios tienen ganador, la rifa pasa a SORTEADA. | M | D-18 |
| RF-GAN-07 | Acta del sorteo en PDF. | M | F-01, D-18 |
| RF-GAN-08 | Cualquier usuario puede **verificar** una boleta escaneando su QR, sin registrar ganador. | M | F-02 |

### 2.10 Reportes (REP)

Todos se exportan a **Excel y PDF** (Brief §8).

| ID | Reporte | Prioridad |
|---|---|---|
| RF-REP-01 | Boletas por rifa (con filtro por premio) | M |
| RF-REP-02 | Boletas por cliente y búsqueda por cédula | M |
| RF-REP-03 | Cantidad de boletas entregadas por rifa, premio, día y operador | M |
| RF-REP-04 | **Participantes y boletas por persona** (ranking) | M (D-22) |
| RF-REP-05 | Boletas anuladas, con motivo | M |
| RF-REP-06 | Historial de impresión y reimpresiones | M |
| RF-REP-07 | Ganadores | M (D-18) |
| RF-REP-08 | Importaciones de Excel | M |
| RF-REP-09 | Un OPE solo ve los reportes de **sus propias entregas** | M (D-15) |

### 2.11 Configuración, respaldos y auditoría (CFG)

| ID | Requisito | Prioridad | Origen |
|---|---|---|---|
| RF-CFG-01 | ADM configura: nombre visible, logo (PNG o JPG, convertido a monocromo, con vista previa), mensaje de agradecimiento, impresora del agente y carpeta de respaldos. | M | D-26, P-21 |
| RF-CFG-02 | **Copia de seguridad automática diaria** en una carpeta local, con retención de 7 diarias y 4 semanales. | M | D-27, D-31 |
| RF-CFG-03 | Botón **"Copiar respaldo a USB"**: elige una unidad extraíble y copia el último respaldo. | M | D-27 |
| RF-CFG-04 | El respaldo incluye la **clave de firma del QR**. | M | D-13 |
| RF-CFG-05 | **Restaurar** un respaldo, con confirmación doble y un respaldo previo automático. | M | Brief §12 |
| RF-CFG-06 | **Auditoría** consultable por ADM: inicio de sesión, cambios en rifas y clientes, activaciones, anulaciones, reimpresiones, importaciones, ganadores, restauraciones y cambios de configuración. | M | Brief §13 |
| RF-CFG-07 | Búsqueda universal **Ctrl+K**: cédula, número de boleta y acciones. | M | D-09 |
| RF-CFG-08 | ADM activa o desactiva el **acceso desde otros dispositivos** de la red local (apagado por defecto). Se muestran la dirección y un QR para abrirla, y un QR para instalar el certificado de Tiqueo en el dispositivo. | M | D-36 |
| RF-CFG-09 | En Sorteo y en Verificar boleta, el QR se puede leer con la **cámara** del celular o tablet, además del lector USB. | M | D-36 |

---

## 3. Reglas de negocio

### Rifas y premios

| ID | Regla | Origen |
|---|---|---|
| RN-RIF-01 | Una rifa necesita nombre, fecha del sorteo y al menos un premio para pasar a ACTIVA. | D-23 |
| RN-RIF-02 | Transiciones: BORRADOR → ACTIVA; ACTIVA → CERRADA (se dejan de entregar boletas); CERRADA → ACTIVA (reabrir); CERRADA → SORTEADA (todos los premios con ganador); BORRADOR, ACTIVA o CERRADA → CANCELADA. Solo ADM cambia estados. | D-31 |
| RN-RIF-03 | Solo se entregan boletas de rifas **ACTIVAS**. | D-31 |
| RN-RIF-04 | Un premio que ya tiene boletas **no se puede eliminar**; solo se renombra. | D-24 |
| RN-RIF-05 | Los cambios en una rifa no modifican las boletas ya impresas; las reimpresiones usan los datos actuales. | D-24, D-31 |

### Clientes

| ID | Regla | Origen |
|---|---|---|
| RN-CLI-01 | La cédula es **única** y se guarda como texto: solo dígitos, de 4 a 10 cifras. Los puntos, espacios y guiones se quitan al digitarla o importarla. | Brief, D-10, D-17 |
| RN-CLI-02 | Nombres, apellidos y teléfono son obligatorios. Los nombres se guardan sin espacios sobrantes. teléfono de 7 a 10 dígitos. | D-20 |
| RN-CLI-03 | Un cliente inactivo **no recibe boletas** hasta que se active. | D-21 |
| RN-CLI-04 | Ningún cliente se borra; solo se desactiva. | Trazabilidad |
| RN-CLI-05 | Para entregar boletas, el cliente debe tener registrada la autorización de tratamiento de datos. | D-25 |

### Numeración y entrega

| ID | Regla | Origen |
|---|---|---|
| RN-NUM-01 | La numeración es **única por rifa**, consecutiva, empieza en 1 y **no tiene máximo**. Es compartida por todos los premios de la rifa. | D-03, D-12, D-28 |
| RN-NUM-02 | Un número **nunca se repite ni se reutiliza**, aunque la boleta se anule. | D-03 |
| RN-NUM-03 | La asignación de los N números de una entrega es **atómica**: o se asignan todos o ninguno. | Brief §11 |
| RN-NUM-04 | Los números se muestran con **6 cifras** (`000001`); si pasan de 999 999, se muestran con las cifras que tengan. | D-12 |
| RN-NUM-05 | Una entrega pertenece a un cliente, una rifa, **un premio** y un operador, e incluye N ≥ 1 boletas. | D-11, D-23 |
| RN-NUM-06 | No hay límite de boletas por cliente; el sistema lleva el conteo. | D-22 |

### Impresión

| ID | Regla | Origen |
|---|---|---|
| RN-PRN-01 | La impresión es independiente de la asignación: un fallo de impresión no deshace ni crea números. | Brief §4 |
| RN-PRN-02 | Un trabajo EN_PROCESO que no recibe respuesta en **60 s** vuelve a PENDIENTE. | Análisis 7.3 |
| RN-PRN-03 | Cada reimpresión incrementa el **número de copia** de la boleta; solo la copia más reciente es válida para el sorteo. | D-14 |
| RN-PRN-04 | No se puede reimprimir una boleta ANULADA. | Coherencia |
| RN-PRN-05 | Las boletas se imprimen en el orden de su número, una por corte. | Análisis 8.7 |

### Anulación

| ID | Regla | Origen |
|---|---|---|
| RN-ANU-01 | Solo ADM anula, siempre con motivo. La anulación no se puede deshacer. | D-15, D-31 |
| RN-ANU-02 | Una boleta ganadora no se puede anular. | Coherencia |

### Sorteo

| ID | Regla | Origen |
|---|---|---|
| RN-GAN-01 | Todas las boletas de la rifa van a **una sola urna**. | D-28 |
| RN-GAN-02 | Una boleta solo gana el **premio impreso en ella**. Si sale una de otro premio, se devuelve a la urna. | D-29 |
| RN-GAN-03 | Una boleta es válida para ganar si: la firma es correcta, no está anulada, es la copia más reciente y su premio aún no tiene ganador. | D-13, D-14, D-29 |
| RN-GAN-04 | Cada premio tiene **un solo ganador**. un mismo cliente puede ganar más de un premio si sale más de una boleta suya. | D-31 |
| RN-GAN-05 | Se sortea en rifas CERRADAS. cerrar la rifa antes del sorteo para que no se entreguen más boletas. | D-31 |

### Importación

| ID | Regla | Origen |
|---|---|---|
| RN-IMP-01 | La importación **nunca sobrescribe** datos sin una decisión explícita de ADM. | Brief §5 |
| RN-IMP-02 | Si la cédula aparece repetida en el archivo, se importa la primera fila y las demás se marcan como duplicadas. | D-31 |
| RN-IMP-03 | Límite por archivo: **10 MB y 50 000 filas**. | Análisis 5 |

---

## 4. Requisitos no funcionales

| ID | Categoría | Requisito |
|---|---|---|
| RNF-01 | Rendimiento | Buscar un cliente por cédula responde en **< 300 ms**. Confirmar una entrega de hasta 10 boletas responde en **< 1 s**. |
| RNF-02 | Rendimiento | La primera boleta empieza a imprimirse en **< 3 s** desde la confirmación. |
| RNF-03 | Usabilidad | Una entrega a un cliente existente se completa en **≤ 6 s** y con teclado. |
| RNF-04 | Usabilidad | Toda la interfaz está en **español**. Las fechas se muestran como dd/mm/aaaa y la hora en formato de 24 horas, en la zona horaria de Colombia. |
| RNF-05 | Usabilidad | **Diseño responsivo** (D-36): PC desde **1366 × 768**, tablet (768 px o más) y celular (360 px o más). Sin menú lateral en ningún tamaño: en celular, barra de navegación inferior. Áreas táctiles de 44 px como mínimo. Contraste AA. |
| RNF-06 | Disponibilidad | Funciona **sin internet**. Los servicios arrancan al encender el equipo (D-30). |
| RNF-07 | Plataforma | Windows 10 y 11 de 64 bits, con **8 GB de RAM** (P-19, D-30). Consumo total objetivo: **< 1,5 GB**. |
| RNF-08 | Plataforma | Chrome y Edge actualizados en el PC. Chrome (Android) y Safari (iPhone/iPad) actualizados en celulares y tablets (D-36). |
| RNF-09 | Integridad | Restricciones en la base de datos (cédula única, número único por rifa, claves foráneas y estados válidos). Transacciones en las entregas. |
| RNF-10 | Seguridad | Contraseñas con BCrypt. Sesión con cookie HttpOnly y protección CSRF. PostgreSQL y el agente, solo locales. Tiqueo, accesible en la red local solo si se activa, con HTTPS y firewall limitado a redes privadas (D-36). Agente autenticado con un token revocable. |
| RNF-11 | Seguridad | La clave de firma del QR se genera en la instalación y no está en el código ni en el repositorio. |
| RNF-12 | Seguridad | Archivos Excel: límites de tamaño, protección contra zip bombs y fórmulas sin ejecutar. |
| RNF-13 | Confiabilidad | Ningún trabajo de impresión se pierde si el agente, el servicio o el equipo se reinician. |
| RNF-14 | Respaldo | Pérdida máxima de datos aceptada: **un día** (respaldo diario, D-27). La restauración debe estar probada. |
| RNF-15 | Trazabilidad | Ningún dato de negocio se borra físicamente: boletas, clientes, entregas y trabajos se conservan. |
| RNF-16 | Registros | Archivos de log con rotación (Tiqueo y agente) y sin datos personales completos. |
| RNF-17 | Mantenibilidad | Monolito modular (backend) y Angular por funcionalidades con componentes standalone. Migraciones con Flyway. Versiones fijadas. |
| RNF-18 | Pruebas | Pruebas automatizadas de las reglas críticas: asignación concurrente sin duplicados, firma del QR, permisos, importación sin sobrescribir y estados de impresión. |
| RNF-19 | Instalación | Instalador o script para Windows que deja los tres servicios funcionando. Procedimiento de actualización documentado (D-30). |
| RNF-20 | Evolución | La API REST y los roles permiten pasar a varios usuarios o a un servidor sin rediseñar. |

---

## 5. Propuestas aprobadas (D-31)

El 2026-12-19 aprobaste las 11 propuestas siguientes. Los opcionales pasaron a obligatorios.


1. **Estados de la rifa** (BORRADOR, ACTIVA, CERRADA, SORTEADA, CANCELADA) y sus transiciones (RN-RIF-02 y 03).
2. **Cerrar la rifa antes del sorteo** (RN-GAN-05).
3. **Un mismo cliente puede ganar más de un premio** (RN-GAN-04).
4. **Confirmar cantidades mayores a 20** (RF-GEN-06).
5. **Sesión de 8 horas y bloqueo tras 15 minutos de inactividad** (RF-SEG-06).
6. **Teléfono de 7 a 10 dígitos** (RN-CLI-02).
7. **Clientes importados sin autorización de datos**: se pide marcarla la primera vez que reciban boletas (RF-IMP-07, RF-GEN-12).
8. **Reimpresiones con los datos actuales de la rifa** (RN-RIF-05).
9. **Anulación irreversible** (RN-ANU-01).
10. **Tiempos y límites**: 60 s para el plazo de impresión, 10 MB y 50 000 filas por Excel, retención de 7 respaldos diarios y 4 semanales.
11. **Opcionales:** prueba de impresora (RF-PRN-09), acta PDF (RF-GAN-07) y verificar boleta (RF-GAN-08).

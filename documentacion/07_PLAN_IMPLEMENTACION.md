# Tiqueo · Plan de implementación

| Campo | Valor |
|---|---|
| Documento | 07 · Plan de implementación |
| Fecha | 2026-12-19 |
| Estado | **Aprobado el 2026-12-19** (D-38). |
| Base | Documentos 00 a 06 aprobados · decisiones D-01 a D-37 |

---

## 1. Cómo trabajaremos

- **Por fases cortas y verificables.** Cada fase termina con algo que **puedes ver y probar** en el navegador, o en papel en el caso de la impresión.
- **Al inicio de cada fase** se presenta el alcance concreto (pantallas, endpoints y migración). **Al final** se informan las pruebas ejecutadas y sus resultados reales, lo que quedó pendiente y los documentos actualizados.
- **Ninguna regla aprobada se cambia sin una decisión nueva** registrada en [01_DECISIONES.md](01_DECISIONES.md).
- **Los commits los haces tú** (o me pides hacerlos). Al cerrar cada fase dejo los cambios listos y un mensaje de commit propuesto.
- **Solo datos sintéticos** en desarrollo y en pruebas.

### Definición de "terminado" (para todas las fases)

1. El código compila sin advertencias nuevas: `mvnw verify` y `ng build` pasan.
2. Las pruebas de la fase pasan ([08_PLAN_PRUEBAS.md](08_PLAN_PRUEBAS.md)), y también las de fases anteriores.
3. Las migraciones Flyway se aplican sobre una base vacía y sobre la base de la fase anterior.
4. Las pantallas siguen los mockups aprobados y funcionan en PC, tablet y celular.
5. La documentación técnica está actualizada: un registro de cambios y las fichas afectadas.
6. **Revisaste el resultado** y lo aceptaste.

---

## 2. Fases

**Tamaño relativo:** S (pequeña), M (mediana) o L (grande). Es una referencia de esfuerzo, no un compromiso de fechas.

```mermaid
flowchart LR
  F2[F2 Esqueleto] --> F3[F3 Clientes] --> F4[F4 Rifas] --> F5[F5 Generar]
  F5 --> F7[F7 Historial] --> F8[F8 Sorteo] --> F9[F9 Importación] --> F10[F10 Reportes]
  F10 --> F11[F11 Configuración<br/>y respaldos] --> F12[F12 Acceso en red]
  F12 --> F1[F1 Prueba de<br/>impresión] --> F6[F6 Impresión] --> F13[F13 Instalador<br/>y piloto]
```

**Orden vigente (D-45, 2026-12-22):** la impresión (F1 y F6) queda para el final, justo antes del instalador y el piloto. Los números de fase no cambian. Consecuencias:

- Lo que depende de la impresora se completa en F6: cola de impresión, reintentar, reimprimir, "¿Salieron bien?" y la prueba con boletas impresas del sorteo (F8).
- Mientras tanto, las boletas quedan "En cola". **Antes de conectar el agente** hay que vaciar o confirmar esa cola, para que no se impriman de golpe todas las boletas de prueba.
- El agente **no debe imprimir boletas ANULADAS** aunque su trabajo siga pendiente.
- Las migraciones se numeran en el orden en que se construyen.

### F1 · Prueba de concepto de impresión (S) · **la mayor prioridad de riesgo**

| | |
|---|---|
| **Objetivo** | Confirmar con tu Xprinter XP-N160II real, por USB, que la boleta diseñada se imprime bien. |
| **Entregables** | Un programa Java mínimo (base del futuro agente) que imprime la boleta de los mockups: tildes y ñ, número grande, QR nativo (o imagen si el nativo falla), logo en blanco y negro, corte entre boletas, 5 boletas seguidas y la marca "REIMPRESIÓN n.º 2". Incluye el modo `--simular`. |
| **Terminado cuando** | Tienes en la mano las boletas impresas y confirmas: (1) tildes y ñ correctas; (2) el QR se lee con un celular y con un lector; (3) el corte funciona; (4) el logo se ve bien; (5) qué pasa si se abre la tapa o se acaba el papel. Se registra la página de códigos y el modo de QR que funcionaron. |
| **Necesita de ti** | La impresora conectada por USB a este equipo, con el controlador instalado y papel. |
| **Riesgo que cierra** | Análisis §8 (8.1 a 8.7). |

### F2 · Esqueleto del proyecto (M)

| | |
|---|---|
| **Entregables** | Repositorio git; POM padre con `backend` y `agente`; Angular 21 con PrimeNG 21 (D-40), Tailwind 4, Lucide e Inter local; `deploy-dev/compose.yml` (PostgreSQL 17); Flyway **V1** (usuarios, configuración y auditoría, con los dos usuarios de base de datos); seguridad: login, sesión, CSRF, primer administrador (F8 de los flujos), bloqueo por intentos fallidos e inactividad; shell responsivo (barra superior, barra inferior, rifa activa vacía e indicador de impresora simulado); manejo global de errores; prueba de arquitectura (ArchUnit). |
| **Terminado cuando** | `docker compose up` + `mvnw spring-boot:run` + `ng serve` permiten crear el administrador, entrar, salir y ver el shell vacío en PC y celular. Las pruebas de seguridad pasan. |
| **Requisitos** | RF-SEG-01 a 06, RNF-10, RNF-17 |
| **Estado (2026-12-19)** | **Construida, pendiente de tu visto bueno.** Backend: 28 pruebas pasan (seguridad, permisos de base de datos y arquitectura). Frontend: 17 pruebas pasan; compila para producción (145 kB comprimidos en la carga inicial). Probado en el navegador: crear administrador, entrar, bloqueo de pantalla (resiste recargar la página), contraseña equivocada al desbloquear, salir y volver a la pantalla pedida tras el login; vista de PC y celular. Diferencia con el flujo F8: tras crear el administrador se va a Generar, porque Configuración y Rifas aún no existen. P-25 resuelta con D-40 (Angular 21 + PrimeNG 21). |

### F3 · Clientes (M)

| | |
|---|---|
| **Entregables** | Migración **V2**. Lista con búsqueda (cédula y nombre con `pg_trgm`), ficha con historial (vacío hasta F5), alta, edición (ADM), activar y desactivar, autorización de datos. Usuarios: gestión desde Configuración (ADM). |
| **Terminado cuando** | Las validaciones de cédula y teléfono coinciden en el frontend y el backend. Una cédula duplicada se rechaza con un mensaje claro. La búsqueda responde en menos de 300 ms con 50 000 clientes sintéticos. |
| **Requisitos** | RF-CLI-01 a 05, RN-CLI-01 a 05, RF-SEG-03 y 04 |
| **Estado (2026-12-19)** | **Construida; decisiones aprobadas (D-41) y reglas de seguridad D-42 añadidas.** Backend: 59 pruebas pasan (C-13 en el backend y en la base de datos, permisos por rol, auditoría, conflicto de edición, usuarios). Frontend: 24 pruebas pasan (C-13 en el formulario). Esqueletos de carga en la lista, la ficha y Usuarios. C-23 medido con 50 000 clientes sintéticos: todas las búsquedas responden en menos de 65 ms. Probado en el navegador en PC y celular: buscar sin tildes, registrar (cédula y teléfono con separadores), editar, desactivar con confirmación, crear un operador. Las decisiones tomadas durante la fase están en 01_DECISIONES («Decisiones de F3 por aprobar»). |

### F4 · Rifas y premios (M)

| | |
|---|---|
| **Entregables** | Migración **V4**. Lista y ficha de rifas, premios, estados y transiciones, edición con auditoría, selector de rifa activa funcional. |
| **Terminado cuando** | Puedes crear una rifa con 3 premios, activarla, cerrarla y reabrirla. Los cambios después de entregar quedan auditados. Las transiciones inválidas se rechazan. |
| **Requisitos** | RF-RIF-01 a 06, RN-RIF-01 a 05 |
| **Estado (2026-12-19)** | **Construida; decisiones aprobadas (D-43).** La migración es la **V4** (la V3 se usó para la contraseña temporal). Backend: 69 pruebas pasan (9 de rifas: crear con 3 premios, activar, cerrar y reabrir; transiciones inválidas; validaciones; permisos; auditoría con valor anterior y nuevo; autorización bloqueada con boletas; motivo al cancelar). Frontend: 29 pruebas pasan. Probado en el navegador en PC y celular. Los indicadores de boletas, participantes y anuladas (RF-RIF-06) llegan en F5, cuando existan las boletas. Las decisiones tomadas durante la fase están en 01_DECISIONES («Decisiones de F4»). |

### F5 · Generar boletas (L) · **núcleo**

| | |
|---|---|
| **Entregables** | Migración **V5** (entregas, boletas, claves de firma y cola de impresión; las anulaciones van con el historial en F7). Servicio de asignación atómica, firma HMAC del QR, pantalla **Generar** completa (flujo F1 con todas sus ramas y atajos de teclado), "Últimas entregas" y conteo por persona. La impresión queda **encolada** (los trabajos se crean, pero todavía no hay agente). |
| **Terminado cuando** | Con un cliente existente, una entrega se hace con 3 pulsaciones de Enter en 6 segundos o menos. **La prueba de concurrencia** (varios hilos entregando a la vez) termina sin duplicados ni huecos. El QR generado se verifica y una alteración se detecta. |
| **Requisitos** | RF-GEN-01 a 12, RN-NUM-01 a 06, RF-BOL-02, D-13 |
| **Estado (2026-12-20)** | **Construida; decisiones aprobadas (D-44).** Backend: 79 pruebas pasan (7 de entregas: numeración compartida por los premios, **20 entregas simultáneas sin duplicados ni huecos**, QR que detecta número, cédula o copia alterados, nada se asigna si la rifa no está activa, cliente inactivo o sin autorización, premio de otra rifa, el operador solo ve sus entregas, premio con boletas no se retira). Frontend: 31 pruebas pasan. Probado en el navegador en PC y celular: cliente nuevo registrado en la misma pantalla, cliente inactivo, confirmación desde 21 boletas, Esc y entrega con 3 pulsaciones de Enter. Reimprimir (Alt+R) y "¿Salieron bien?" se completan en F6, cuando el agente imprima. Las decisiones de la fase están en 01_DECISIONES («Decisiones de F5»). |

### F6 · Impresión: cola y agente (L)

| | |
|---|---|
| **Entregables** | Migración con el siguiente número libre. API del agente (tomar, resultado, latido y logo), estación local con token, agente completo (a partir de F1): plantilla ESC/POS, logo, duplicados, latido y modo simulación. Panel de impresión en vivo en Generar, "¿Salieron bien?", reintentar, reimprimir con copia y motivo, indicador de la barra superior y "Prueba de impresora". |
| **Terminado cuando** | Un lote de 20 boletas se imprime completo. Las pruebas de fallo pasan: sin papel, impresora apagada, agente detenido a mitad de un lote, PC reiniciado. **Ningún número cambia y ningún trabajo se pierde.** |
| **Requisitos** | RF-PRN-01 a 09, RF-BOL-01 a 04, RN-PRN-01 a 05, RNF-13 |
| **Depende de** | F1 (resultados de la prueba física) |
| **Estado (2026-12-22)** | **Construida en modo simulación; decisiones aprobadas (D-52)** (01_DECISIONES, «Decisiones de F6»); **abierta hasta hacer F1**. Migración **V8**. Backend: 155 pruebas pasan (12 nuevas de impresión). Agente: 13. Frontend: 58. En el navegador, con el agente simulado: un lote de 20 en el que se detuvo el agente en la boleta 14 terminó con 20 impresas, una vez cada una y sin cambiar números; también sin papel, atasco con reintento, "Sí salió", reimpresión, clave renovada, Tiqueo reiniciado y vista de celular. **Pendiente (F1):** tildes, QR en papel, corte, logo, qué informa Windows sin papel o con la tapa abierta, y reiniciar el PC con la impresora real. |

### F7 · Historial, anulaciones y auditoría (M)

| | |
|---|---|
| **Entregables** | Migración **V6** (anulaciones). Historial (boletas y entregas con filtros; la cola de impresión se agrega en F6), detalle de boleta, anulación (ADM), consulta de auditoría y búsqueda universal Ctrl+K. |
| **Terminado cuando** | Una boleta anulada queda tachada y no se puede reimprimir ni anular dos veces. Cada acción crítica aparece en la auditoría. El OPE solo ve sus propias entregas. |
| **Requisitos** | RF-HIS-01 a 04, RF-CFG-06 y 07, RN-ANU-01 y 02 |
| **Estado (2026-12-22)** | **Construida; decisiones aprobadas (D-46)** (01_DECISIONES, «Decisiones de F7»). Backend: 86 pruebas pasan (6 nuevas de historial: filtros, motivo obligatorio, número no reutilizado, **8 anulaciones simultáneas registran una sola**, permisos del operador y auditoría). Frontend: 37 pruebas pasan. Con 200 000 boletas y 50 000 clientes sintéticos, las consultas SQL del historial tardan menos de 90 ms. Probado en el navegador como administrador, en PC y celular. **Pendiente:** no reimprimir una boleta anulada (F6) y no anular una ganadora (RN-ANU-02, F8). |

### F8 · Sorteo y ganadores (M)

| | |
|---|---|
| **Entregables** | Migración **V7**. Pantalla de sorteo (flujo F5 de los flujos), validaciones (firma, anulada, copia superada y otro premio), registro del ganador, paso a SORTEADA, acta PDF, pantalla Verificar boleta y lectura con la cámara. |
| **Terminado cuando** | Un simulacro con boletas impresas reales cubre todos los casos: válida, de otro premio, copia superada, anulada y QR falsificado a mano. El acta PDF refleja el simulacro. Mientras no haya impresora (D-45), el simulacro se hace con el QR en pantalla y se repite con boletas impresas al cerrar F6. |
| **Requisitos** | RF-GAN-01 a 08, RN-GAN-01 a 05, RF-CFG-09 |
| **Estado (2026-12-22)** | **Construida; decisiones aprobadas (D-47)** (01_DECISIONES, «Decisiones de F8»). Backend: 95 pruebas pasan (8 nuevas del sorteo: sorteo completo con acta, boletas falsas, anuladas, superadas, inexistentes y de otra rifa, **un solo ganador con registros simultáneos**, una boleta no puede quedar ganadora y anulada a la vez, permisos). Frontend: 39 pruebas pasan. Probado en el navegador en PC y celular con el QR de una boleta sintética y una cámara simulada. **Pendiente:** el simulacro con boletas impresas (al cerrar F6), un lector USB real (con teclado en español puede cambiar `|` y `=`: hay que configurarlo) y la cámara de un celular real (necesita HTTPS, F12). |

### F9 · Importación Excel (M)

| | |
|---|---|
| **Entregables** | Asistente de 4 pasos (flujo F6), relación de columnas recordada, clasificación de filas, decisiones por fila o para todas, resumen, descarga de errores e historial. |
| **Terminado cuando** | Un archivo de prueba con todos los casos (nuevas, iguales, con cambios, duplicadas, incompletas, inválidas, XLS antiguo, archivo dañado y archivo demasiado grande) da el resultado esperado. **No se sobrescribe nada sin una decisión.** |
| **Requisitos** | RF-IMP-01 a 07, RN-IMP-01 a 03, RNF-12 |
| **Necesita de ti** | Un Excel de ejemplo **con datos ficticios** y la estructura real (P-16). |
| **Estado (2026-12-22)** | **Construida; decisiones aprobadas (D-48)** (01_DECISIONES, «Decisiones de F9»). **Adaptada al Excel del negocio** (Nombre, Cédula, Cel): separa el nombre completo (D-55). No necesitó migración: la tabla `importaciones` existe desde V2. Backend: 106 pruebas pasan (11 nuevas: todas las clases de fila, nada se sobrescribe sin decisión, cliente editado durante la revisión, doble confirmación, `.xls` antiguo, archivos dañados o maliciosos, límites y permisos). Con 50 000 filas, leer y revisar tarda unos 2,4 s y guardar unos 2,9 s. Frontend: 44 pruebas pasan. Probado en el navegador en PC y, hasta la vista previa, en celular. **Pendiente:** probar con un archivo con la estructura real del negocio (P-16). |

### F10 · Reportes (M)

| | |
|---|---|
| **Entregables** | Pantalla de Reportes con indicadores y gráfico, los 8 reportes en Excel (Apache POI) y PDF (OpenPDF, el mismo del acta de F8), y el filtro "solo lo propio" para OPE. |
| **Terminado cuando** | Cada reporte cuadra con el conteo de la base de datos sobre datos sintéticos conocidos. |
| **Requisitos** | RF-REP-01 a 09 |
| **Estado (2026-12-22)** | **Construida; decisiones aprobadas (D-49)** (01_DECISIONES, «Decisiones de F10»). Sin migración: solo consultas. Backend: 115 pruebas pasan (8 nuevas: cada reporte cuadra con datos conocidos, hora de Colombia, PDF, permisos y topes). Con 200 000 boletas, los indicadores tardan 0,3 s y el Excel completo 6 s. Frontend: 47 pruebas pasan. Probado en el navegador en PC y celular. De paso se corrigió la barra superior, que se salía de la pantalla a 1366 px. **Pendiente:** el reporte de impresión solo tendrá resultados reales al cerrar F6. |

### F11 · Configuración y respaldos (M)

| | |
|---|---|
| **Entregables** | Configuración general y de la boleta (nombre visible, logo con vista previa y mensaje), respaldo diario y al arrancar, retención, copia a USB con verificación y restauración en modo mantenimiento. |
| **Terminado cuando** | Un respaldo se restaura en una base limpia y Tiqueo funciona con esos datos, **incluida la verificación del QR** de boletas impresas antes del respaldo. |
| **Requisitos** | RF-CFG-01 a 05, D-27, RNF-14 |
| **Estado (2026-12-22)** | **Construida; decisiones aprobadas (D-50)** (01_DECISIONES, «Decisiones de F11»). Sin migración. Backend: 135 pruebas pasan (20 nuevas; la C-21 restaura en una base limpia, con otra clave de firma, y el QR anterior sigue siendo válido). Frontend: 51 pruebas pasan. Probado en el navegador en PC y celular, incluida una restauración real de la base de desarrollo. De paso se corrigieron los avisos (toast), que se cortaban en el celular. **Pendiente:** la copia a una memoria USB real, y los programas de PostgreSQL instalados en Windows (I-04 e I-05, en F13); en desarrollo se usan los del contenedor. El logo y el texto se imprimirán al cerrar F6. |

### F12 · Acceso desde tablet y celular (M)

| | |
|---|---|
| **Entregables** | HTTPS en el puerto 8443 con la autoridad de certificación de Tiqueo, interruptor de acceso, regla de firewall en el perfil privado, QR de conexión y de instalación del certificado, y nombre `tiqueo.local` o instrucciones de IP fija. Revisión responsiva de **todas** las pantallas. |
| **Terminado cuando** | Desde un celular Android y uno iPhone en el mismo Wi-Fi se entra, se generan boletas que salen por la Xprinter del PC y se escanea un QR con la cámara. Con el interruptor apagado, el celular no puede conectarse. |
| **Requisitos** | D-36, D-37, RF-CFG-08 y 09, RNF-05 y 08 |
| **Estado (2026-12-22)** | **Construida; decisiones aprobadas (D-51); falta la prueba con celulares reales** (01_DECISIONES, «Decisiones de F12»). Sin migración. Backend: 143 pruebas pasan (8 nuevas, con HTTPS y certificados reales: apagado no escucha, otra dirección o un celular sin el certificado se rechazan, cambio de IP, puerto ocupado, permisos). Frontend: 55 pruebas pasan. El certificado también lo aceptan OpenSSL y Windows. Se midieron las 16 pantallas a 360, 768 y 1366 px y se corrigieron Historial y Usuarios. **Pendiente:** D-02, D-03 y D-04 con un Android y un iPhone (certificado, cámara y firewall); imprimir desde el celular se prueba al cerrar F6. |

### F13 · Instalador, actualización y piloto (L)

| | |
|---|---|
| **Entregables** | `TiqueoSetup.exe` (Inno Setup, WinSW, `jlink` y PostgreSQL en ZIP), procedimiento de actualización con respaldo previo, manual breve de uso y de recuperación. |
| **Terminado cuando** | (1) La instalación funciona en un **Windows limpio** (máquina virtual) con 8 GB de RAM. (2) Una actualización simulada de la versión N a la N+1 conserva los datos. (3) El consumo total es menor de 1,5 GB. (4) **Piloto en el negocio:** una jornada real atendiendo clientes sin incidentes bloqueantes. |
| **Requisitos** | D-30, RNF-06, RNF-07, RNF-19 |
| **Estado (2026-12-22)** | **En curso.** Hecho sin descargar nada: `instalador/empaquetar.ps1` arma el programa con su propio Java (144 MB) y arrancó con una base vacía (Flyway V1 a V8, pantallas y agente simulado; unos 380 MB de RAM entre los dos, sin contar PostgreSQL). Manual en [09_MANUAL_DE_USO.md](09_MANUAL_DE_USO.md). Java reducido con `jlink` en lugar de `jpackage` (D-53). Los archivos del instalador, la actualización y la desinstalación están **escritos, pero sin ejecutar completos**; se probaron por partes la sintaxis, las plantillas, los permisos de carpetas, los puertos, el SQL y las rutas con espacios. Decisiones aprobadas (D-54). El 2026-12-23 se revisaron los requisitos contra el código y se completó lo que faltaba sin internet: resumen de la rifa, boletas del cliente por rifa, imagen y orden de los premios, contraste, primer arranque, registros sin cédulas y las pruebas C-02, C-04, C-05 y C-22 (177 backend y 68 frontend). **Pendiente:** recorridos completos con Playwright, descargar Inno Setup, WinSW y PostgreSQL para Windows, armar `TiqueoSetup.exe`, prueba en un Windows limpio y piloto. |

---

## 3. Riesgos del plan

| Riesgo | Efecto | Mitigación |
|---|---|---|
| La impresora no se comporta como se espera | Cambios en la plantilla o en el agente | F1 antes de F6. Al quedar al final (D-45), un problema se descubriría tarde: conviene hacer F1 en cuanto haya impresora |
| Cambios de requisitos a mitad de una fase | Retrabajo | Toda nueva regla pasa por una decisión registrada y se agenda en la fase que corresponde |
| PrimeNG o Angular publican una versión mayor durante el desarrollo | Incompatibilidades | Versiones fijadas; se actualiza solo entre fases y con una decisión |
| El equipo del negocio es más lento de lo estimado | Mala experiencia | Medir en F5 y F6 con el perfil de producción; prueba en el equipo real antes de F13 |
| No hay un Excel de ejemplo a tiempo | F9 bloqueada | F9 puede ir después de F10 y F11 |

---

## 4. Decisiones de este plan (aprobadas como D-38)

1. **El orden de las fases** (F2 a F13), con **F1 en cuanto la impresora esté conectada**. Clientes (F3) va antes que Rifas (F4) para que las migraciones Flyway V2 y V3 se apliquen en orden.
2. **La definición de "terminado"** de la sección 1.
3. **Los reportes PDF:** se eligió OpenPDF al construir el acta del sorteo (F8).
4. **Piloto de una jornada** como último criterio antes de usar Tiqueo en producción.

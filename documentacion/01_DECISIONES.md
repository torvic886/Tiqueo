# Tiqueo · Registro de decisiones

| Campo | Valor |
|---|---|
| Documento | 01 · Decisiones |
| Última actualización | 2026-12-19 |
| Origen | Respuestas del usuario a las preguntas del [análisis inicial](00_ANALISIS_INICIAL.md) |

Estados posibles: **APROBADA** (la decidiste tú), **PROPUESTA** (consecuencia que sugiero y está pendiente de tu visto bueno) o **ABIERTA** (falta tu respuesta).

---

## Decisiones aprobadas

| ID | Decisión | Pregunta de origen | Fecha |
|---|---|---|---|
| D-01 | Las boletas **se entregan gratis**. No se cobran ni se registran pagos. | P-01 | 2026-12-19 |
| D-02 | El ganador se elige con un **sorteo físico en urna**: se saca una boleta impresa. | P-02 | 2026-12-19 |
| D-03 | La numeración es **solo consecutiva** (en orden), **sin máximo ni rango**: se imprimen y reparten boletas hasta el día del sorteo. | P-05, P-06 | 2026-12-19 |
| D-04 | Se imprime **una sola copia por boleta**, y esa copia **va a la urna**. | Nueva | 2026-12-19 |
| D-05 | El QR lleva **los datos del cliente más una firma digital**, para detectar boletas inventadas o alteradas. | P-15 (QR) | 2026-12-19 |
| D-06 | Una boleta dañada **se reimprime con el mismo número y la marca "REIMPRESIÓN"**. Se registran el motivo y el usuario, y la original dañada se descarta. | P-15 | 2026-12-19 |
| D-07 | Habrá **un administrador y operadores**. | P-07 | 2026-12-19 |
| D-08 | La impresora se conecta **por USB**. | P-18 | 2026-12-19 |
| D-09 | Interfaz **híbrida F+A+C**: barra superior con rifa activa, cinco destinos, búsqueda con Ctrl+K e indicador de impresora. La pantalla de inicio es **Generar**. | Sección 6 | 2026-12-19 |
| D-10 | Los participantes se identifican **solo con cédula colombiana** (únicamente números). | P-08 | 2026-12-19 |
| D-11 | La operación principal es: "imprime N boletas" para el cliente y se imprimen en ese momento. | Comentario del usuario | 2026-12-19 |
| D-12 | Cada rifa tiene un contador `ultimo_numero`. Se asigna con el bloqueo de la fila de la rifa, dentro de una transacción, con `UNIQUE (rifa_id, numero)`. Los números empiezan en 1 y se muestran con 6 cifras. | Consecuencias de D-03 | 2026-12-19 |
| D-13 | El QR contiene la rifa, el número, la cédula, el nombre, el número de copia y una firma HMAC-SHA256 con una clave secreta propia de la instalación. La clave se incluye en las copias de seguridad. | Consecuencias de D-05 | 2026-12-19 |
| D-14 | La reimpresión lleva la marca "REIMPRESIÓN n.º", y el número de copia va dentro de la firma. Antes de reimprimir, el operador confirma que retiró la boleta dañada. | Consecuencias de D-06 | 2026-12-19 |
| D-15 | Permisos del operador y del administrador, según la tabla de la sección "De D-07". | Consecuencias de D-07 | 2026-12-19 |
| D-16 | Después de cada lote se pregunta "¿Salieron bien las N boletas?"; Enter responde que sí. | Consecuencias de D-08 | 2026-12-19 |
| D-17 | La cédula se valida como solo dígitos, entre 4 y 10 cifras; los puntos se quitan automáticamente. | Consecuencias de D-10 | 2026-12-19 |
| D-18 | Se incluye el módulo "Registrar ganador", que verifica la firma del QR de la boleta sacada de la urna. El acta en PDF (F-01) queda como opcional. | Consecuencias de D-02 | 2026-12-19 |
| D-19 | Cada rifa tiene un campo opcional **"Autorización"**. Si está lleno, se imprime en la boleta. | P-04 | 2026-12-19 |
| D-20 | Datos obligatorios del cliente: **cédula, nombres, apellidos y teléfono**. | P-09 | 2026-12-19 |
| D-21 | Un cliente **inactivo no recibe boletas**. Al buscarlo, Generar avisa: "El cliente está inactivo. ¿Desea activarlo?". Si se responde que sí, se activa (queda registrado quién lo hizo) y la operación continúa. | P-10 | 2026-12-19 |
| D-22 | **No hay límite** de boletas, pero se lleva el **registro de cuántas boletas recibe cada persona** (por rifa y en total). El dato se ve en Generar y en los reportes. | P-11 | 2026-12-19 |
| D-23 | Una rifa puede tener **varios premios**. Al generar, el operador **selecciona el premio**, y la boleta queda asociada a ese premio e imprime su nombre. | P-12 | 2026-12-19 |
| D-24 | Después de entregar boletas se pueden editar el **nombre, los premios y la fecha** de la rifa. Los cambios quedan en la auditoría y las boletas ya impresas no cambian. | P-13 | 2026-12-19 |
| D-25 | Al registrar un cliente se marca la casilla **"Autorizó el tratamiento de datos personales"** y se guarda la fecha (Ley 1581 de 2012). | P-17 | 2026-12-19 |
| D-26 | La boleta lleva un **logo configurable**, que se carga en Configuración. | P-22 | 2026-12-19 |
| D-27 | **Copia de seguridad automática diaria** en una carpeta local, con la opción de copiarla a una memoria USB. | P-20 | 2026-12-19 |
| D-28 | **Una sola numeración por rifa** (confirma D-12): los números no se repiten aunque las boletas sean de premios distintos. **Todas las boletas van a una sola urna.** | P-23 | 2026-12-19 |
| D-29 | En el sorteo, si sale una boleta de **otro premio**, **se devuelve a la urna** y se saca otra. En "Registrar ganador", Tiqueo avisa "Esta boleta es del premio X: devuélvala a la urna" y solo acepta como ganadora una boleta válida del premio que se está sorteando. | P-24 | 2026-12-19 |
| D-30 | **Docker solo para desarrollo** (y para un futuro servidor). En el equipo del negocio, **instalación nativa en Windows**: PostgreSQL, Tiqueo (Spring Boot, que también sirve Angular) y el agente de impresión, los tres como servicios de Windows y con un instalador o script propio. | P-19b | 2026-12-19 |
| D-31 | Se aprueban las 11 propuestas de [02_REQUISITOS.md §5](02_REQUISITOS.md): estados de la rifa, cerrar antes del sorteo, un cliente puede ganar varios premios, confirmar cantidades mayores a 20, sesión de 8 h con bloqueo a los 15 min, teléfono de 7 a 10 dígitos, autorización pedida a clientes importados, reimpresión con datos actuales, anulación irreversible, tiempos y límites, y los opcionales (prueba de impresora, acta PDF y verificar boleta). | 02_REQUISITOS §5 | 2026-12-19 |
| D-32 | Se aprueban las 8 decisiones del [modelo de datos](03_MODELO_DATOS.md) (§8): tabla "entregas"; sin las tablas historial_reimpresiones ni ventas; clave de firma en la base de datos (tabla claves_firma, con rotación); rifa, premio y cliente repetidos en boletas con FK compuestas; importaciones solo con totales; sesiones en memoria; imágenes de premios en la base de datos (máximo 1 MB); dos usuarios de PostgreSQL (dueño del esquema y aplicación). | 03_MODELO_DATOS §8 | 2026-12-19 |
| D-33 | Se aprueban los 9 puntos de la [arquitectura](04_ARQUITECTURA.md) (§11): repositorio único con POM padre; módulos sin ciclos verificados por una prueba; agente sin Spring con polling de 1 s y RAW; QR `TQ1` con HMAC de 16 bytes; polling para el estado en vivo; puertos 8080 y 5433; Inno Setup + WinSW + jpackage + PostgreSQL en ZIP; bloqueo de login a los 5 intentos durante 5 minutos; respaldo al arrancar si se omitió. | 04_ARQUITECTURA §11 | 2026-12-19 |
| D-34 | Se aprueban los 6 puntos de los [flujos](05_FLUJOS.md): confirmaciones solo por falta de autorización o cantidad > 20; motivos predefinidos de reimpresión; número digitado sin QR permitido con advertencia y constancia en el acta; análisis de importación válido 30 minutos; asistente de primer arranque; la restauración exige escribir RESTAURAR. | 05_FLUJOS | 2026-12-19 |
| D-35 | Se aprueban los [mockups v1](06_MOCKUPS.md) (estilo, pantalla Generar, contenido de la boleta). | 06_MOCKUPS | 2026-12-19 |
| D-36 | La aplicación debe ser **responsiva** y usarse **también desde tablet o celular** conectados a la misma red local. Esto modifica D-30, que solo permitía el acceso desde el propio equipo. | Comentario del usuario | 2026-12-19 |
| D-37 | Se aprueban las propuestas de acceso en red de D-36: solo se expone el puerto de Tiqueo, con firewall limitado a redes privadas; HTTPS en la red local con una autoridad de certificación propia de Tiqueo; interruptor "Permitir acceso desde otros dispositivos" apagado por defecto; IP fija o reservada (o `tiqueo.local`); escaneo con la cámara en Sorteo y Verificar. | D-36 | 2026-12-19 |
| D-38 | Se aprueba el [plan de implementación](07_PLAN_IMPLEMENTACION.md): fases F1 a F13 en ese orden (F1 en cuanto la impresora esté conectada; Clientes antes que Rifas), definición de "terminado", motor PDF elegido en F10 y piloto de una jornada antes de producción. | 07 | 2026-12-19 |
| D-39 | Se aprueba el [plan de pruebas](08_PLAN_PRUEBAS.md): Testcontainers con PostgreSQL real, Playwright desde F5, reglas críticas C-01 a C-23 como mínimo y protocolos manuales de impresora, dispositivos e instalación. | 08 | 2026-12-19 |
| D-40 | **Angular 21 + PrimeNG 21.1.10 (MIT)** en lugar de Angular 22 + PrimeNG 22. Desde la versión 22, PrimeNG exige una clave de licencia que se renueva cada año y, sin ella, muestra un aviso en pantalla. Con la 21 no hay clave ni aviso. Paquetes de temas `@primeuix/*` 2.x, también MIT. Angular 21 recibe parches de seguridad (LTS) hasta mayo de 2027; antes de esa fecha se decide cómo seguir (ver consecuencias). | P-25 | 2026-12-19 |
| D-41 | Las 8 decisiones de F3 (búsqueda sin tildes, desactivar cliente solo ADM, cierre de sesión al desactivar usuario, contraseña temporal sugerida, siempre un ADM activo, columnas de boletas en F5, datos sintéticos por script, cambio de contraseña exigido también por el backend). | 01_DECISIONES «Decisiones de F3» | 2026-12-19 |
| D-42 | **Reglas de seguridad pedidas por el usuario:** rol validado siempre en el servidor; sesión en cookie `HttpOnly` que expira y se borra al cerrar sesión (nunca en `localStorage`); contraseña temporal que vence a los 30 minutos y sirve para un solo ingreso; límite de intentos por cuenta (5) y por IP (20 en 15 min); contraseñas de mínimo 8 caracteres, sin contraseñas comunes o filtradas, guardadas solo como hash BCrypt. En la interfaz: avisos (toast), diálogos, badges y esqueletos de carga. | Pedido del usuario | 2026-12-19 |
| D-43 | Las 8 decisiones de F4 (premios retirados en lugar de borrados, rifa activa o cerrada siempre con premios, «sorteada» solo al registrar ganadores, autorización fija con boletas, sorteadas y canceladas no editables, motivo al cancelar con boletas, rifa de trabajo recordada en el equipo, imagen y orden de premios para después). | 01_DECISIONES «Decisiones de F4» | 2026-12-19 |
| D-44 | Las 8 decisiones de F5 (tope técnico de 1 000 boletas por entrega, clave de firma creada sola, nombre del QR en mayúsculas y sin tildes, últimas entregas del día, último premio recordado por equipo, autorización sin marcar por defecto, fecha del sorteo en el selector, reimpresión y «¿Salieron bien?» en F6). | 01_DECISIONES «Decisiones de F5» | 2026-12-20 |
| D-45 | **La impresión (F1 y F6) se deja para el final**, antes del instalador y el piloto (F13), porque todavía no hay impresora disponible. Modifica el orden de D-38. | Pedido del usuario | 2026-12-22 |
| D-46 | Las 8 decisiones de F7 (Historial filtrado por la rifa de trabajo, búsqueda por número o cédula exactos, motivo escrito al anular, la anulada deja de contar, el operador solo ve lo que entregó, Ctrl+K sin endpoint propio, auditoría sin datos técnicos y de solo lectura, pendientes para F6, F8 y F10). | 01_DECISIONES «Decisiones de F7» | 2026-12-22 |
| D-47 | Las 8 decisiones de F8 (ganador definitivo, sin reabrir la rifa con ganadores, premio sin boletas no bloquea el sorteo, aviso si la fecha es distinta, acta al terminar con cédula completa, verificar solo con QR, escanear no confirma, OpenPDF y jsQR). | 01_DECISIONES «Decisiones de F8» | 2026-12-22 |
| D-48 | **Decisiones de F9 aprobadas:** las 9 de «Decisiones de F9» (columnas separadas, títulos en las primeras 10 filas, duplicadas, inválidas, comparación exacta, autorización solo se agrega, cambios durante la revisión, 30 minutos por usuario, fórmulas sin ejecutar). | 01_DECISIONES | 2026-12-22 |
| D-49 | Las 6 decisiones de F10 (entregadas incluye anuladas, filtros comunes, alcance del operador, topes de 5 000 filas en PDF y 200 000 en Excel, cédula completa, gráfico por meses en periodos largos). | 01_DECISIONES «Decisiones de F10» | 2026-12-22 |
| D-50 | Las 10 decisiones de F11 (restauración en una sola transacción sin base temporal ni reinicio, que reemplaza ese punto de D-33; cierre de sesiones; respaldo previo; retención por días y semanas con respaldo; 08:00 y reintento a la hora; carpeta y hora por equipo; respaldos sin cifrar; solo USB extraíbles; logo de 576 × 200 en blanco y negro; umbral de confirmación configurable). | 01_DECISIONES «Decisiones de F11» | 2026-12-22 |
| D-51 | Las 9 decisiones de F12 (nombre del equipo en Windows en lugar de `tiqueo.local`, que reemplaza ese punto de D-37; certificado descargado por la misma dirección segura; autoridad limitada a redes privadas, con su clave fuera de los respaldos; interruptor propio de cada equipo; renovación al cambiar la IP; confirmación al encender; firewall con un comando que ejecuta el administrador; fichas en tablet y botones de 44 px). | Decisiones de F12 | 2026-12-22 |
| D-52 | Las 10 decisiones de F6 (boleta interrumpida no se repite sola; "Sí salió"; estado Cancelada; restaurar cancela la cola; vaciar la cola; límites de la reimpresión; una boleta por vez y latido de 5 s, que reemplaza ese punto de D-33; Alt+R; clave del agente renovable; página de códigos 850, por confirmar en F1). | Decisiones de F6 | 2026-12-22 |
| D-53 | Java se incluye en el programa con **`jlink`** (un Java reducido) en lugar de `jpackage`, que reemplaza ese punto de D-33: WinSW enciende y apaga `java.exe` directamente, sin un lanzador intermedio. | F13 | 2026-12-22 |
| D-54 | Las 6 decisiones del instalador (la impresora se elige en Tiqueo, que reemplaza ese punto de D-33; puerto siguiente si está ocupado; servicios con pocos permisos; respaldo obligatorio antes de actualizar; desinstalar conserva los datos; sin firma digital por ahora). | Decisiones de F13 | 2026-12-22 |
| D-55 | Importar el Excel del negocio (Nombre, Cédula, Cel) con el nombre completo en una columna: Tiqueo propone la separación, conserva la que ya exista y marca como incompleto un nombre de una sola palabra. Reemplaza el punto 1 de D-48. | «Importar el nombre en una sola columna» | 2026-12-22 |
| D-56 | Se aprueban las 7 decisiones de la revisión de faltantes: resumen de la rifa para el operador, participantes con boleta vigente, imagen y orden de los premios, primer arranque en Configuración, colores con más contraste y registros técnicos sin detalle. | Revisión de faltantes | 2026-12-23 |
| D-57 | Boleta de unos 62 mm con los datos a la izquierda y el QR a la derecha; QR `TQ2` que empieza por el nombre y la cédula y conserva la firma; la boleta se envía a la impresora como imagen; logo de 12 mm como máximo. Reemplaza el formato `TQ1` (D-33) y el punto 10 de «Decisiones de F6» (D-52). | Pedido del negocio | 2026-12-23 |

---

## Consecuencias en el diseño

El 2026-12-19 aprobaste todas las propuestas de esta sección. Quedaron registradas como D-12 a D-18.

### De D-01 (gratis)

- Se eliminan **precio por boleta, pagos, caja y cierre con valores**.
- La **emisión** queda como "entrega": cliente, operador, rifa, cantidad y fecha.
- La función F-09 (cierre del día) se reduce al conteo de boletas entregadas y anuladas.

### De D-02 y D-04 (urna, una copia)

- **El papel es lo que se sortea.** La boleta debe poder leerse a simple vista al sacarla de la urna: número grande, cédula y nombre.
- El cliente **no se lleva comprobante**. Puede consultar sus números por cédula en la aplicación.
- **[APROBADA 2026-12-19]** Crear el módulo "**Registrar ganador**": se escanea o digita el número sacado de la urna, Tiqueo **verifica la firma del QR** y muestra el cliente, y queda un registro del ganador (con opción de acta en PDF, F-01).
- Se refuerza el riesgo de que el papel térmico se borre (1.10) **si las boletas pasan mucho tiempo en la urna**.

### De D-03 (consecutiva, sin máximo)

Cambia la sección 7 del análisis:

- **Se descarta el modelo de números pre-creados (7.2).** Ya no hace falta.
- **[APROBADA 2026-12-19]** Cada rifa tiene un contador `ultimo_numero`. En una transacción se bloquea la fila de la rifa (`SELECT … FOR UPDATE`), se suman N y se crean las N boletas. La regla `UNIQUE (rifa_id, numero)` queda como última barrera.
- **Se retiran del alcance** las modalidades aleatoria, manual y por rangos, y la cuadrícula de números (F-08).
- **Se retiran de la rifa** los campos "cantidad total", "número inicial", "número final" y "configuración de numeración". También el reporte "números disponibles".
- **[APROBADA 2026-12-19]** Los números empiezan en **1** en cada rifa y se muestran con **6 cifras** (`000001`). Si alguna vez se supera el 999 999, el número se muestra con más cifras sin romper nada.
- **Anulación:** el número anulado **no se reutiliza**, porque la numeración solo avanza. Así se responde P-05.

### De D-05 (QR con datos y firma)

- **[APROBADA 2026-12-19]** Contenido del QR: identificador de la rifa, número, cédula, nombre y **firma HMAC-SHA256** (truncada) calculada con una **clave secreta** que solo conoce Tiqueo.
  - Al escanearlo, Tiqueo recalcula la firma. Si alguien inventa una boleta o cambia el número o la cédula, **la firma no coincide** y se marca como falsa.
  - **Lo que NO detecta:** una fotocopia exacta de una boleta legítima. Ese caso se controla con el registro de emisiones (cada número tiene un solo dueño) y con la marca de reimpresión.
- **[RIESGO] Privacidad:** cualquier celular puede leer la cédula y el nombre del QR. Lo aceptaste. Esos datos ya van impresos en la boleta.
- **[RIESGO] La clave secreta** se genera en la instalación, se guarda fuera del repositorio y **debe incluirse en las copias de seguridad**. Si se pierde, las boletas ya impresas no podrán verificarse.

### De D-06 (reimpresión con marca)

- La reimpresión es un trabajo nuevo, con `tipo = REIMPRESION`, motivo y usuario.
- **[APROBADA 2026-12-19]** La marca dice "**REIMPRESIÓN n.º 1**" (o el número que corresponda), y ese número de copia **va dentro de la firma del QR**. Si salen de la urna dos papeles con el mismo número, Tiqueo indica cuál es la copia válida (la más reciente).
- **[APROBADA 2026-12-19]** Antes de reimprimir, el operador confirma que la boleta dañada se retiró o se destruyó.

### De D-07 (administrador y operadores)

- **[APROBADA 2026-12-19]** Reparto de permisos:

| Acción | Operador | Administrador |
|---|---|---|
| Generar boletas, buscar y registrar clientes | ✔ | ✔ |
| Reintentar trabajos fallidos | ✔ | ✔ |
| Reimprimir una boleta (D-06) | ✔ con motivo | ✔ |
| Anular boletas | ✗ | ✔ |
| Crear y editar rifas y premios | ✗ | ✔ |
| Importar Excel y editar clientes existentes | ✗ | ✔ |
| Registrar ganador | ✗ | ✔ |
| Reportes | Solo los suyos | ✔ |
| Usuarios y configuración | ✗ | ✔ |

### De D-08 (USB)

- Se imprime a través de la **cola de Windows en modo RAW**.
- **Limitación aceptada:** no hay confirmación física de que el papel salió. El agente informa lo que reporta la cola de Windows (por ejemplo, impresora sin conexión o trabajo con error).
- **[APROBADA 2026-12-19]** Después de cada lote, la pantalla Generar muestra "**¿Salieron bien las N boletas?** [Sí] [Reimprimir alguna]". Con Enter se acepta "Sí", así que no frena la atención.

### De D-10 (solo cédula)

- **[APROBADA 2026-12-19]** Validación: solo dígitos, **entre 4 y 10 cifras**, sin puntos (se quitan automáticamente si se pegan). Sin campo `tipo_documento`.

---

### De D-30 (instalación nativa en el negocio)

- **En producción no se usa Nginx.** Spring Boot sirve los archivos compilados de Angular y la API `/api` desde el mismo origen (`http://localhost`), así que **sigue sin hacer falta CORS**.
- ~~Tiqueo escucha solo en `127.0.0.1`.~~ **Modificado por D-36:** Tiqueo acepta conexiones de la red local. PostgreSQL y el agente siguen siendo solo locales.
- Se empaqueta con su propio JRE (`jpackage`/`jlink`), así que el equipo del negocio **no necesita tener Java instalado**.
- Copias de seguridad (D-27): una tarea programada de Windows ejecuta `pg_dump`.
- **En desarrollo:** `docker compose` levanta PostgreSQL y opcionalmente Nginx. Así el `compose` queda listo para un futuro servidor.
- **[RIESGO]** Hay que probar el instalador en un Windows limpio y documentar el procedimiento de actualización (detener el servicio, migrar con Flyway y arrancar).

### De D-36 (responsiva y acceso desde tablet o celular)

- **Lo que no cambia:** PostgreSQL y el agente siguen siendo solo locales. La impresora sigue en el PC: un celular puede generar boletas y **se imprimen en la Xprinter del PC**, porque la cola está en la base de datos (modelo "pull").
- **[APROBADA D-37] Solo se expone el puerto de Tiqueo**, con una regla del Firewall de Windows limitada al **perfil de red privada**. En redes públicas, como un Wi-Fi de un centro comercial, queda bloqueado.
- **[APROBADA D-37] HTTPS en la red local.** Sin HTTPS, las contraseñas viajarían sin cifrar por el Wi-Fi, y el navegador del celular **no permite usar la cámara** para escanear el QR. El instalador crea una **autoridad de certificación propia de Tiqueo**. Cada celular o tablet la instala una vez escaneando un QR que aparece en Configuración. El PC sigue entrando por `http://localhost:8080`.
- **[APROBADA D-37] Interruptor "Permitir acceso desde otros dispositivos"** en Configuración, **apagado por defecto**. Muestra la dirección para entrar (por ejemplo, `https://tiqueo.local:8443` o la IP del PC) y un QR para abrirla desde el celular.
- **[APROBADA D-37] IP fija o reservada** para el PC en el router, o un nombre `tiqueo.local` (mDNS). Si la IP cambia, los celulares dejan de encontrarlo.
- **[APROBADA D-37] La cámara del celular escanea el QR** en Sorteo y en Verificar boleta, además del lector USB.
- **Diseño responsivo:** en el PC, la barra superior actual; en tablet, la misma barra compacta; en celular, una **barra de navegación inferior** con 5 destinos. Así se mantiene la regla de **no usar menú lateral**. En celular, las tablas pasan a tarjetas o se desplazan horizontalmente.
- **[RIESGO]** Cualquiera en la misma red puede ver la pantalla de login. Lo mitigan el bloqueo tras 5 intentos fallidos, HTTPS y el interruptor apagado por defecto.

### Consecuencias de D-40 (Angular 21 + PrimeNG 21)

- El frontend queda en **Angular 21.2** con **TypeScript 5.9** y **Vitest 4**. El código no cambió: solo las versiones.
- **Soporte:** Angular 21 tiene parches de seguridad hasta **mayo de 2027**. Tiqueo funciona en red local y sin internet, así que el riesgo después de esa fecha es bajo, pero antes hay que elegir: seguir en la 21, pedir entonces la clave gratuita de PrimeNG y subir de versión, o cambiar de biblioteca visual.
- **npm:** la npm 11.3.0 instalada en el equipo de desarrollo falla al instalar Angular 21 (error `edgesOut` de npm). El proyecto fija `npm@11.21.3` en `packageManager`; se instala con `npx npm@11.21.3 install` o actualizando npm.
- Los botones de enviar ya no se deshabilitan mientras el formulario es inválido: así un Enter rápido nunca se pierde. Si falta un dato, se marcan los campos.

## Decisiones de F3 (aprobadas el 2026-12-19, D-41)

Detalles que no estaban en los documentos y que se resolvieron al construir Clientes y Usuarios:

1. **Búsqueda sin tildes ni mayúsculas.** "perez" encuentra "Pérez". Cada palabra escrita debe aparecer en la cédula, los nombres o los apellidos.
2. **Desactivar un cliente es solo del ADM**, igual que editar. El OPE puede activar y registrar la autorización, como dice la API aprobada.
3. **Desactivar un usuario cierra su sesión** en su siguiente acción, y un cambio de rol se aplica de inmediato, sin esperar a que vuelva a entrar.
4. **Contraseña temporal sugerida** al crear un usuario o restablecer su contraseña, del tipo `abcd-2345` (sin letras que se confundan). El ADM puede cambiarla; el usuario debe reemplazarla al entrar.
5. **Siempre queda al menos un ADM activo**, y nadie puede quitarse a sí mismo el rol ni desactivarse.
6. **La lista de clientes no muestra todavía las columnas de boletas** del mockup: llegan en F5, cuando existan las boletas.
7. **Datos sintéticos de desarrollo** como un script SQL (`deploy-dev/datos/clientes-sinteticos.sql`, 50 000 clientes ficticios) en lugar de un generador dentro de la aplicación: no queda código de pruebas en el programa que se instala.
8. **El backend también exige cambiar la contraseña temporal:** mientras no la cambie, el usuario solo puede consultar su sesión, cambiar la contraseña o salir.

## Decisiones de F4 (aprobadas el 2026-12-19, D-43)

Detalles que no estaban en los documentos y que se resolvieron al construir Rifas y premios:

1. **Un premio no se borra: se retira.** Deja de ofrecerse al entregar boletas y queda en el historial (nada de negocio se borra, RNF-15). Desde F5, un premio con boletas tampoco se podrá retirar.
2. **Una rifa activa o cerrada no puede quedarse sin premios.** En borrador sí se pueden retirar todos.
3. **"Sorteada" no se elige a mano:** la rifa queda sorteada al registrar el ganador de todos sus premios (F7).
4. **Con boletas entregadas, la autorización ya no se cambia**, porque está impresa en las boletas. El nombre, la fecha, la descripción y los premios sí (D-24), y quedan auditados con el valor anterior y el nuevo.
5. **Las rifas sorteadas o canceladas ya no se editan** ni se les agregan premios.
6. **Cancelar pide confirmación siempre y un motivo solo si ya hay boletas.** La cancelación no se puede deshacer.
7. **Rifa de trabajo:** si hay una sola rifa activa se elige sola y queda recordada en ese equipo; si hay varias, el usuario la elige en la barra superior. Se guarda solo el número de la rifa (localStorage), nunca datos de la sesión.
8. **Quedan para después:** la imagen del premio (opcional en RF-RIF-02) y cambiar el orden de los premios (hoy es el orden en que se agregan). Los indicadores de boletas por rifa (RF-RIF-06) llegan en F5.

## Decisiones de F5 (aprobadas el 2026-12-20, D-44)

Detalles que no estaban en los documentos y que se resolvieron al construir Generar:

1. **Tope técnico de 1 000 boletas por entrega.** No es un límite de negocio (D-22 sigue sin límite por cliente): evita que un error de digitación como 50000 imprima rollos enteros. Para más, se hacen varias entregas. La confirmación sigue desde 21 boletas.
2. **La clave de firma se crea sola** al entregar la primera boleta (32 bytes aleatorios, guardada en la base de datos para que entre en el respaldo).
3. **El nombre en el QR** va en mayúsculas, sin tildes y con máximo 40 caracteres, para que el QR siga siendo pequeño. La boleta impresa muestra el nombre completo.
4. **"Últimas entregas" muestra las de hoy** (hora de Colombia) en la rifa de trabajo: el operador ve las suyas y el administrador las de todos.
5. **El último premio usado se recuerda en ese equipo**, por rifa (RF-GEN-05).
6. **La casilla de autorización de datos empieza sin marcar** al registrar desde Generar: el operador debe marcarla al preguntarle al cliente.
7. **El selector de rifa de trabajo muestra la fecha del sorteo** junto al nombre, para distinguir rifas con el mismo nombre.
8. **Quedan para F6:** reimprimir (Alt+R) y la pregunta "¿Salieron bien?", que aparece cuando el agente informe que todas salieron. Mientras no haya agente, las boletas quedan "En cola". La búsqueda Ctrl+K llega con el historial (F7).

## Decisiones de F7 (aprobadas el 2026-12-22, D-46)

Detalles que no estaban en los documentos y que se resolvieron al construir Historial:

1. **Historial empieza filtrado por la rifa de trabajo.** Al quitar ese filtro se ven todas las rifas, con una columna más.
2. **Se busca por número o cédula exactos.** Para buscar por nombre se usa Ctrl+K o Clientes.
3. **La anulación pide un motivo escrito** (máximo 300 caracteres), sin lista de motivos predefinidos. Se anula de a una boleta.
4. **Una boleta anulada deja de contar** en las boletas que tiene el cliente. Su trabajo de impresión se conserva, pero el agente no debe imprimirla (se aplica en F6).
5. **En la ficha del cliente, el operador solo ve las boletas que él entregó**, igual que en Historial. El administrador las ve todas.
6. **Ctrl+K usa las búsquedas de clientes y boletas que ya existen**, sin el endpoint `/buscar` previsto. Al elegir un participante se abre Generar con sus datos; si no hay rifa de trabajo, se abre su ficha.
7. **La auditoría no muestra datos técnicos** (identificadores internos) y es de solo lectura también para el administrador.
8. **Quedan para otras fases:** la pestaña "Cola de impresión", el filtro "Reimpresas" y reimprimir (F6); impedir que se anule una boleta ganadora (F8, cuando existan los ganadores); exportar (F10); "Verificar boleta" en Ctrl+K (F8).

## Decisiones de F8 (aprobadas el 2026-12-22, D-47)

Detalles que no estaban en los documentos y que se resolvieron al construir el sorteo:

1. **Un ganador registrado no se puede cambiar ni borrar.** Antes de registrarlo, Tiqueo muestra los datos y pide confirmar.
2. **Con un ganador registrado, la rifa ya no se puede reabrir** para entregar más boletas. Sí se puede cancelar, con motivo.
3. **Un premio sin boletas vigentes no impide terminar el sorteo.** La rifa queda "Sorteada" cuando todos los premios que tienen boletas tienen ganador, y el acta indica que ese premio quedó sin ganador.
4. **Se puede sortear un día distinto al programado**, con un aviso en la pantalla. El acta lleva la fecha programada y la hora real.
5. **El acta solo se descarga cuando el sorteo terminó.** Incluye la cédula completa de los ganadores y espacio para la firma del responsable y de un testigo.
6. **"Verificar boleta" solo acepta el QR, no el número digitado.** Con el número no se comprueba nada, y permitiría a un operador consultar datos de cualquier participante.
7. **Escanear nunca confirma al ganador:** hay que pulsar "Confirmar ganador". Así, un segundo escaneo accidental no registra a nadie.
8. **Los PDF se hacen con OpenPDF** (licencia libre LGPL/MPL) en la versión 3.0.x, porque la 4 exige Java 25. También se usará en los reportes de F10. El QR se lee con `jsQR` (Apache 2.0), sin internet.

## Decisiones de F9 (aprobadas el 2026-12-22, D-48)

Detalles que no estaban en los documentos y que se resolvieron al construir la importación de Excel:

1. *(Cambió el 2026-12-22: ver «Importar el nombre en una sola columna».)* **Los datos personales deben venir en columnas separadas:** cédula, nombres, apellidos y teléfono. Un archivo con el nombre completo en una sola columna no se puede importar sin separarlo antes en Excel, porque adivinar dónde termina el nombre produciría errores.
2. **Los títulos se buscan en las primeras 10 filas con datos,** así que el archivo puede tener un encabezado decorativo encima. Las filas vacías se ignoran.
3. **Cédula repetida dentro del archivo:** cuenta la primera fila con datos completos y válidos; las demás quedan como duplicadas y no se importan.
4. **"Inválida" incluye también** un teléfono que no tenga de 7 a 10 dígitos (por ejemplo, con +57) y nombres o apellidos de más de 80 caracteres.
5. **Los nombres se comparan exactamente:** "PÉREZ" frente a "Pérez" aparece como cambio y espera su decisión.
6. **La autorización de datos solo se puede agregar desde el Excel, nunca quitar.** Si no hay columna, se pide la primera vez que el cliente reciba boletas (D-31).
7. **Si alguien registra o edita un cliente mientras se revisa el archivo, esa fila se omite** y el resultado lo indica. Mientras se guarda, registrar o editar clientes espera unos segundos; las entregas de boletas continúan.
8. **La revisión dura 30 minutos y hay una por usuario.** Vive en memoria: si vence o se reinicia Tiqueo, se vuelve a elegir el archivo y nada queda a medias.
9. **Las fórmulas no se ejecutan:** se usa el último resultado guardado en el archivo. Los archivos con contraseña se rechazan.

## Decisiones de F10 (aprobadas el 2026-12-22, D-49)

Detalles que no estaban en los documentos y que se resolvieron al construir los reportes:

1. **"Boletas entregadas" incluye las anuladas;** participantes, promedio y máximo por persona cuentan solo las vigentes, como en la ficha del cliente (D-46).
2. **Los filtros de la pantalla valen para todo:** indicadores, gráfico y descargas. La fecha es la del hecho de cada reporte: entrega, anulación, solicitud de impresión, registro del ganador o importación. El de importaciones solo usa las fechas.
3. **El operador ve lo relacionado con las boletas que él entregó,** también en anuladas, impresión y ganadores. El reporte de importaciones es solo para el administrador, igual que importar.
4. **Topes por archivo:** 5 000 filas en PDF y 200 000 en Excel. Si se pasa, Tiqueo avisa y no entrega un archivo cortado.
5. **Los reportes llevan la cédula completa,** porque sirven para identificar a las personas. Quien descarga un archivo responde por cuidarlo.
6. **El gráfico pasa de días a meses** cuando hay más de dos meses entre la primera y la última entrega.

## Decisiones de F11 (aprobadas el 2026-12-22, D-50)

Detalles que no estaban en los documentos, o que cambian lo aprobado, y que se resolvieron al construir la fase:

1. **Restaurar en una sola transacción de PostgreSQL.** Cambia el procedimiento aprobado (base temporal, cambio de base y reinicio del servicio, D-33). Si algo falla antes de terminar, los datos actuales quedan intactos, y no hace falta dar al usuario de la base permiso para crear bases ni reiniciar el servicio.
2. **Al restaurar se cierran todas las sesiones,** porque los usuarios y contraseñas pasan a ser los del respaldo.
3. **Los datos reemplazados se guardan siempre** en un respaldo marcado "Antes de restaurar". Sigue la misma retención, pero no cuenta como el respaldo diario.
4. **La retención cuenta días y semanas que tienen respaldo:** todos los archivos de los 7 días más recientes y el último de cada una de las 4 semanas más recientes. Tras unas vacaciones no se borra todo lo anterior.
5. **Hora inicial 08:00.** Si a esa hora el equipo está apagado, el respaldo se hace al encenderlo (antes: si habían pasado más de 24 horas). Si falla, avisa al administrador y reintenta a la hora.
6. **La carpeta y la hora son de cada equipo:** no cambian al restaurar un respaldo.
7. **Los respaldos no van cifrados.** Contienen los datos de los clientes y la clave que firma los QR, así que la memoria USB debe guardarse en un lugar seguro.
8. **Solo se ofrecen memorias USB extraíbles.** Los discos duros externos suelen presentarse como fijos y no aparecen; para usarlos se elige una carpeta de ese disco.
9. **El logo se convierte a blanco y negro puro,** de 576 × 200 puntos como máximo. Se aceptan PNG y JPG de hasta 2 MB.
10. **La cantidad que pide confirmación al generar** (20 por defecto) se cambia en Configuración → General, entre 1 y 1 000.

## Decisiones de F12 (aprobadas el 2026-12-22, D-51)

Detalles que no estaban en los documentos, o que cambian lo aprobado, y que se resolvieron al construir la fase:

1. **El nombre es el del equipo en Windows** (por ejemplo `https://caja.local:8443`), no `tiqueo.local`. Windows ya responde por su propio nombre; usar otro exigiría un programa más. La dirección principal es la IP.
2. **El certificado se descarga por la misma dirección segura.** La primera vez el celular muestra una advertencia, porque todavía no conoce a Tiqueo. La alternativa era abrir otro puerto sin cifrar. Configuración → Acceso muestra la huella para comprobarlo.
3. **La autoridad de Tiqueo solo sirve para redes privadas y nombres `.local`.** Aunque alguien robara su clave, no podría suplantar otras páginas ante los celulares. Dura 10 años; el certificado del servidor, 13 meses, y se renueva solo.
4. **La clave de la autoridad se queda en este equipo** y no entra en los respaldos. Si Tiqueo pasa a otro equipo, hay que instalar el certificado nuevo en cada celular.
5. **El interruptor es de cada equipo:** no cambia al restaurar un respaldo, y se conserva al reiniciar.
6. **Si cambia la IP, Tiqueo renueva el certificado en un minuto** y no hay que reinstalar nada en los celulares, solo volver a escanear la dirección.
7. **Encender pide confirmación.** Apagar desde un celular también, porque lo deja sin conexión.
8. **Tiqueo no cambia el firewall:** muestra el estado y el comando, que un administrador de Windows ejecuta una vez. Solo admite equipos de la misma red. En F13 lo hará el instalador.
9. **En tablet vertical, Historial y Usuarios se ven como fichas,** no como tablas. En pantallas táctiles, los botones miden al menos 44 px.

## Decisiones de F6 (aprobadas el 2026-12-22, D-52)

Detalles que no estaban en los documentos, o que cambian lo aprobado, y que se resolvieron al construir la fase:

1. **Una boleta que quedó a medias no se repite sola.** Si el agente se detuvo justo mientras la enviaba, no se sabe si el papel salió. Tiqueo la marca como fallida y pide revisar el papel, para no poner dos iguales en la urna.
2. **Botón "Sí salió"** junto a Reintentar: marca como impresa una boleta que figura como fallida pero cuyo papel sí salió. Queda en la auditoría.
3. **Estado nuevo "Cancelada"** en la cola: la boleta conserva su número y se puede reintentar. Se usa al anular una boleta que aún no se imprimía, al vaciar la cola y al restaurar un respaldo.
4. **Restaurar un respaldo cancela lo que estuviera en cola**, porque esas boletas pudieron imprimirse después de hacer el respaldo.
5. **El administrador puede vaciar la cola** desde Historial → Cola de impresión. Sirve para no imprimir de golpe las boletas viejas al conectar la impresora.
6. **No se puede reimprimir** una boleta que todavía está en cola, ni de una rifa sorteada o cancelada.
7. **El agente toma las boletas de una en una** (antes, lotes de 10) y ninguna si la impresora no está lista. Informa su estado cada 5 s (antes, 15 s); tras 15 s sin noticias, la barra muestra "Sin conexión".
8. **Alt+R** reintenta las boletas fallidas; si todas salieron, abre Reimprimir.
9. **La clave del agente** está en un archivo que solo puede leer la cuenta de Tiqueo, y el administrador puede renovarla.
10. **Tildes con la página de códigos 850** y QR dibujado por la impresora, con la opción de enviarlo como imagen. Se confirma o se cambia en F1.

## Decisiones de F13 (aprobadas el 2026-12-22, D-54)

Detalles del instalador que no estaban en los documentos, o que cambian lo aprobado:

1. **La impresora se elige en Tiqueo** (Configuración → Impresora), no durante la instalación: así se puede instalar antes de tenerla y cambiarla después.
2. **Si el puerto 8080 o el 5433 está ocupado, el instalador usa el siguiente libre** y el acceso directo ya apunta al correcto.
3. **Los servicios usan cuentas de Windows con pocos permisos**, no la del administrador.
4. **Al actualizar, primero se detiene Tiqueo y se hace el respaldo.** Si el respaldo falla, no se cambia nada y vuelve a encenderse la versión anterior.
5. **Desinstalar no borra los datos ni los respaldos** (`C:\ProgramData\Tiqueo`). Si se vuelve a instalar, Tiqueo los usa. Para borrarlos hay que eliminar esa carpeta a mano.
6. **El instalador no lleva firma digital**, así que Windows puede mostrar «Editor desconocido». Un certificado de firma se paga cada año; se puede agregar después.

## Importar el nombre en una sola columna (aprobado el 2026-12-22, D-55)

El Excel del negocio tiene tres columnas: Nombre, Cédula y Cel, con el nombre completo en una (responde P-16). Reemplaza el punto 1 de «Decisiones de F9»; las dos columnas separadas siguen funcionando.

1. **Tiqueo propone la separación** y se ve en la vista previa: dos palabras son nombre y apellido; con cuatro o más, las dos últimas son los apellidos; «de la», «del» y similares van con la palabra siguiente.
2. **Con tres palabras** son un nombre y dos apellidos, salvo que la segunda sea un nombre frecuente («Ana María Gómez»). Puede equivocarse en algunos casos: el nombre completo no cambia, y la división se corrige en la ficha del cliente.
3. **Si el cliente ya existe con el mismo nombre completo, se conserva su división** en Tiqueo: volver a importar no deshace una corrección.
4. **Con una sola palabra** la fila queda incompleta, porque faltan los apellidos.
5. **El nombre debe empezar por los nombres.** Un archivo que empiece por los apellidos quedaría mal separado.

## Decisiones de la revisión de faltantes (aprobadas el 2026-12-23, D-56)

1. **El operador ve el resumen de la rifa** (entregadas, anuladas, participantes y boletas por premio): son solo cantidades de toda la rifa, sin datos de clientes. En la ficha del cliente sigue contando únicamente las boletas que él entregó.
2. **Participantes** son los clientes con al menos una boleta vigente; una boleta anulada no cuenta.
3. **La imagen del premio** es opcional, solo la cambia el administrador y solo se ve en pantalla. Se reduce a 800 px y se guarda como JPG en la base de datos, así que entra en los respaldos. Se eliminan los datos ocultos de la foto, como la ubicación.
4. **El orden de los premios** lo cambia el administrador mientras la rifa se pueda editar. También cambia las teclas 1 a 9 de Generar y el orden del sorteo y del acta. No altera las boletas entregadas.
5. **El primer arranque abre Configuración → Boleta**, con un aviso para seguir con la primera rifa.
6. **Colores un poco más oscuros** en textos grises, azules, verdes y rojos, para cumplir el contraste aprobado (RNF-05).
7. **Los registros técnicos no guardan el detalle de los errores de la base de datos**, porque podía incluir una cédula. A cambio, diagnosticar un fallo puede exigir reproducirlo.

## Boleta más corta (aprobada el 2026-12-23, D-57)

Pedido del negocio: gastar menos papel, que el QR se pueda leer y muestre el nombre y la cédula, y quitar «Código verificable · copia 1» (ya aplicado).

1. **Datos a la izquierda y QR a la derecha.** Con el mismo contenido, la boleta pasa de unos 155 mm a unos 62 mm, incluidos los 12 mm en blanco que hay entre el cabezal y la cuchilla.
2. **El QR empieza por el nombre y la cédula**, y termina con un código que Tiqueo necesita para el sorteo y para detectar boletas falsas (D-13). Quitar ese código dejaría el QR sin protección.
3. **El número de copia ya no se imprime en las boletas originales.** Las reimpresiones conservan su franja «REIMPRESIÓN n.º X», y el QR sigue llevando la copia.
4. **La boleta se envía a la impresora como imagen**, no como texto. Las tildes y el QR dejan de depender del modelo de impresora; reemplaza la página de códigos, el QR nativo y el ajuste `qr=imagen`.
5. **El logo mide 12 mm de alto como máximo** (antes 25) y va al lado del nombre, o encima si es muy ancho.
6. **El formato anterior del QR (`TQ1`) deja de aceptarse.** Todavía no se ha impreso ninguna boleta real.

## Preguntas que siguen abiertas

| ID | Pregunta | Impacto |
|---|---|---|
| P-21 | Nombre visible: "Tiqueo", "Tiqueo · Rifas y sorteos" o el nombre del negocio. **Se decide más adelante.** Mientras tanto se diseña como texto configurable. | Bajo |

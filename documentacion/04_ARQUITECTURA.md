# Tiqueo · Arquitectura técnica

| Campo | Valor |
|---|---|
| Documento | 04 · Arquitectura técnica y diagrama de componentes |
| Fecha | 2026-12-19 |
| Estado | **Aprobado el 2026-12-19** (D-33). Actualizado por D-36 y D-37 (acceso desde la red local, aprobado). |
| Base | [Decisiones](01_DECISIONES.md) D-01 a D-32 · [Requisitos](02_REQUISITOS.md) · [Modelo de datos](03_MODELO_DATOS.md) |

---

## 1. Vista general

### 1.1 Producción: equipo del negocio (instalación nativa, D-30)

```mermaid
flowchart LR
  subgraph PC["Equipo del negocio · Windows 10/11 · 8 GB"]
    NAV["Chrome / Edge<br/>http://localhost:8080"]
    subgraph SVC["Servicios de Windows (arrancan con el equipo)"]
      APP["<b>Tiqueo</b><br/>Spring Boot 4.2 · Java 21<br/>API REST + archivos Angular<br/>127.0.0.1:8080"]
      PG[("<b>PostgreSQL 17</b><br/>127.0.0.1:5433")]
      AG["<b>Tiqueo Agente</b><br/>Java 21<br/>sin puertos abiertos"]
    end
    SPOOL["Cola de Windows<br/>(modo RAW)"]
    PRN["Xprinter XP-N160II<br/>USB"]
    DISK[["C:\ProgramData\Tiqueo<br/>datos · respaldos · logs"]]
    USB[["Memoria USB"]]
  end
  NAV -- "HTTP mismo origen<br/>cookie de sesión + CSRF" --> APP
  APP -- "JDBC (tiqueo_app)" --> PG
  AG -- "HTTP · token de estación<br/>pide trabajos / informa" --> APP
  AG --> SPOOL --> PRN
  APP -- "pg_dump diario" --> DISK
  APP -. "copiar respaldo" .-> USB
```

### 1.2 Desarrollo: este ThinkPad

| Pieza | Cómo corre |
|---|---|
| JDK | **Temurin 21** por ruta, mediante **Maven Toolchains** (`~/.m2/toolchains.xml` + `maven-toolchains-plugin` en el POM padre). Maven puede ejecutarse con el `JAVA_HOME` del equipo (JDK 17, el que usa MisGastos); la compilación, las pruebas y `spring-boot:run` usan el 21. En STS se registra el JDK 21 en *Installed JREs* y se asigna al proyecto. |
| PostgreSQL 17 | `docker compose -f deploy-dev/compose.yml up -d`, en `127.0.0.1:5433` |
| Backend | `mvnw spring-boot:run` con perfil `dev`, en el puerto **8090** (en este equipo el 8080 lo usa otro proyecto). En el negocio sigue siendo el 8080. |
| Frontend | `ng serve` en el puerto 4200, con `proxy.conf.json` que reenvía `/api` al 8090, así que **tampoco hay CORS en desarrollo** |
| Agente | Se ejecuta desde el IDE. Existe un modo `--simular` que escribe los bytes ESC/POS en un archivo, para trabajar sin impresora. |

### 1.3 Por qué así

- **Un solo origen.** Spring Boot sirve Angular y `/api`, así que no se configura CORS y la cookie de sesión es `SameSite=Strict`.
- **PostgreSQL y el agente solo escuchan en `127.0.0.1`.** Tiqueo también escucha en `127.0.0.1:8080`. Si ADM activa el acceso desde otros dispositivos (D-36), además abre **HTTPS en el puerto 8443** hacia la red local, con un certificado firmado por la autoridad de certificación propia de Tiqueo y una regla de firewall limitada al perfil privado.
- **El agente no abre puertos.** Pide trabajos al backend (modelo "pull", análisis 7.4).
- **El agente nunca conoce la clave de firma.** El backend le entrega el contenido del QR ya firmado.
- **Paso futuro a un servidor:** se usa el `compose` con PostgreSQL y la aplicación, y cada equipo con impresora instala solo el agente, apuntando a la URL del servidor. **El código no cambia.**

---

## 2. Repositorio

```
Tiqueo/
├── pom.xml                 POM padre (versiones de Java y dependencias)
├── backend/                Spring Boot (módulo Maven)
├── agente/                 Agente de impresión (módulo Maven, sin Spring)
├── frontend/               Angular 21 (npm)
├── deploy-dev/             compose.yml de PostgreSQL para desarrollo
├── instalador/             Scripts de Inno Setup, WinSW e instalación de PostgreSQL
└── documentacion/
```

- El **build de producción** (perfil Maven `release`) compila Angular, copia el resultado a `backend/src/main/resources/static` y empaqueta.
- En desarrollo no se compila el frontend dentro de Maven, para que el ciclo sea rápido.

---

## 3. Backend (monolito modular)

### 3.1 Módulos y dependencias

```mermaid
flowchart TB
  subgraph Web["Capa web transversal"]
    SEG[seguridad]
  end
  CLI[clientes]
  IMPX[importacion]
  RIF["rifas<br/>(rifas + premios)"]
  ENT["entregas<br/>(entregas, boletas,<br/>anulaciones)"]
  PRN["impresion<br/>(cola, estaciones,<br/>API del agente)"]
  FIR["firma<br/>(HMAC del QR)"]
  SOR["sorteo<br/>(ganadores)"]
  REP[reportes]
  CFG["configuracion<br/>(ajustes, respaldos)"]
  AUD["compartido<br/>(auditoría, errores, reloj)"]

  IMPX --> CLI
  ENT --> CLI
  ENT --> RIF
  ENT --> PRN
  PRN --> FIR
  SOR --> ENT
  SOR --> FIR
  SOR --> RIF
  REP -. "solo lectura" .-> ENT
  CLI & RIF & ENT & PRN & SOR & IMPX & CFG --> AUD
```

**Reglas:**

1. Un módulo usa a otro **solo a través de su servicio público** (paquete raíz del módulo). Nunca usa sus repositorios ni sus entidades internas.
2. **No hay ciclos.** `impresion` no depende de `entregas`: para armar la boleta lee la vista SQL `vista_boleta_impresion` (se crea en la migración V5).
3. `reportes` hace consultas de solo lectura (proyecciones a DTO) y no modifica nada.
4. Se añade una prueba con **ArchUnit** (o Spring Modulith, que la incluye) que **falla si alguien rompe estas reglas**.

### 3.2 Estructura interna de un módulo

```
com.tiqueo.entregas/
├── EntregaService.java              ← API pública del módulo (transacciones)
├── api/        EntregaController, DTO de entrada y salida (records)
├── dominio/    Entrega, Boleta, Anulacion (entidades JPA) y reglas
└── infra/      EntregaRepository, BoletaRepository y consultas
```

- Se usa Clean Architecture **donde hay reglas reales** (`entregas`, `impresion`, `sorteo`, `firma`). En los CRUD sencillos (`configuracion`) basta con controlador, servicio y repositorio.
- Los DTO son `record` de Java y las validaciones usan Bean Validation (`@NotBlank`, `@Pattern`).
- Las entidades JPA **nunca salen** del módulo ni llegan al JSON.

### 3.3 Transacciones críticas

| Caso de uso | Servicio | Contenido de la transacción |
|---|---|---|
| Entregar N boletas | `EntregaService.entregar` | Contador de la rifa, entrega, N boletas, N trabajos y auditoría ([modelo §4.1](03_MODELO_DATOS.md)) |
| Reimprimir | `EntregaService.reimprimir` | `copia_actual + 1`, trabajo REIMPRESION y auditoría |
| Anular | `EntregaService.anular` | Estado ANULADA, fila en anulaciones y auditoría |
| Tomar trabajos | `ColaImpresionService.tomar` | `FOR UPDATE SKIP LOCKED` ([modelo §4.2](03_MODELO_DATOS.md)) |
| Registrar ganador | `SorteoService.registrarGanador` | Validación, ganador, posible cambio a SORTEADA y auditoría |
| Importar | `ImportacionService.confirmar` | Creaciones y actualizaciones aceptadas, más el registro de la importación |

### 3.4 Errores

- Las respuestas de error usan **RFC 9457 (`ProblemDetail`)** con un campo `codigo` estable, por ejemplo `CLIENTE_INACTIVO`, `RIFA_NO_ACTIVA`, `CEDULA_DUPLICADA` o `BOLETA_DE_OTRO_PREMIO`.
- Los errores de validación incluyen `errores: [{campo, mensaje}]`, y Angular los muestra **junto al campo**.
- Un `@RestControllerAdvice` global traduce las excepciones de dominio. Los errores inesperados se registran en el log con un identificador, y el usuario ve "Error inesperado (ref. X)" sin detalles técnicos.
- Si dos personas editan lo mismo (bloqueo optimista), se responde con un 409 y el mensaje "Otro usuario modificó este registro; recargue".

---

## 4. API REST

Prefijo `/api`. JSON en UTF-8. Paginación `?page=&size=&sort=` en las listas. Las fechas siguen ISO-8601.

| Recurso | Endpoints principales | Rol |
|---|---|---|
| Sesión | `POST /auth/login` · `POST /auth/logout` · `GET /auth/yo` · `POST /auth/cambiar-password` | Todos |
| Usuarios | `GET/POST /usuarios` · `PUT /usuarios/{id}` · `POST /usuarios/{id}/restablecer-password` | ADM |
| Clientes | `GET /clientes?q=&filtro=&orden=&pagina=&tamano=` · `GET /clientes/{id}` · `GET /clientes/cedula/{cedula}` · `POST /clientes` · `PUT /clientes/{id}` · `POST /clientes/{id}/activar` · `POST /clientes/{id}/desactivar` (ADM) · `POST /clientes/{id}/autorizacion-datos` · `GET /clientes/{id}/boletas` (F5) | OPE: buscar, crear, activar y autorizar. ADM: todo |
| Importación | `POST /importaciones/analizar` (multipart) → hojas, columnas y relación propuesta · `POST /importaciones/{token}/columnas` → conteos · `GET /importaciones/{token}/filas` · `POST /importaciones/{token}/confirmar` · `GET /importaciones/{token}/errores.xlsx` · `GET /importaciones` (historial) | ADM |
| Rifas | `GET /rifas[?activas=true]` · `POST /rifas` · `GET/PUT /rifas/{id}` · `POST /rifas/{id}/estado` · `POST /rifas/{id}/premios` · `PUT /rifas/{id}/premios/{pid}` · `POST /rifas/{id}/premios/{pid}/retirar` · `PUT /rifas/{id}/premios/orden` · `GET/PUT/DELETE /rifas/{id}/premios/{pid}/imagen` · `GET /rifas/{id}/resumen` (F5) | Lectura: todos. Escritura: ADM |
| Entregas | `POST /entregas` · `GET /entregas?rifa=&limite=` (las de hoy) · `GET /entregas/historial?rifa=&premio=&cliente=&usuario=&q=&desde=&hasta=&pagina=&tamano=` · `GET /entregas/{id}` (con boletas, QR y estado de impresión) · `GET /entregas/conteo?cliente=&rifa=` | OPE y ADM (el OPE solo ve las suyas) |
| Boletas | `GET /boletas?rifa=&premio=&cliente=&usuario=&q=&desde=&hasta=&estado=&pagina=&tamano=` · `GET /boletas/por-rifa?cliente=` · `GET /boletas/{id}` · `POST /boletas/{id}/reimprimir` · `POST /boletas/{id}/anular` · `POST /boletas/verificar` (contenido del QR) | Reimprimir: OPE y ADM. Anular: ADM |
| Impresión | `GET /impresion/estado` (indicador de la barra) · `GET /impresion/trabajos?…` · `POST /impresion/trabajos/{id}/reintentar` · `POST /impresion/prueba` | Todos · prueba: ADM |
| Sorteo | `GET /rifas/{id}/sorteo` (premios, ganadores y registro) · `POST /rifas/{id}/sorteo/validar` · `POST /rifas/{id}/sorteo/ganadores` · `GET /rifas/{id}/acta.pdf` | ADM |
| Reportes | `GET /reportes/resumen` · `GET /reportes/{tipo}?formato=xlsx\|pdf&…` | ADM (el OPE solo ve los suyos) |
| Búsqueda | Ctrl+K usa `GET /clientes` y `GET /boletas`; no tiene endpoint propio (F7) | Todos |
| Configuración | `GET/PUT /configuracion` · `GET/PUT/DELETE /configuracion/logo` · `GET /configuracion/operacion` (umbral de confirmación) · `GET/POST /respaldos` · `GET /respaldos/aviso` · `PUT /respaldos/programacion` · `GET /respaldos/unidades` · `POST /respaldos/{archivo}/copiar-usb` · `POST /respaldos/{archivo}/restaurar` · `GET /auditoria` | ADM (`operacion`: todos) |
| Acceso desde la red | `GET/PUT /acceso` · `GET /acceso/firewall` · `GET /acceso/tiqueo.crt` (certificado público, sin iniciar sesión) | ADM, salvo el certificado |
| Impresión | `GET /impresion/estado` · `GET /impresion/trabajos` · `GET /impresion/trabajos/{id}` · `POST /impresion/trabajos/{id}/reintentar` · `POST /impresion/trabajos/{id}/confirmar` ("Sí salió") | OPE (solo sus entregas) y ADM |
| Impresión (ajustes) | `GET, PUT /impresion/ajustes` · `POST /impresion/prueba` · `POST /impresion/trabajos/vaciar` · `POST /impresion/token` | ADM |
| **Agente** | `POST /agente/trabajos/tomar` · `POST /agente/trabajos/{id}/resultado` · `GET /agente/logo` · `POST /agente/latido` | Token de estación |

El contrato detallado (OpenAPI) se genera desde el código con springdoc y solo se expone en el perfil `dev`.

---

## 5. Seguridad

| Tema | Diseño |
|---|---|
| Cadenas de filtros | Hay **dos `SecurityFilterChain`**. (1) `/api/agente/**`: sin estado, con `Authorization: Bearer <token>` comparado contra el hash de `estaciones_impresion`, y sin CSRF. (2) El resto: sesión con cookie. |
| Sesión | La cookie `TIQUEO_SESION` es `HttpOnly` y `SameSite=Strict`; el frontend nunca guarda credenciales ni tokens en `localStorage`. La sesión dura como máximo 8 horas (RF-SEG-06) y se guarda en memoria (D-32). Al iniciar sesión se crea una sesión nueva (evita la fijación de sesión); al cerrarla se invalida y se borra la cookie. |
| Bloqueo por inactividad | Lo hace el frontend: a los 15 minutos sin uso muestra una pantalla de bloqueo y pide la contraseña con `POST /auth/desbloquear`. |
| Sesión vigente | `UsuarioVigenteFilter` revisa en cada petición que el usuario siga activo: si un ADM lo desactiva, su sesión se cierra; si le cambia el rol, se aplica de inmediato (F3). Mientras tenga contraseña temporal solo puede usar `/auth/yo`, `/auth/estado`, `/auth/cambiar-password`, `/auth/desbloquear` y `/auth/logout`; lo demás responde 403 `CAMBIO_PASSWORD_OBLIGATORIO` (D-41). |
| Roles | Se validan en el servidor con `@PreAuthorize` en cada endpoint; el frontend solo oculta botones, nunca es la única barrera. |
| Límite de intentos | Por cuenta: 5 fallos bloquean la cuenta 5 minutos (en la base de datos). Por dirección IP: 20 fallos en 15 minutos responden 429 `DEMASIADOS_INTENTOS` (en memoria, D-42). |
| Contraseña temporal | Vence a los 30 minutos y sirve para un solo ingreso; después responde `PASSWORD_TEMPORAL_VENCIDA` y el ADM debe asignar otra (D-42). |
| CSRF | `csrf.spa()` de Spring Security con `CookieCsrfTokenRepository` (cookie `XSRF-TOKEN`, SameSite=Strict, legible por JavaScript). Angular la devuelve en la cabecera `X-XSRF-TOKEN` con `withXsrfConfiguration`. |
| Login | Tras 5 intentos fallidos, el usuario queda bloqueado 5 minutos. Se audita. |
| Autorización | `@PreAuthorize` en los servicios, según la tabla de permisos de D-15. El frontend oculta lo que el rol no puede hacer, pero **la regla real está en el backend**. |
| Contraseñas | Se guardan solo como hash BCrypt de fuerza 12, nunca en texto plano. Mínimo 8 caracteres. Se rechazan las contraseñas comunes o filtradas (lista incluida en la aplicación, porque Tiqueo funciona sin internet), las secuencias como `12345678` o `qwertyui`, las que repiten uno o dos caracteres y las que contienen el nombre de usuario (D-42). |
| Token del agente | En el primer arranque, el backend crea la estación local y escribe su token en `C:\ProgramData\Tiqueo\config\agente.token`, accesible solo para los servicios y los administradores de Windows. ADM puede regenerarlo. |
| Secretos | La contraseña de `tiqueo_app` la genera el instalador y la guarda en `C:\ProgramData\Tiqueo\config\tiqueo.properties`, con permisos restringidos. La clave del QR vive en `claves_firma` (D-32). |
| Encabezados | `Content-Security-Policy` estricta (sin scripts externos), `X-Content-Type-Options` y `Referrer-Policy`. |
| Red local (F12) | Apagada por defecto. Al activarla se abre un segundo puerto de Tomcat (`TIQUEO_PUERTO_RED`, 8443) con TLS 1.2 y 1.3, sin reiniciar; al apagarla se cierra. Por HTTPS las cookies llevan `Secure`. La autoridad propia se guarda en `TIQUEO_CERTIFICADOS` (`C:\ProgramData\Tiqueo\certificados`), legible solo por la cuenta de Tiqueo, y solo puede certificar redes privadas y nombres `.local`. No se usa HSTS: impediría abrir la página antes de instalar el certificado. |
| Pantallas | Spring Boot sirve Angular (`tiqueo.web.paginas`) con las mismas cabeceras de seguridad. Son públicas; los datos no. |
| Logs | La cédula aparece enmascarada (`******5432`). Nunca se registran contraseñas ni tokens. |

---

## 6. Firma y contenido del QR (D-05, D-13, D-14)

**Formato** (unos 80 caracteres; cabe en un QR versión 4 o 5):

```
JUAN PEREZ CC 1098765432 TQ2.12.101.1.3.2V6K0QHT9ABM4RD7NE1UGS5CJP
```

| Parte | Significado |
|---|---|
| `JUAN PEREZ CC 1098765432` | Nombre (en mayúsculas, sin tildes ni signos, máximo 40) y cédula: lo primero que muestra cualquier lector |
| `TQ2` | Formato y versión |
| `12`, `101` | Rifa y número |
| `1` | Número de copia (D-14) |
| `3` | Identificador de la clave de firma (permite rotarla, D-32) |
| Últimos 26 caracteres | HMAC-SHA256 de todo lo anterior, truncado a 16 bytes, en base 32 (`0-9A-V`) |

- **Verificar** (sorteo o "verificar boleta") consiste en recalcular la firma con la clave indicada y comparar en tiempo constante.
- Si la firma es válida, se comprueba contra la base de datos: que exista, que esté EMITIDA, que la copia sea igual a `copia_actual` y que el premio sea el que se sortea.
- Los lectores de QR USB funcionan como teclado. Angular captura el texto en un campo enfocado. El código solo usa mayúsculas, dígitos, espacio y punto, que se escriben igual con el teclado en español o en inglés.

---

## 7. Agente de impresión

| Aspecto | Diseño |
|---|---|
| Tecnología | Java 21 **sin Spring**: `java.net.http`, Jackson y `javax.print`. Consumo objetivo: menos de 60 MB de RAM. |
| Ciclo | Cada **1 s** llama a `tomar` (una boleta por vez, y ninguna si la impresora no está lista). Si no hay trabajos, espera de forma progresiva hasta 3 s. Cada 5 s envía un `latido` con el estado de la impresora; tras 15 s sin latido, Tiqueo muestra "Sin conexión". |
| Construcción del ticket | Recibe **datos estructurados** (JSON) y **dibuja la boleta completa** (576 puntos de ancho, QR incluido) y la envía como imagen (`GS v 0`, en franjas de 256 líneas), seguida del corte `GS V`. Así las tildes y el QR no dependen del modelo de impresora. |
| Envío | `javax.print` con `DocFlavor.BYTE_ARRAY.AUTOSENSE` hacia la impresora configurada por nombre: va a la cola de Windows en RAW (D-08). |
| Resultado | Si la cola acepta el trabajo, informa **IMPRESO**. Si hay excepción, impresora inexistente o que no acepta trabajos, informa **FALLIDO** con el detalle. Lo que no se puede detectar por USB lo cubre la pregunta "¿Salieron bien?" (D-16). |
| Duplicados | Lleva un diario local con el último trabajo: IMPRIMIENDO antes de enviarlo e IMPRESO después. Si al reiniciar recibe el mismo trabajo y estaba IMPRESO, lo informa sin repetirlo (análisis 8.10). Si estaba IMPRIMIENDO, no se sabe si el papel salió: lo informa FALLIDO y pide revisarlo. |
| Logo | Lo descarga de `/agente/logo` cuando cambia su versión y lo guarda ya convertido a monocromo, a 576 × 96 puntos como máximo. |
| Configuración | `C:\ProgramData\Tiqueo\config\agente.properties`: URL, nombre de la impresora y ruta del token. |
| Servicio | WinSW. La impresora debe estar instalada **para todos los usuarios**, porque los servicios no ven impresoras instaladas solo para un usuario. |
| Modo simulación | `--simular <carpeta>`: escribe un `.bin` por trabajo y genera una imagen de vista previa. Sirve para desarrollar y probar sin papel. Para simular fallos se escribe en `<carpeta>/impresora.txt` un texto (la impresora no está lista) o `falla: texto` (cada boleta falla). |

**Ejemplo de carga útil de un trabajo:**

```json
{
  "trabajoId": 5531, "tipo": "ORIGINAL", "copia": 1,
  "encabezado": "Tiqueo", "rifa": "Rifa Navideña", "premio": "Televisor 55\"",
  "numero": "000101", "cliente": "Juan Pérez", "cedula": "1098765432",
  "fechaSorteo": "2027-01-30", "entregadaEn": "2026-12-19T14:32:10-05:00",
  "autorizacion": null, "mensaje": "¡Gracias por participar!",
  "qr": "JUAN PEREZ CC 1098765432 TQ2.12.101.1.3.…", "logoVersion": 4
}
```

---

## 8. Frontend Angular

### 8.1 Estructura

```
frontend/src/app/
├── core/
│   ├── auth/            AuthStore (signal del usuario), authGuard, rolGuard
│   ├── http/            interceptores: errores → toast · 401 → login · bloqueo por inactividad
│   ├── layout/          Shell: barra superior, selector de rifa activa, indicador de impresora, Ctrl+K
│   ├── stores/          RifaActivaStore, ImpresoraStore (signals; la rifa activa se recuerda en localStorage)
│   └── models/          tipos compartidos de la API
├── shared/
│   ├── ui/              EstadoBadge, NumeroBoleta, Vacío, Confirmación…
│   ├── directivas/      cedulaInput (solo dígitos, quita puntos), atajo de teclado
│   └── pipes/           numeroBoleta (6 cifras), cedulaEnmascarada, fechaCo
└── features/
    ├── generar/         pantalla de inicio (la más cuidada)
    ├── clientes/        lista, ficha e importacion/
    ├── rifas/           lista, ficha, premios y sorteo/
    ├── historial/       boletas, entregas e impresión
    ├── reportes/
    ├── verificar/       escanear QR (RF-GAN-08)
    └── configuracion/   general, boleta y logo, impresora, usuarios, respaldos y auditoría
```

### 8.2 Rutas (todas con carga diferida)

| Ruta | Pantalla | Rol |
|---|---|---|
| `/login` | Inicio de sesión | Público |
| `/` | **Generar** | OPE, ADM |
| `/historial` | Boletas, entregas e impresión (pestañas) | OPE (lo suyo), ADM |
| `/rifas`, `/rifas/:id` | Rifas, premios y resumen | Lectura OPE, ADM |
| `/rifas/:id/sorteo` | Sorteo y registro de ganadores | ADM |
| `/clientes`, `/clientes/:id` | Clientes y ficha | OPE (búsqueda), ADM |
| `/clientes/importar` | Asistente de importación | ADM |
| `/reportes` | Reportes | OPE (lo suyo), ADM |
| `/verificar` | Verificar una boleta | OPE, ADM |
| `/configuracion/**` | Ajustes | ADM |

### 8.3 Patrones

- **Páginas contenedor** (inyectan servicios y signals) y **componentes de presentación** (`input()` y `output()`, sin servicios).
- Cada funcionalidad tiene su servicio HTTP tipado (`ClientesApi`, `EntregasApi`…) y, cuando hace falta, su store de signals.
- Reactive Forms tipados, con validadores que reflejan las reglas del backend: cédula de 4 a 10 dígitos y teléfono de 7 a 10.
- Zoneless, `ChangeDetectionStrategy.OnPush` y `strict` en TypeScript y en las plantillas.
- **Estado de impresión en vivo:** mientras un lote está en curso, Generar consulta `GET /entregas/{id}` cada 1 s. La barra superior consulta `GET /impresion/estado` cada 10 s. **PROPUESTA:** polling en lugar de SSE, porque es más simple y suficiente en local.
- **Tema:** un preset propio de PrimeNG (azul noche) y Tailwind solo para la maquetación ([análisis §9](00_ANALISIS_INICIAL.md)). La fuente Inter va incluida en la aplicación.

---

## 9. Instalación, actualización y respaldos (D-27, D-30)

### 9.1 Instalador

- Un único **`TiqueoSetup.exe`** (Inno Setup) que:
  1. Copia en `C:\Program Files\Tiqueo` los programas: la aplicación y el agente (con un Java reducido hecho con `jlink`, D-53) y los binarios de PostgreSQL 17 (distribución ZIP oficial).
  2. Crea `C:\ProgramData\Tiqueo\{pgdata, config, certificados, respaldos, logs}`.
  3. Inicializa PostgreSQL (`initdb`), lo registra como servicio en `127.0.0.1:5433` y crea `tiqueo_owner` y `tiqueo_app` con contraseñas aleatorias.
  4. Registra los servicios **Tiqueo** y **Tiqueo Agente** (WinSW) con inicio automático.
  5. No pide la impresora: se elige después en Configuración → Impresora.
  6. Crea la regla de firewall «Tiqueo (red local)»: puerto 8443, perfil privado y solo la misma red.
  7. Crea un acceso directo "Tiqueo" que abre `http://localhost:8080`.
- En el primer arranque, Flyway crea el esquema y la aplicación pide crear el administrador (RF-SEG-02).

Los archivos están en `instalador/`:

| Archivo | Qué hace |
|---|---|
| `empaquetar.ps1` | Reúne la aplicación, el agente, las pantallas y Java |
| `armar.ps1` | Agrega WinSW y PostgreSQL, comprueba la huella de WinSW y crea `TiqueoSetup.exe` |
| `tiqueo.iss` | Instalador de Inno Setup; el mismo archivo instala y actualiza |
| `scripts/instalar.ps1` | Contraseñas, base de datos, servicios, firewall y accesos directos. Se puede repetir sin perder datos |
| `scripts/antes-de-actualizar.ps1` | Respaldo previo comprobado y servicios detenidos |
| `scripts/desinstalar.ps1` | Quita servicios, firewall y accesos; conserva los datos |

El registro de la instalación queda en `C:\ProgramData\Tiqueo\instalacion.log`.

### 9.2 Actualización

`TiqueoSetup` de la nueva versión:

1. Detiene Tiqueo y el agente.
2. Hace un **respaldo automático previo** y lo lee completo. Si falla, no cambia nada.
3. Reemplaza los programas, **conservando ProgramData**.
4. Arranca los servicios. Flyway aplica las migraciones nuevas.

Si falla, se restaura el respaldo previo y se reinstala la versión anterior, según un procedimiento documentado.

### 9.3 Respaldos

- `pg_dump -Fc` diario a la **hora configurada**. Si el equipo estaba apagado a esa hora, se hace **al arrancar**. Cada archivo se lee completo con `pg_restore` antes de darlo por bueno.
- Retención de 7 diarios y 4 semanales (D-31). El archivo se llama `tiqueo_AAAAMMDD_HHmm.dump`.
- **Copiar a USB:** se elige la unidad extraíble y se copia el archivo, comprobando que llegó entero (hash).
- **Restaurar (D-50):** se comprueba el archivo y su versión; modo mantenimiento (se rechaza cualquier otra petición con 503); respaldo previo; `pg_restore` genera el SQL y `psql` lo aplica en **una sola transacción** que reemplaza el esquema, confirmada solo si el archivo se leyó entero; después Flyway pone al día un respaldo más antiguo y se cierran todas las sesiones. No reinicia el servicio. Si Flyway falla, se vuelve al respaldo previo.
- Los programas `pg_dump`, `pg_restore` y `psql` se buscan en `TIQUEO_PG_PROGRAMAS` (o en el PATH). La carpeta por defecto es `TIQUEO_RESPALDOS`, `C:\ProgramData\Tiqueo\respaldos`.

### 9.4 Logs

Logback con rotación diaria y 30 días de retención, en `C:\ProgramData\Tiqueo\logs\{tiqueo,agente}.log`.

### 9.5 Recursos (objetivo RNF-07)

| Proceso | RAM estimada |
|---|---|
| Tiqueo (Spring Boot, `-Xmx512m`) | 350 a 600 MB |
| PostgreSQL (configuración ajustada) | 100 a 200 MB |
| Agente (`-Xmx64m`) | 40 a 60 MB |
| **Total** | **unos 0,5 a 0,9 GB** (< 1,5 GB ✔) |

---

## 10. Riesgos de arquitectura

| Riesgo | Mitigación |
|---|---|
| El servicio del agente no ve la impresora | Instalarla para todos los usuarios. El instalador lo verifica y la prueba de impresora lo confirma. |
| Conflicto de puertos (5433 u 8080 ocupados) | El instalador verifica los puertos y permite cambiarlos. |
| Antivirus que bloquea servicios o `pg_dump` | Exclusiones documentadas para `ProgramData\Tiqueo`. |
| Se borra o daña `ProgramData` | Respaldo diario con copia a USB y restauración probada. |
| Spring Boot y Angular evolucionan | Versiones fijadas y actualizaciones planificadas. |
| Rendimiento en un equipo modesto | Medir en la fase 3, en el equipo real o en uno similar. |

---

## 11. Decisiones de este documento (aprobadas como D-33)

1. **Repositorio único** con POM padre (backend y agente) y el frontend aparte.
2. **Módulos y dependencias** de la sección 3.1, verificados con una prueba automática.
3. **Agente sin Spring** con polling cada 1 s y `javax.print` en modo RAW.
4. **Formato del QR** (`TQ2` desde el 2026-12-23) con HMAC truncado a 16 bytes.
5. **Polling** (y no SSE) para el estado de impresión en vivo.
6. **Puertos:** 8080 para la aplicación y 5433 para PostgreSQL.
7. **Instalador:** Inno Setup, WinSW, `jpackage` y PostgreSQL en ZIP.
8. **Bloqueo de login** a los 5 intentos fallidos, durante 5 minutos.
9. **Respaldo al arrancar** si el equipo estuvo apagado a la hora programada.

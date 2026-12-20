# Tiqueo · Análisis inicial del proyecto "Rifa y Sorteos"

| Campo | Valor |
|---|---|
| Documento | 00 · Análisis inicial (primera tarea) |
| Fecha | 2026-12-19 |
| Estado | **Borrador para revisión.** El 2026-12-19 se respondieron las preguntas principales: ver [01_DECISIONES.md](01_DECISIONES.md). Si hay contradicción, **prevalece el registro de decisiones**. |
| Alcance | Análisis, alternativas, riesgos y preguntas. Sin código. |

> **Convención de este documento**
> - **[OBLIGATORIO]**: lo pediste explícitamente en el brief.
> - **[PROPUESTA]**: lo sugiero yo; necesita tu aprobación.
> - **[PREGUNTA]**: falta información; no asumo nada hasta que respondas.
> - **[RIESGO]**: problema técnico o de negocio que hay que controlar.

---

## 0. Resumen ejecutivo

1. **El brief está bien encaminado.** Monolito modular, PostgreSQL con Flyway, un agente de impresión fuera de Docker y la separación entre generar e imprimir son decisiones correctas.
2. **El mayor riesgo técnico es la impresora, no el software.** Por USB y a través del controlador de Windows, la aplicación **no puede saber** si el papel salió de verdad. Recomiendo una **prueba de concepto de impresión antes de diseñar pantallas** (sección 8).
3. **El mayor riesgo de negocio es lo que aún no está definido.** No sabemos si las boletas se venden o se regalan, cómo se elige al ganador, ni si hay requisitos legales (en Colombia las rifas están reguladas). Estas respuestas cambian el modelo de datos (sección 2).
4. **Docker en Windows tiene un costo** que conviene conocer: Docker Desktop arranca solo cuando alguien inicia sesión en Windows y consume entre 2 y 4 GB de RAM. Lo mantengo como lo pediste, pero planteo la alternativa (sección 4.2).
5. **Recomiendo un modelo de "números pre-creados por rifa"** para la asignación. Con él, las cuatro modalidades de numeración (consecutiva, aleatoria, manual y por rangos) usan la misma consulta segura y no hay que rediseñar después (sección 7).
6. **En la interfaz recomiendo combinar tres conceptos:** "rifa activa como contexto", barra superior corta y paleta de comandos con Ctrl+K. La pantalla de inicio sería **Generar** y no un dashboard (sección 6).

---

## 1. Oportunidades de mejora sobre el brief

| # | Tema | Observación | Recomendación |
|---|---|---|---|
| 1.1 | Tabla `historial_reimpresiones` | Una reimpresión es un trabajo de impresión más, con `tipo = REIMPRESION` y un motivo. Con una tabla aparte la información queda duplicada. | **[PROPUESTA]** Eliminarla. El historial sale de `trabajos_impresion`. |
| 1.2 | Anulaciones | El brief exige trazabilidad, pero no hay una entidad para ella. | **[PROPUESTA]** Crear la tabla `anulaciones` (quién, cuándo, motivo, boleta). La boleta cambia a `ANULADA` y nunca se borra. |
| 1.3 | Ventas, emisiones e impresión | El brief pregunta si conviene separarlas. | **[PROPUESTA]** Sí, en tres niveles. La **emisión** es la operación de atención (cliente, operador, cantidad y valor). La **boleta** es el número. El **trabajo de impresión** es cada intento físico. El "pago" queda como entidad futura, solo si las boletas se venden (ver P-01). |
| 1.4 | Auditoría | "Registro de operaciones importantes" no tiene tabla. | **[PROPUESTA]** Crear la tabla `auditoria` (evento, usuario, entidad, id, detalle JSON y fecha). |
| 1.5 | Autenticación | Para una SPA servida en el mismo origen, JWT añade complejidad sin beneficio. | **[PROPUESTA]** Sesión con cookie `HttpOnly` y CSRF de Spring Security, con Nginx sirviendo Angular y `/api` en el mismo origen. Así **no hace falta CORS**. Si más adelante pasa a la nube, el modelo sigue sirviendo. |
| 1.6 | Formato del número | El ejemplo `000101` tiene 6 cifras, pero el ancho no está definido. | **[PROPUESTA]** El ancho se calcula a partir del número final de la rifa (rango 0–9999, 4 cifras). Se guarda como entero y se formatea al mostrarlo. |
| 1.7 | Identificador del QR | El brief no dice qué contiene el QR. | **[PROPUESTA]** Un código de verificación opaco (UUID o HMAC corto) **sin cédula ni nombre**. Al escanearlo en la aplicación se abre la boleta. Así se protegen los datos personales y se dificulta falsificar boletas. |
| 1.8 | Documento de identidad | La cédula es solo numérica, pero algunos participantes pueden tener cédula de extranjería o pasaporte, que son alfanuméricos. | **[PREGUNTA P-08]** ¿Agregamos el campo `tipo_documento`? Si no, la validación numérica dejará fuera a esas personas. |
| 1.9 | Prueba de impresión | Hoy está planificada al final. | **[PROPUESTA]** Adelantarla a la fase 1, porque el hardware es el mayor riesgo. |
| 1.10 | Papel térmico | La tinta térmica se borra con el calor, la luz y el tiempo. | **[RIESGO]** Si el sorteo es muchos meses después, la boleta puede perder legibilidad. La base de datos es la fuente de verdad: el ganador se valida por cédula y número, no solo con el papel. |

---

## 2. Requisitos todavía no definidos (preguntas concretas)

> **Actualización 2026-12-19:** P-01, P-02, P-05, P-06, P-07, P-08, P-15 y P-18 ya tienen respuesta (D-01 a D-10). Las preguntas abiertas están al final de [01_DECISIONES.md](01_DECISIONES.md).

Las ordeno por impacto. Las de **impacto alto** cambian el modelo de datos y conviene responderlas antes del modelo entidad-relación.

### Impacto alto

| ID | Pregunta | Por qué importa |
|---|---|---|
| **P-01** | ¿Las boletas **se venden** (con cobro en caja) o **se entregan** (por ejemplo, por compras en un negocio o como promoción)? | Define si hacen falta pagos, medios de pago, caja, abonos o boletas fiadas. "Precio, si aplica" no basta. |
| **P-02** | ¿Cómo se determina el ganador? ¿Con una **lotería externa** (por ejemplo, las últimas cifras de una lotería oficial) o con un sorteo hecho **dentro de la aplicación**? | Con lotería, el rango debe coincidir con sus cifras (por ejemplo, 0000–9999). Con sorteo interno, hace falta un módulo de sorteo auditable. |
| **P-03** | ¿La aplicación debe **registrar los ganadores** y generar un acta? | No figura en el brief. Lo propongo como opcional (F-01). |
| **P-04** | ¿Las rifas tienen **autorización o requisitos legales** que la boleta deba mostrar (número de autorización, valor, lotería con la que juega o responsable)? En Colombia los juegos de suerte y azar están regulados. | Puede volver obligatorios algunos campos de la boleta y de la rifa. No asumo nada: confírmalo tú o tu asesor. |
| **P-05** | Al **anular** una boleta, ¿su número **vuelve a estar disponible** o queda bloqueado para siempre? | Cambia la regla de asignación. Para la trazabilidad recomiendo que **no** se reutilice, pero la decisión es tuya. |
| **P-06** | ¿Cuántos **números como máximo** tendrá una rifa? ¿Cientos, 10 000 o un millón? ¿Cuántas boletas se emiten al día? | Afecta el modelo de asignación y los índices. |
| **P-07** | ¿Habrá **varios usuarios u operadores** con roles distintos (por ejemplo, un administrador que anula y un vendedor que solo emite)? | Define roles y permisos desde el inicio, aunque haya un solo computador. |

### Impacto medio

| ID | Pregunta |
|---|---|
| P-08 | ¿Agregamos `tipo_documento` (cédula, cédula de extranjería, pasaporte)? ¿Qué longitud mínima y máxima tiene la cédula? |
| P-09 | ¿El teléfono es obligatorio? ¿Hacen falta otros datos (correo, dirección, ciudad)? |
| P-10 | ¿Qué significa el **estado** del cliente (activo o inactivo)? ¿Un cliente inactivo puede recibir boletas? |
| P-11 | ¿Hay un **límite de boletas** por cliente, por emisión o por rifa? |
| P-12 | Si hay **varios premios en una rifa**, ¿tienen orden (primer premio, segundo…)? ¿Cada uno tiene su propia fecha de sorteo? |
| P-13 | ¿Se puede **modificar una rifa** después de emitir boletas? Recomiendo bloquear el rango y la fecha cuando ya hay boletas. |
| P-14 | ¿Cada boleta lleva **un número**, o una boleta puede llevar varios números (algo común en rifas de talonario)? |
| P-15 | ¿Al reimprimir, la boleta debe mostrar la marca "**REIMPRESIÓN**" o "COPIA"? Por control lo recomiendo. |
| P-16 | ¿Qué columnas trae hoy tu Excel de clientes? Un archivo de ejemplo **con datos ficticios** ayudaría mucho. |
| P-17 | ¿Se necesita autorización de **tratamiento de datos personales**? En Colombia aplica la Ley 1581 de 2012. Si es así, ¿registramos la aceptación del cliente? |
| P-18 | ¿Qué conexión usará la impresora: **USB o red (LAN)**? ¿Tu unidad tiene el puerto de red? Esto cambia mucho la confiabilidad (sección 8). |
| P-19 | ¿Qué computador se usará (RAM, edición de Windows, disco)? ¿Se apaga cada noche? |
| P-20 | ¿Dónde se guardan las copias de seguridad (disco externo, otra carpeta, la nube)? ¿Cada cuánto? |
| P-21 | ¿El nombre visible del producto es **Tiqueo** o **Rifa y Sorteos**? (Por ejemplo: "Tiqueo · Rifas y sorteos".) |
| P-22 | ¿Necesitas **logo o imagen** en la boleta? Se puede, pero conviene validarlo en la prueba de concepto. |

---

## 3. Funcionalidades adicionales que aportan valor (todas opcionales)

| ID | Funcionalidad | Valor | Esfuerzo |
|---|---|---|---|
| F-01 | **Registro del sorteo y de los ganadores**, con acta en PDF | Cierra el ciclo de la rifa y deja evidencia. | Medio |
| F-02 | **Verificar una boleta con lector de códigos** (escanear el QR o el código de barras) | Permite validar boletas en segundos, por ejemplo al entregar el premio. | Bajo |
| F-03 | **Lector de código de barras para la cédula** | Evita errores de digitación. El lector funciona como teclado, así que no cambia la pantalla. **Hipótesis:** leer el PDF417 de la cédula colombiana para autocompletar nombres requiere validar ese formato; la lectura del número debe probarse primero. | Bajo o medio |
| F-04 | **Botón "Prueba de impresora"** en Configuración | Diagnostica papel, corte y QR sin gastar boletas reales. | Bajo |
| F-05 | **Plantilla de boleta configurable** (textos, mensaje de agradecimiento, mostrar u ocultar campos) | Sirve para rifas distintas sin cambiar el código. | Medio |
| F-06 | **Respaldo automático programado** con retención (por ejemplo, 7 diarios y 4 semanales) | Protege contra la pérdida de datos. | Bajo |
| F-07 | **Atajos de teclado** en toda la aplicación | Atención más rápida (sección 6.3). | Bajo |
| F-08 | **Mapa de números** de la rifa (cuadrícula de disponibles y asignados) | Necesario para la selección manual. También es visualmente útil. | Medio |
| F-09 | **Cierre del día**: boletas emitidas, anuladas y valor (si se venden) | Control diario. | Bajo |
| F-10 | Envío de la boleta digital (WhatsApp o correo) | Requiere internet. **Fuera del alcance inicial.** | Alto |

---

## 4. Evaluación de la arquitectura

### 4.1 Angular + Spring Boot: veredicto

**Adecuada.** Para una sola PC es más infraestructura de la estrictamente necesaria, pero cumple tu requisito principal: **poder crecer a multiusuario o a un servidor sin reescribir**. Con una API REST bien definida, el frontend y el backend evolucionan por separado.

```mermaid
flowchart LR
  subgraph PC["PC Windows (localhost)"]
    B["Navegador<br/>Angular SPA"]
    subgraph D["Docker Compose"]
      N["Nginx<br/>sirve Angular<br/>proxy /api"]
      S["Spring Boot<br/>API REST"]
      P[("PostgreSQL<br/>volumen persistente")]
    end
    A["Print Agent<br/>servicio Windows"]
    I["Xprinter XP-N160II"]
  end
  B -- "http://localhost" --> N
  N -- "/api/*" --> S
  S --> P
  A -- "pide trabajos pendientes<br/>y reporta resultado" --> N
  A -- "ESC/POS" --> I
```

**Puntos clave:**

- **Un solo origen.** El navegador habla solo con Nginx: `localhost` sirve el SPA y `/api` se reenvía a Spring. **No hay CORS** que configurar ni que proteger.
- **Solo Nginx publica un puerto, y solo en `127.0.0.1`.** PostgreSQL y Spring no son accesibles desde la red.
- **El agente de impresión consulta al backend ("pull"), no al revés.** Detalles en la sección 7.4.

### 4.2 Docker en Windows: lo que debes saber

> **Actualización 2026-12-19 (D-30):** Docker solo para desarrollo e instalación nativa en el equipo del negocio. Ver [01_DECISIONES.md](01_DECISIONES.md).

| Aspecto | Docker Desktop (lo pedido) | Alternativa nativa |
|---|---|---|
| Arranque | Arranca **después de iniciar sesión en Windows**. Si la PC se reinicia sin que nadie inicie sesión, la aplicación no está disponible. | PostgreSQL y Spring Boot como servicios de Windows, activos desde el encendido. |
| Recursos | WSL2 con 2 a 4 GB de RAM | Unos 500 MB a 1 GB |
| Instalación y actualización | `docker compose pull/up`: muy limpio y reproducible | Instalador propio: más trabajo de empaquetado |
| Paso a un servidor | Directo, porque es el mismo `compose` | Requiere empaquetar de nuevo |
| Licencia | Docker Desktop es gratuito para empresas pequeñas (menos de 250 empleados y menos de 10 M USD de ingresos). Verifica que tu caso cumpla. | Sin costo |

**[PROPUESTA]** Mantener Docker, como pediste, porque facilita la evolución y las actualizaciones. Hay que configurar Docker Desktop para que arranque con la sesión y Windows para que **inicie sesión automáticamente** en el usuario del punto de atención. Lo valido con P-19 (las características del equipo).

### 4.3 Organización del backend (monolito modular)

**[PROPUESTA]** Paquetes por módulo y, dentro de cada uno, capas simples. Se aplica Clean Architecture solo donde aporta: en asignación e impresión hay reglas de negocio reales, y en los CRUD sencillos sería ceremonia.

```
backend/src/main/java/.../tiqueo/
├── compartido/      (errores, auditoría, utilidades, configuración web)
├── seguridad/       (usuarios, roles, sesión, token del agente)
├── clientes/
├── importacion/     (Excel)
├── rifas/           (rifas, premios, números)
├── emisiones/       (emisiones, boletas, anulaciones, asignación) ← núcleo
├── impresion/       (cola, trabajos, plantilla ESC/POS, API del agente)
├── reportes/
└── configuracion/
```

Cada módulo sigue el esquema `api/` (controladores y DTO), `aplicacion/` (servicios con `@Transactional`), `dominio/` (entidades y reglas) e `infraestructura/` (repositorios). Los módulos se comunican **solo a través de servicios públicos**, nunca con el repositorio de otro módulo.

*Opcional:* Spring Modulith verifica estas fronteras con una prueba automática. Lo evaluaría en la fase 2 y solo si no complica el proyecto.

### 4.4 Versiones verificadas hoy (2026-12-19)

Consulté el registro npm y Maven Central. **Propuesta, no compromiso**: se congelan al crear el proyecto.

| Componente | Versión propuesta | Comprobación |
|---|---|---|
| Node.js | **24 LTS** (tienes la 24.22.3) | Angular 22 exige `^22.22.3 \|\| ^24.15.0 \|\| >=26` ✔ |
| Angular / CLI | **22.3.x** → **21.2.x** por D-40 | Última estable publicada: 22.3.4 |
| PrimeNG | **22.1.x** → **21.1.10 (MIT)** por D-40 | La 22 exige clave de licencia |
| Tailwind CSS | **4.3.x** | Con el plugin `tailwindcss-primeui` 0.6.x (compilación CSS para v4) |
| Iconos | **`@lucide/angular`** (1.94.x) | El paquete antiguo `lucide-angular` quedó desactualizado |
| Pruebas frontend | Vitest (predeterminado del CLI moderno) | Confirmarlo al generar el proyecto |
| Java | **21 LTS**. **Hoy tienes instalado el JDK 17: hay que instalar el 21** (Temurin). | Java 25 también es LTS y Spring Boot 4.2 lo soporta. Mantengo 21 como pediste: tiene soporte hasta 2028–2029 y es suficiente. |
| Spring Boot | **4.2.x** (Maven Central: 4.2.1) | Mínimo Java 17. Usa Spring Framework 7, Jakarta EE 11 e Hibernate 7. |
| Flyway | La versión que gestiona Spring Boot | Necesita el módulo `flyway-database-postgresql` |
| PostgreSQL | **17** (18 si Flyway gestionado lo soporta sin advertencias) | Se verifica en la fase 2 |
| Docker | Ya tienes Docker 29.10 | ✔ |
| Apache POI | 5.x | Admite XLSX (XSSF) y XLS (HSSF) |

**[RIESGO]** Históricamente, PrimeNG introduce cambios incompatibles entre versiones mayores (por ejemplo, el sistema de temas cambió en la v18). Hay que fijar las versiones exactas y actualizar de forma planificada.

### 4.5 Arquitectura Angular: qué usar y qué no

| Elemento | Decisión propuesta | Justificación |
|---|---|---|
| Componentes standalone | Sí, en todos | Es el estándar actual |
| Zoneless + Signals | Sí. Estado local y de pantalla con `signal`/`computed` | Más simple y rápido. Sin NgRx: la aplicación no lo necesita. |
| Estado compartido | Servicios singleton con signals (`ClienteActualStore`, `RifaActivaStore`) | Patrón sencillo y suficiente |
| Formularios | Reactive Forms con tipado estricto | Es lo que pediste y es estable |
| Router | Lazy loading por funcionalidad (`loadChildren`) | Solo carga lo que se usa |
| HTTP | `HttpClient` con interceptores de errores (toast global) y de sesión expirada | Manejo de errores centralizado |
| Guards | Solo `authGuard` y `rolGuard` | Sin guards innecesarios |
| Presentación y lógica | Componentes "contenedor" (página) y componentes de presentación (inputs y outputs) | Evita componentes gigantes |
| TypeScript | `strict: true` y plantillas estrictas | Detecta errores en compilación |

La estructura de carpetas del brief me parece correcta. Solo propongo **fusionar `premios/` dentro de `rifas/`**, porque un premio no existe sin su rifa, y **renombrar `boletas/` a `emision/`** si la pantalla principal se llama "Generar".

---

## 5. Seguridad y confiabilidad: resumen

- **Puertos**: solo Nginx, en `127.0.0.1:80` (o 8080). PostgreSQL y Spring quedan en la red interna de Docker.
- **Credenciales**: en un `.env` fuera del repositorio. Contraseñas de usuario con BCrypt. El primer administrador se crea en el primer arranque, sin contraseñas por defecto.
- **Agente de impresión**: se autentica con un **token de estación** (guardado como hash en la base de datos y revocable) y solo accede a `/api/agente/**`.
- **Integridad**: `UNIQUE (rifa_id, numero)`, claves foráneas, `CHECK` de estados y de rango, y transacciones en la asignación.
- **Excel**: límites de tamaño y de filas, solo la primera hoja o la seleccionada, protección contra "zip bombs" (POI `ZipSecureFile`), sin ejecutar fórmulas y archivo procesado en memoria o en una carpeta temporal que se borra al terminar.
- **Copias de seguridad**: `pg_dump` programado, retención, restauración **probada** y documentada.

---

## 6. Propuestas UX/UI sin menú lateral

Base visual común: azul noche (`#0F1B33`–`#16264A`) para la barra superior y los acentos, blanco y grises fríos en las superficies, un solo color de acción y colores de estado (verde: impreso, ámbar: pendiente, rojo: fallido). Tipografía **Inter** (incluida dentro de la aplicación, sin internet). Los números de boleta en una fuente tabular.

Las seis propuestas que siguen cambian **la forma de navegar**, no solo los colores. Los dibujos son esquemas de estructura y no mockups finales.

### Concepto A · "Mostrador": barra superior + Generar como inicio

```
┌──────────────────────────────────────────────────────────────────────┐
│ ◆ Tiqueo   GENERAR  Clientes  Rifas  Historial  Reportes   ⚙  👤     │
├──────────────────────────────────────────────────────────────────────┤
│                                                                      │
│   [ la pantalla Generar ocupa todo; es lo primero al abrir ]         │
│                                                                      │
└──────────────────────────────────────────────────────────────────────┘
```

- **Navegación:** 5 o 6 pestañas fijas arriba. Generar es la pantalla de inicio. Importación queda dentro de Clientes y Configuración se abre desde ⚙.
- **A favor:** familiar, de cero clics para la tarea principal.
- **En contra:** las estadísticas no se ven al entrar.

### Concepto B · "Lanzador": tarjetas grandes

```
┌──────────────────────────────────────────────────────────────────────┐
│ ◆ Tiqueo                                         Rifa: TV 55" ▾  👤  │
├──────────────────────────────────────────────────────────────────────┤
│   Buenos días · 132 boletas hoy · 2 trabajos pendientes              │
│  ┌──────────────┐ ┌──────────────┐ ┌──────────────┐                  │
│  │  GENERAR     │ │  Clientes    │ │  Rifas       │                  │
│  │  BOLETAS  ▶  │ │  4 210       │ │  3 activas   │                  │
│  └──────────────┘ └──────────────┘ └──────────────┘                  │
│  ┌──────────────┐ ┌──────────────┐ ┌──────────────┐                  │
│  │  Historial   │ │  Reportes    │ │  Ajustes     │                  │
│  └──────────────┘ └──────────────┘ └──────────────┘                  │
└──────────────────────────────────────────────────────────────────────┘
```

- **Navegación:** inicio → tarjeta → módulo a pantalla completa con migas de pan ("Inicio › Clientes") y la tecla Esc para volver.
- **A favor:** muy claro para usuarios nuevos y fácil de aprender.
- **En contra:** cada cambio de módulo exige volver al inicio (un clic extra).

### Concepto C · "Comando": minimalista con paleta Ctrl+K

```
┌──────────────────────────────────────────────────────────────────────┐
│ ◆ Tiqueo        ┌───────────────────────────────────────┐      👤    │
│                 │ 🔍 Cédula, número de boleta o acción… │  Ctrl+K    │
│                 └───────────────────────────────────────┘            │
├──────────────────────────────────────────────────────────────────────┤
│        > 10987                                                       │
│          👤 1098765432 · Juan Pérez         → Generar boletas        │
│          🎟 Boleta 010987 · Rifa TV 55"     → Ver boleta             │
│          ⚡ Importar clientes desde Excel                            │
└──────────────────────────────────────────────────────────────────────┘
```

- **Navegación:** no hay menús permanentes. Todo se busca: una cédula, un número de boleta o una acción ("importar", "reimprimir").
- **A favor:** el más rápido para usuarios expertos y visualmente muy limpio.
- **En contra:** difícil de descubrir para un usuario nuevo. **Funciona mejor como complemento** que como navegación única.

### Concepto D · "Escritorio de trabajo": pestañas de documentos

```
┌──────────────────────────────────────────────────────────────────────┐
│ ◆ Tiqueo  [+ Nuevo ▾]                                          👤    │
├──────────────────────────────────────────────────────────────────────┤
│ ▣ Generar ✕ │ 👤 Juan Pérez ✕ │ 🎟 Rifa TV 55" ✕ │ 📊 Reporte ✕ │    │
├──────────────────────────────────────────────────────────────────────┤
│  contenido de la pestaña activa (cada pestaña conserva su estado)    │
└──────────────────────────────────────────────────────────────────────┘
```

- **Navegación:** cada cliente, rifa o reporte se abre en una pestaña, como en un navegador o un IDE. "+ Nuevo" abre módulos.
- **A favor:** permite trabajar con varias cosas a la vez sin perder lo escrito. Se siente como software de escritorio.
- **En contra:** más complejo de construir (estado por pestaña) y puede saturar a usuarios poco técnicos.

### Concepto E · "Dock inferior"

```
┌──────────────────────────────────────────────────────────────────────┐
│ ◆ Tiqueo · Rifa TV 55" ▾                        🖨 Lista   👤         │
├──────────────────────────────────────────────────────────────────────┤
│                    área de trabajo a pantalla completa               │
├──────────────────────────────────────────────────────────────────────┤
│         [🎟 Generar] [👥 Clientes] [🏆 Rifas] [🕘 Historial] [📊] [⚙] │
└──────────────────────────────────────────────────────────────────────┘
```

- **Navegación:** dock con iconos y etiquetas en la parte inferior, como un punto de venta o una tableta. Arriba solo queda el contexto.
- **A favor:** botones grandes, cómodo con pantalla táctil y llamativo.
- **En contra:** poco habitual en software administrativo y ocupa altura vertical.

### Concepto F · "Rifa como espacio de trabajo" (navegación contextual)

```
┌──────────────────────────────────────────────────────────────────────┐
│ ◆ Tiqueo   ┃ Rifa: Televisor 55" · sorteo 30/01 ▾ ┃   Clientes ⚙ 👤 │
├──────────────────────────────────────────────────────────────────────┤
│   GENERAR    Números    Premios    Participantes    Reportes         │
├──────────────────────────────────────────────────────────────────────┤
│   (todo lo de abajo está filtrado por la rifa activa)                │
└──────────────────────────────────────────────────────────────────────┘
```

- **Navegación:** primero se elige la rifa (o queda la última usada). Las pestañas secundarias son de esa rifa. Lo global (Clientes, Configuración) queda a la derecha.
- **A favor:** coincide con el modelo mental ("estoy vendiendo la rifa del televisor"), evita filtros repetidos y elimina el riesgo de emitir boletas en la rifa equivocada.
- **En contra:** las vistas que cruzan varias rifas necesitan un modo "Todas las rifas".

### ★ Recomendación: híbrido F + A + C

```
┌──────────────────────────────────────────────────────────────────────────┐
│ ◆ Tiqueo │ Rifa ▾ Televisor 55"  │ GENERAR Historial Rifas Clientes      │
│          │ 1 245 / 10 000 asign. │ Reportes        🔍 Ctrl+K   🖨 ●  ⚙ 👤 │
└──────────────────────────────────────────────────────────────────────────┘
```

- **Barra superior única** con selector de **rifa activa** (F), 5 destinos visibles (A), **búsqueda universal Ctrl+K** (C) e **indicador de la impresora** 🖨 (verde: lista, ámbar: trabajos pendientes, rojo: error).
- **Generar es la pantalla de inicio.** El "dashboard" pasa a ser una franja de indicadores dentro de Historial o Reportes, porque quien atiende el mostrador no necesita gráficos para trabajar.
- Si prefieres un inicio más visual, el concepto B puede añadirse como pantalla "Resumen".

### 6.1 Pantalla Generar (prioridad máxima)

```
┌──────────────────────────────────────────────────────────────────────────┐
│ (barra superior)                                                         │
├────────────────────────────────────────────┬─────────────────────────────┤
│  CÉDULA                                    │  IMPRESIÓN EN CURSO         │
│  ┌──────────────────────────────────────┐  │  010101  ✔ impresa         │
│  │ 1098765432                         ⏎ │  │  010102  ✔ impresa         │
│  └──────────────────────────────────────┘  │  010103  ⟳ imprimiendo     │
│  ┌──────────────────────────────────────┐  │  010104  ○ en cola         │
│  │ 👤 Juan Pérez · 300 123 4567         │  │  010105  ○ en cola         │
│  │    12 boletas en esta rifa · Ver ›   │  │                             │
│  └──────────────────────────────────────┘  ├─────────────────────────────┤
│  CANTIDAD                                  │  ÚLTIMAS EMISIONES          │
│  [ 1 ] [ 2 ] [ 5 ] [ 10 ]  ┌─────┐         │  14:32 J. Pérez  ×5  ✔     │
│                            │  5  │         │  14:29 M. Gómez  ×2  ⚠ 1   │
│                            └─────┘         │        [Reimprimir]         │
│  Numeración: Consecutiva ▾                 │  14:25 L. Ruiz   ×1  ✔     │
│                                            │                             │
│  ┌──────────────────────────────────────┐  │                             │
│  │   GENERAR E IMPRIMIR 5 BOLETAS  F9   │  │                             │
│  └──────────────────────────────────────┘  │                             │
└────────────────────────────────────────────┴─────────────────────────────┘
```

**Cliente que no existe:** debajo de la cédula aparece un formulario en línea, no un diálogo:
`Nombres · Apellidos · Teléfono · [Registrar y continuar ⏎]`.

### 6.2 Flujo con el mínimo de pasos (solo teclado)

| Paso | El operador… | El sistema… |
|---|---|---|
| 1 | Escribe la cédula + Enter (o la escanea) | Busca. Si existe, muestra la tarjeta y **mueve el foco a Cantidad**. Si no existe, abre el formulario en línea con el foco en Nombres. |
| 2 | (Solo si es nuevo) Nombres → Tab → Apellidos → Tab → Teléfono + Enter | Registra y mueve el foco a Cantidad |
| 3 | Escribe la cantidad (o pulsa 1/2/5/10) + Enter | Muestra el resumen: rifa, cliente, cantidad y valor total si aplica |
| 4 | Enter o F9 para confirmar | **Asigna los números de forma atómica**, los muestra, encola la impresión, limpia la pantalla y **vuelve el foco a Cédula** |

**Cliente existente: unos 4 a 6 segundos.** La vista previa del paso 3 es una confirmación en el mismo panel y no un diálogo aparte.

**[PROPUESTA] La vista previa no muestra los números exactos antes de confirmar.** Los números se asignan en el paso 4 dentro de una transacción. Si se mostraran antes, habría que **reservarlos** (con tiempo de expiración) y eso complica la lógica sin beneficio para la numeración consecutiva o aleatoria. La reserva temporal sí hará falta para la **selección manual** (cuadrícula de números).

### 6.3 Atajos propuestos

| Tecla | Acción |
|---|---|
| F2 | Ir a Generar y enfocar Cédula |
| Ctrl+K | Búsqueda universal |
| F9 | Generar e imprimir |
| Esc | Cancelar o limpiar la operación actual |
| Alt+R | Reimprimir la última emisión fallida |

---

## 7. Generación e impresión de boletas

> **Actualización 2026-12-19 (D-03):** la numeración es **solo consecutiva y sin máximo**. Las secciones 7.1 y 7.2 quedan como referencia histórica: se descartan las demás modalidades y el modelo de números pre-creados. Ver [01_DECISIONES.md](01_DECISIONES.md).

### 7.1 Modalidades de numeración

| Modalidad | Ventajas | Desventajas | Fase |
|---|---|---|---|
| **Consecutiva** | Simple, predecible y fácil de auditar | Los números "bonitos" (por ejemplo, 7777) se agotan en orden. Revela cuántas boletas se han vendido. | **Inicial [OBLIGATORIO]** |
| **Aleatoria sin repetición** | Transmite equidad y no revela el volumen vendido | Requiere elegir al azar entre los disponibles de forma eficiente | Futura |
| **Selección manual** | El cliente elige su número favorito (muy común) | Requiere cuadrícula, reserva temporal y es más lenta | Futura |
| **Por rangos** | Sirve para asignar bloques (por ejemplo, a un vendedor) | Requiere controlar que los rangos no se solapen | Futura |

### 7.2 Modelo de asignación recomendado: números pre-creados

**[PROPUESTA]** Al **activar** una rifa se crean todas sus filas en `numeros_rifa (rifa_id, numero, estado)` con el estado `DISPONIBLE`. Asignar números consiste en **tomar N filas disponibles y bloquearlas**:

| Modalidad | Cómo se eligen las filas |
|---|---|
| Consecutiva | `ORDER BY numero` |
| Aleatoria | Elección aleatoria entre las disponibles |
| Manual | `WHERE numero IN (…)` |
| Rango | `WHERE numero BETWEEN a AND b` |

Las cuatro usan `FOR UPDATE SKIP LOCKED` dentro de la misma transacción, que también crea la emisión, las boletas y los trabajos de impresión. Si algo falla, **no se asigna nada**. Como última barrera queda `UNIQUE (rifa_id, numero)` en `boletas`.

- **Por qué:** una sola técnica sirve para todas las modalidades y es segura aunque mañana haya varios operadores a la vez. "Números disponibles" se convierte en una consulta trivial.
- **Costo:** una fila por número. Con 1 000 000 de números serían unos 50 a 80 MB, aceptable para PostgreSQL. Depende de P-06.
- **Alternativa más simple** (solo para la consecutiva): un contador `siguiente_numero` en la rifa con bloqueo de fila. Es más liviana, pero obliga a rediseñar cuando llegue la modalidad aleatoria o la manual.

### 7.3 Ciclo de vida

```mermaid
stateDiagram-v2
  direction LR
  state "Boleta" as B {
    [*] --> EMITIDA
    EMITIDA --> ANULADA : anulación (motivo, usuario)
  }
  state "Trabajo de impresión" as T {
    [*] --> PENDIENTE
    PENDIENTE --> EN_PROCESO : el agente lo toma (con plazo de expiración)
    EN_PROCESO --> IMPRESO : el agente confirma
    EN_PROCESO --> FALLIDO : error (papel, tapa, conexión)
    EN_PROCESO --> PENDIENTE : vence el plazo sin respuesta
    FALLIDO --> PENDIENTE : reintento
  }
```

- **Lo esencial:** el estado de la impresión pertenece al **trabajo**, no a la boleta. Un fallo de impresión **nunca** toca la numeración.
- **Reintento**: el mismo trabajo vuelve a `PENDIENTE` (por ejemplo, porque se acabó el papel).
- **Reimpresión**: es un trabajo **nuevo** con `tipo = REIMPRESION`, el usuario y el motivo. La boleta y su número no cambian.

### 7.4 Comunicación con el agente: modelo "pull"

```mermaid
sequenceDiagram
  participant U as Operador (Angular)
  participant S as Spring Boot
  participant DB as PostgreSQL
  participant A as Print Agent
  participant I as Impresora
  U->>S: POST /api/emisiones (cédula, cantidad)
  S->>DB: TX: tomar números + emisión + boletas + trabajos PENDIENTES
  S-->>U: 201 (números asignados)
  loop cada ~1 s (o long-polling)
    A->>S: POST /api/agente/trabajos/tomar (token de estación)
    S->>DB: marcar EN_PROCESO con plazo
    S-->>A: trabajos con los datos de la boleta
  end
  A->>I: bytes ESC/POS
  A->>S: POST /api/agente/trabajos/{id}/resultado (IMPRESO | FALLIDO + detalle)
  U->>S: consulta el estado (polling o SSE)
  S-->>U: estado de cada boleta
```

**Por qué "pull" (el agente pide trabajos) y no "push" (Spring envía al agente):**

1. Si el agente está apagado o la PC acaba de arrancar, los trabajos **esperan en la base de datos** y no se pierden.
2. El agente **no abre ningún puerto** y Docker no necesita llegar al host.
3. Cuando el sistema pase a un servidor, cada estación con impresora ejecuta su agente y "pide lo suyo" **sin cambiar la arquitectura**.
4. La base de datos es la **única fuente de verdad** de la cola.

**Dónde se forma el ticket:** **[PROPUESTA]** El backend envía **datos estructurados** (rifa, premio, número, cédula enmascarada si se decide, fecha y código QR) y el **agente arma los bytes ESC/POS**. Así la lógica específica de la impresora queda en un solo lugar y se puede cambiar de modelo sin tocar el backend.

**Agente:** Java 21, empaquetado con su propio JRE (`jpackage`/`jlink`) e instalado como servicio con WinSW o Apache Procrun. Tiene configuración local (URL, token y nombre de la impresora) y un registro en archivo con rotación.

### 7.5 Contenido de la boleta (80 mm)

> **Actualización 2026-12-19:** el QR lleva los datos del cliente y una firma (D-05), y la boleta va a la urna (D-04). La cédula **no se enmascara** y se añade el nombre.

```
        ══════════════════════════════
              [logo opcional]
           RIFA TELEVISOR 55"
        ──────────────────────────────
          Premio: Televisor 55" 4K
          Sorteo: 30 de enero de 2027

               N.º  010101
            (grande, doble ancho)

          Cédula: ******5432   (¿enmascarar? P-17)
          Emitida: 19/12/2026 14:32

                ▓▓▓▓▓▓▓▓
                ▓▓ QR ▓▓   código de verificación
                ▓▓▓▓▓▓▓▓
          ¡Gracias por participar!
        ══════════════════════════════  ✂ corte
```

---

## 8. Posibles problemas técnicos con la Xprinter XP-N160II

| # | Problema | Impacto | Mitigación |
|---|---|---|---|
| 8.1 | **Sin confirmación física por USB y spooler.** Al imprimir con el controlador de Windows en modo RAW, el agente solo sabe que Windows aceptó el trabajo, no que el papel salió. | `IMPRESO` podría ser falso, por ejemplo si se acabó el papel. | **Opción preferida: conexión por red (LAN, TCP 9100)** si tu unidad la tiene (P-18). Por TCP el canal es bidireccional y se puede consultar el estado en tiempo real (`DLE EOT`: papel, tapa, error) **antes y después** de cada boleta. Por USB: consultar el estado de la cola de Windows y ofrecer en la interfaz "¿Salieron bien? [Sí] [Reimprimir]" cuando haya dudas. |
| 8.2 | **USB directo sin controlador** (libusb o usb4java) | Permite leer el estado, pero hay que sustituir el controlador por WinUSB. | Es frágil en Windows y lo **desaconsejo** salvo que la red no sea posible. |
| 8.3 | **Tildes y ñ** (José, Muñoz) | Pueden salir símbolos extraños. | Elegir la página de códigos con `ESC t n` (PC850 o WPC1252, según la tabla de la impresora) y **probarlo** en la prueba de concepto. Como respaldo, transliterar. |
| 8.4 | **QR nativo** (`GS ( k`) | Algunos firmware lo implementan de forma incompleta. | Probar el QR nativo. Como respaldo, generar el QR como imagen y enviarlo con `GS v 0`. |
| 8.5 | **Ancho útil** | 80 mm de papel ≈ 72 mm imprimibles = **576 puntos** a 203 ppp, o unos **48 caracteres** por línea en la fuente A. | La plantilla se diseña sobre esa cuadrícula. |
| 8.6 | **Logo** | Las imágenes en color salen mal o lentas. | Convertirlas a monocromo con tramado (dithering) y precargarlas en la memoria de la impresora (NV) si el modelo lo permite. |
| 8.7 | **Corte** | Imprimir cinco boletas sin corte entre ellas es inaceptable. | Usar `GS V` (corte parcial) **después de cada boleta**. Verificar que tu unidad tenga cortador automático (la XP-N160II normalmente lo trae). |
| 8.8 | **Velocidad y volumen** | Una boleta de unos 10 cm a 160 mm/s tarda menos de 1 s, más la latencia del spooler. | 50 boletas ≈ 1 a 2 minutos. Aceptable. La cola muestra el avance. |
| 8.9 | **Nombre del puerto o la impresora en Windows** | Cambia si se conecta en otro USB. | El agente busca la impresora por nombre configurable y muestra un error claro si no la encuentra. |
| 8.10 | **Impresiones duplicadas** si el agente se cae después de imprimir y antes de reportar | Al vencer el plazo, el trabajo vuelve a la cola y se imprime dos veces. | El agente guarda localmente "último trabajo impreso" antes de reportar. Si hay un duplicado, se trata como reimpresión. El riesgo es bajo y aceptable. |
| 8.11 | **Desgaste del papel** (ver 1.10) | Las boletas se borran con el tiempo. | Papel de buena calidad y validación del ganador contra la base de datos. |

---

## 9. Evaluación de PrimeNG + Tailwind CSS

**Veredicto: adecuado. Recomiendo la combinación con reglas claras.**

| Aspecto | Evaluación |
|---|---|
| Cobertura | Tabla con paginación, orden, filtros y exportación; formularios; diálogos; toasts; selector de fechas; carga de archivos (para el Excel); autocompletado. Cubre todo lo que pides **con una sola biblioteca**. |
| Personalización | El sistema de temas por *design tokens* (preset Aura o Lara más `definePreset`) permite definir azul noche, bordes y sombras una sola vez, sin pelear con CSS. |
| Convivencia con Tailwind | Es oficial: el plugin `tailwindcss-primeui` y el **orden de capas CSS** (`theme, base, primeng, utilities`) evitan conflictos de especificidad. |
| Riesgos | (1) Cambios incompatibles entre versiones mayores: fijar versiones. (2) La apariencia de "plantilla" por defecto se evita con un preset propio y sin el tema por defecto. |
| Alternativas | Angular Material: sólido, pero con el aspecto de Google y difícil de alejar de Material Design. Spartan (estilo shadcn): moderno, pero menos maduro y sin una tabla tan completa. |

**[PROPUESTA] Reglas para no mezclar estilos:**

1. **Tailwind** solo para la **maquetación** (rejilla, espaciado, tamaños, tipografía de páginas).
2. **PrimeNG** para **todos los controles**, con apariencia definida **solo por tokens** del preset.
3. Prohibido sobrescribir clases internas de PrimeNG (`.p-*`) desde los componentes. Si algo no se puede con tokens, se documenta la excepción.
4. Una sola biblioteca de iconos: Lucide. Los iconos internos de PrimeNG quedan como están o se reemplazan por plantilla.

---

## 10. Hoja de ruta propuesta

| Fase | Contenido | Entregable / criterio de salida |
|---|---|---|
| **0** | Este análisis y tus respuestas a P-01…P-22 | Decisiones registradas |
| **1** | Requisitos funcionales y no funcionales, reglas de negocio, arquitectura, modelo entidad-relación, flujos. **Prueba de concepto de impresión** (programa mínimo: boleta con tildes, QR, corte y estado, por USB y por red si existe). | Documentos aprobados y boleta física validada por ti |
| **2** | Propuestas UX, **mockups navegables** (HTML) de las 8 pantallas y sistema de diseño (tokens) | Mockups aprobados |
| **3** | Esqueleto: monorepo, Docker Compose, Flyway V1, autenticación, estructura Angular, preset de tema y pipeline de pruebas | `docker compose up` abre el login |
| **4** | Rifas y premios | CRUD con estados y reglas de edición |
| **5** | Clientes (búsqueda por cédula y registro en línea) | Pruebas de unicidad y validación |
| **6** | **Generación de boletas** (núcleo, numeración consecutiva) | Pruebas de concurrencia: sin duplicados aunque haya peticiones simultáneas |
| **7** | Print Agent y cola (tomar, plazo, resultado, reintento y reimpresión) | Prueba de fallos: sin papel, impresora desconectada y agente reiniciado |
| **8** | Historial, anulaciones y auditoría | Trazabilidad completa |
| **9** | Importación Excel (mapeo, vista previa, validación e historial) | Importación sin sobrescrituras silenciosas |
| **10** | Reportes (Excel y PDF) | Reportes del brief |
| **11** | Respaldos, restauración, instalador y procedimiento de actualización | Restauración probada en una instalación limpia |
| **12** | Funcionalidades opcionales aprobadas (F-01…F-09) y otras modalidades de numeración | Según lo que se apruebe |

**Estructura del repositorio propuesta:**

```
Tiqueo/
├── backend/        Spring Boot (Maven)
├── frontend/       Angular
├── print-agent/    Agente de impresión (Java)
├── deploy/         docker-compose.yml, nginx.conf, .env.example, scripts de respaldo
└── documentacion/  este documento y los siguientes
```

---

## 11. Lo que necesito de ti para avanzar

1. **Responde las preguntas de impacto alto (P-01 a P-07).** Sin ellas no conviene cerrar el modelo de datos.
2. **Elige el concepto de interfaz**: el híbrido recomendado u otro.
3. **Confirma la conexión de la impresora** (P-18) y si puedes hacer pronto la prueba de concepto de impresión.
4. Si es posible, comparte un **Excel de clientes con datos ficticios** y la misma estructura que el real.

## Fuentes consultadas para las versiones

- Registro npm (`@angular/core`, `@angular/cli`, `primeng`, `tailwindcss`, `tailwindcss-primeui`, `@lucide/angular`), consultado el 2026-12-19.
- Maven Central, `org.springframework.boot:spring-boot` (release 4.2.1), consultado el 2026-12-19.
- [Spring Boot 4.2 · System requirements](https://docs.spring.io/spring-boot/4.2/system-requirements.html)
- [Angular · Version compatibility](https://angular.dev/reference/versions)
- [PrimeNG · Tailwind CSS](https://primeng.org/tailwind) y [tailwindcss-primeui](https://github.com/primefaces/tailwindcss-primeui)

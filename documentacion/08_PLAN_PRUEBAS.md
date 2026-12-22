# Tiqueo · Plan de pruebas

| Campo | Valor |
|---|---|
| Documento | 08 · Plan de pruebas |
| Fecha | 2026-12-19 |
| Estado | **Aprobado el 2026-12-19** (D-39). |
| Base | [Requisitos](02_REQUISITOS.md) · [Modelo de datos](03_MODELO_DATOS.md) · [Plan de implementación](07_PLAN_IMPLEMENTACION.md) |

---

## 1. Principios

1. **Primero se protegen las reglas críticas.** La meta no es un porcentaje de cobertura global, sino que **cada regla crítica tenga al menos una prueba automática** que falle si se rompe (sección 4).
2. **Una base de datos real en las pruebas de integración.** Se usa PostgreSQL 17 con **Testcontainers**, que ya funciona con el Docker de este equipo. Así las restricciones `UNIQUE`, `CHECK` y las FK compuestas se prueban de verdad, cosa que H2 no permitiría.
3. **Solo datos sintéticos.** Generadores de clientes ficticios, con cédulas inventadas que cumplen el formato. Nunca se usan respaldos ni bases reales.
4. **Pruebas repetibles.** Cada prueba prepara y limpia sus propios datos. La hora se controla con un `Clock` inyectable, para probar vencimientos (60 s de impresión, 30 min de importación y 8 h de sesión) sin esperar.
5. **El hardware se prueba con un protocolo manual**, porque no se puede automatizar. El resto del agente se prueba con impresora simulada.

---

## 2. Niveles y herramientas

| Nivel | Qué se prueba | Herramientas |
|---|---|---|
| **Unitarias, backend** | Reglas de dominio: transiciones de estado, firma HMAC, formato del número, validaciones y clasificación de filas Excel | JUnit 5, AssertJ, Mockito |
| **Integración, backend** | Servicios con transacciones reales, repositorios, consultas, migraciones Flyway y restricciones de base de datos | `@SpringBootTest`, Testcontainers PostgreSQL 17 |
| **API y seguridad** | Endpoints, códigos de error (`ProblemDetail`), permisos por rol, CSRF, sesión y token del agente | MockMvc (`MockMvcTester`), Spring Security Test |
| **Arquitectura** | Dependencias entre módulos, que no haya ciclos y que las entidades no salgan de su módulo | ArchUnit |
| **Agente** | Bytes ESC/POS generados (comparados con archivos de referencia), ciclo tomar e informar, duplicados y reintentos | JUnit 5, modo `--simular`, servidor HTTP simulado (WireMock) |
| **Unitarias, frontend** | Servicios, stores de signals, pipes (número de 6 cifras, cédula enmascarada) y validadores | Vitest (predeterminado del CLI) |
| **Componentes, frontend** | Generar (flujo con teclado y escenarios), formularios (cliente nuevo y rifa), diálogos y tablas | Angular Testing Library o TestBed + Vitest |
| **Servicios HTTP, frontend** | Llamadas, interceptores de errores y de sesión, y manejo de 401, 409 y 500 | `HttpTestingController` |
| **De extremo a extremo** | Recorridos principales en el navegador real: login → generar → imprimir (simulado) → historial; sorteo; importación | Playwright (a partir de F5) |
| **Manual: hardware** | Impresora real: calidad, fallos físicos y QR leído por lectores reales | Protocolo de la sección 5.1 |
| **Manual: dispositivos** | Responsivo y acceso en red en un celular y una tablet reales | Protocolo de la sección 5.2 |
| **Manual: instalación** | Instalador, actualización y restauración en un Windows limpio | Protocolo de la sección 5.3 |

---

## 3. Ejecución

| Momento | Qué se ejecuta |
|---|---|
| Durante el desarrollo | Las pruebas del módulo en el que se trabaja |
| Al cerrar cada fase | **Todas**: `mvnw verify` (unitarias, integración, API y arquitectura), `ng test` y, desde F5, Playwright |
| Antes de entregar un instalador | Todo lo anterior, más los protocolos manuales 5.1 a 5.3 |

Cada fase registra en la documentación técnica **qué se ejecutó y el resultado real**. Si algo no se pudo ejecutar, se anota con el motivo.

---

## 4. Reglas críticas y su prueba

| # | Regla | Prueba principal | Nivel | Fase |
|---|---|---|---|---|
| C-01 | No hay números duplicados en una rifa, ni siquiera con entregas simultáneas (RN-NUM-01 a 03) | 20 hilos hacen 50 entregas cada uno sobre la misma rifa. Al final, los números son exactamente 1..N sin repetidos ni huecos | Integración | F5 |
| C-02 | La asignación es "todo o nada" | Se fuerza un fallo después de reservar el bloque: el contador y las boletas vuelven a su estado previo | Integración | F5 |
| C-03 | Solo se entregan boletas de rifas ACTIVAS | Entregar en una rifa CERRADA o en BORRADOR devuelve `RIFA_NO_ACTIVA` sin crear nada | Integración | F5 |
| C-04 | El premio pertenece a la rifa | Insertar una entrega con un premio de otra rifa la rechaza la FK compuesta | Integración (base de datos) | F5 |
| C-05 | La firma del QR detecta alteraciones | Cambiar el número, la cédula, la copia o un carácter de la firma da "inválida". Una clave rotada sigue verificando boletas antiguas | Unitaria | F5 |
| C-06 | La copia vigente es la única válida (RN-PRN-03) | Después de reimprimir, la copia 1 se rechaza en el sorteo y la copia 2 se acepta | Integración | F6, F8 |
| C-07 | Un fallo de impresión no toca la numeración (RN-PRN-01) | Trabajos FALLIDOS y reintentos dejan intactos las boletas y el contador | Integración | F6 |
| C-08 | Ningún trabajo se pierde (RNF-13) | Un trabajo EN_PROCESO vencido vuelve a la cola. Dos agentes simultáneos no toman el mismo trabajo (`SKIP LOCKED`) | Integración | F6 |
| C-09 | No se reimprime dos veces tras una caída del agente | El agente guarda el último trabajo impreso; si al reiniciar le llega el mismo, no lo envía a la impresora | Agente | F6 |
| C-10 | Solo gana el premio impreso (RN-GAN-02) | Una boleta de otro premio responde `BOLETA_DE_OTRO_PREMIO`, y la base de datos rechaza la inserción directa | Integración | F8 |
| C-11 | Un ganador por premio; una boleta gana una vez | Un segundo registro de ganador en el mismo premio o con la misma boleta se rechaza | Integración | F8 |
| C-12 | Una boleta anulada no se reimprime ni gana; la anulación es irreversible y no anula ganadoras | Cuatro casos | Integración | F7, F8 |
| C-13 | La cédula es única y válida (RN-CLI-01) | Formatos inválidos y duplicados se rechazan en el frontend, el backend y la base de datos | Las tres | F3 |
| C-14 | Un cliente inactivo no recibe boletas (RN-CLI-03) | Entregar a un inactivo devuelve `CLIENTE_INACTIVO`. Si se activa, se permite | Integración y componente | F5 |
| C-15 | La importación no sobrescribe sin decisión (RN-IMP-01) | Archivo con cambios + confirmación sin decisiones: ningún cliente existente se modifica | Integración | F9 |
| C-16 | Archivos Excel maliciosos o enormes | Zip bomb, archivo de más de 10 MB, más de 50 000 filas, fórmulas y extensión falsa: todos se rechazan con un mensaje claro y sin agotar la memoria | Integración | F9 |
| C-17 | Permisos por rol (D-15) | **Una prueba por endpoint protegido**: OPE recibe 403 en anular, rifas, importación, sorteo, configuración y reportes ajenos | API | F2 en adelante |
| C-18 | Seguridad de la sesión | Sin CSRF → 403. Bloqueo tras 5 intentos. Sesión vencida → 401. El token del agente no sirve fuera de `/api/agente/**` y viceversa | API | F2, F6 |
| C-19 | La auditoría es inalterable | El usuario `tiqueo_app` no puede hacer UPDATE ni DELETE en `auditoria` | Integración | F2 |
| C-20 | Las migraciones son correctas | Flyway sobre una base vacía y luego `ddl-auto=validate` sin errores; actualización desde la versión de la fase anterior con datos | Integración | Todas |
| C-21 | El respaldo es restaurable | `pg_dump`, restauración en otra base y verificación de conteos y de firmas QR | Integración | F11 |
| C-22 | Flujo de teclado en Generar (RNF-03) | Cédula ⏎ → cantidad ⏎ → la entrega se envía; Esc limpia; F9 confirma | Componente | F5 |
| C-23 | Rendimiento (RNF-01 y 02) | Búsqueda por cédula con 50 000 clientes en menos de 300 ms; entrega de 10 boletas en menos de 1 s (medido en integración y en el equipo real) | Integración y manual | F3, F5, F13 |

---

## 5. Protocolos manuales

### 5.1 Impresora (F1, F6 y antes de cada instalador)

| # | Caso | Resultado esperado |
|---|---|---|
| H-01 | Boleta con "ÑÚÉÍÓÁ José Muñoz" | Todos los caracteres se ven correctos |
| H-02 | QR de la boleta | Lo leen un celular (Android e iPhone) y el lector USB, y Tiqueo lo verifica como válido |
| H-03 | Lote de 20 | 20 boletas en orden, cada una cortada |
| H-04 | Logo | Nítido, centrado y sin manchas |
| H-05 | Se acaba el papel en la boleta 3 de 5 | El trabajo falla o queda pendiente; al poner papel, reintentar completa el lote **con los mismos números** |
| H-06 | Tapa abierta o impresora apagada | Lo mismo que H-05 |
| H-07 | Cable USB desconectado y reconectado | El agente lo informa y se recupera sin reiniciar |
| H-08 | El agente se detiene a mitad de un lote | Al arrancar, continúa **sin imprimir números nuevos** |
| H-09 | Reimpresión | Aparece la marca "REIMPRESIÓN n.º 2", y el QR de la copia 1 se rechaza en Verificar |
| H-10 | Legibilidad | Revisar una boleta impresa después de 7 días expuesta a la luz y el calor normales del negocio |

### 5.2 Dispositivos y red (F12)

| # | Caso |
|---|---|
| D-01 | Todas las pantallas a 375 px, 768 px y 1366 × 768: nada se corta y todo se puede tocar |
| D-02 | En celular Android (Chrome) e iPhone (Safari): login, generar 5 boletas que salen en la Xprinter del PC y escanear un QR con la cámara |
| D-03 | Con el interruptor de acceso apagado, el celular no conecta. En una red pública, el firewall bloquea |
| D-04 | Instalar el certificado de Tiqueo desde el QR: no aparecen advertencias de seguridad |

### 5.3 Instalación y recuperación (F11, F13)

| # | Caso |
|---|---|
| I-01 | Instalación en un Windows 10 y un Windows 11 limpios (máquinas virtuales de 8 GB): los tres servicios arrancan al encender el equipo |
| I-02 | Consumo total de memoria menor de 1,5 GB en uso normal |
| I-03 | Actualización de la versión N a la N+1 con datos: se conservan y se hace el respaldo previo |
| I-04 | Restaurar el respaldo de ayer: los datos y las firmas QR coinciden |
| I-05 | Copia a USB y restauración desde esa copia en otro equipo |
| I-06 | Puerto ocupado o antivirus activo: el instalador lo detecta o se aplica el procedimiento documentado |

---

## 6. Datos de prueba

- **Generador de datos sintéticos** (perfil `dev`): 50 000 clientes ficticios, 3 rifas en distintos estados y 20 000 boletas, para pruebas de rendimiento y para la revisión visual.
- **Archivos Excel de prueba** generados por las propias pruebas (`ImportacionApiTest`), con todos los casos de F9 (y uno `.xls` antiguo).
- **Archivos de referencia del agente:** los bytes esperados de cada tipo de boleta (original, reimpresión y prueba), para detectar cambios no deseados en la plantilla.

---

## 7. Decisiones de este plan (aprobadas como D-39)

1. **Testcontainers** con PostgreSQL real para las pruebas de integración (necesita Docker en el equipo de desarrollo, que ya está instalado).
2. **Playwright** para las pruebas de extremo a extremo de los recorridos principales, desde F5.
3. La lista de **reglas críticas C-01 a C-23** como mínimo obligatorio.
4. Los **protocolos manuales** de impresora, dispositivos e instalación.

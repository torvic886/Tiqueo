# Tiqueo · Flujos de usuario

| Campo | Valor |
|---|---|
| Documento | 05 · Flujos de usuario |
| Fecha | 2026-12-19 |
| Estado | **Aprobado el 2026-12-19** (D-34). |
| Base | [Requisitos](02_REQUISITOS.md) · [Arquitectura](04_ARQUITECTURA.md) |

Cada flujo indica quién lo hace, los pasos, las ramas y los **mensajes exactos** que verá el usuario. Estos textos sirven de base para los mockups.

---

## F1 · Generar boletas (OPE/ADM) · el más importante

```mermaid
flowchart TD
  A([Pantalla Generar<br/>foco en Cédula]) --> B{¿Hay rifa activa<br/>en estado ACTIVA?}
  B -- No --> B1["Aviso: 'Seleccione una rifa activa para entregar boletas'<br/>(selector de rifa resaltado)"]
  B -- Sí --> C[/Digita cédula + Enter/]
  C --> D{¿Formato válido?<br/>4 a 10 dígitos}
  D -- No --> D1["Bajo el campo: 'La cédula debe tener entre 4 y 10 dígitos'"] --> C
  D -- Sí --> E{¿Existe el cliente?}
  E -- No --> F["Formulario en línea:<br/>Nombres · Apellidos · Teléfono<br/>☐ Autorizó el tratamiento de datos"]
  F --> F1[/Enter: Registrar y continuar/] --> H
  E -- Sí --> G{¿Activo?}
  G -- No --> G1["Diálogo: 'El cliente está inactivo. ¿Desea activarlo?'<br/>[Activar y continuar] [Cancelar]"]
  G1 -- Cancelar --> A
  G1 -- Activar --> H
  G -- Sí --> H{¿Tiene autorización<br/>de datos?}
  H -- No --> H1["'Falta la autorización de tratamiento de datos.'<br/>☐ El cliente autoriza → [Continuar]"] --> I
  H -- Sí --> I["Tarjeta del cliente:<br/>nombre · teléfono · 'N boletas en esta rifa · M en total'<br/>foco en Cantidad"]
  I --> J[/"Premio (preseleccionado: el único o el último usado)"<br/>Cantidad o botones 1·2·5·10/]
  J --> K{¿Cantidad > 20?}
  K -- Sí --> K1["'¿Seguro que son 50 boletas?' [Sí, generar] [Corregir]"]
  K1 -- Corregir --> J
  K1 -- Sí --> L
  K -- No --> L[/Enter o F9: GENERAR E IMPRIMIR/]
  L --> M{¿Transacción correcta?}
  M -- "No (por ejemplo, la rifa se cerró)" --> M1["Toast de error con el motivo<br/>(no se asignó ningún número)"] --> A
  M -- Sí --> N["Números asignados: 000101 – 000105<br/>panel de impresión en vivo → F2"]
  N --> A
```

**Objetivos medibles (RNF-03):** con un cliente existente bastan **3 pulsaciones de Enter** (cédula, cantidad y confirmar) y **6 segundos o menos**.

**Detalles:**

- La cédula acepta texto pegado con puntos o espacios (`1.098.765.432`) y lo limpia.
- Un lector de código de barras que funcione como teclado sirve sin configurar nada (F-03).
- Esc cancela la operación en curso y vuelve a la cédula, sin borrar el último lote del panel.
- El formulario de cliente nuevo valida al escribir: nombres y apellidos obligatorios, teléfono de 7 a 10 dígitos.

---

## F2 · Seguimiento del lote y "¿Salieron bien?" (OPE/ADM)

```mermaid
sequenceDiagram
  participant G as Pantalla Generar
  participant S as Tiqueo (backend)
  participant A as Agente
  G->>S: POST /entregas → 201 (5 boletas, 5 trabajos PENDIENTE)
  loop cada 1 s mientras haya trabajos sin terminar
    G->>S: GET /entregas/{id}
    S-->>G: estado de cada boleta
  end
  A->>S: tomar → imprime → resultado
  Note over G: Todas IMPRESO
  G->>G: "¿Salieron bien las 5 boletas?" [Sí ⏎] [Reimprimir alguna]
```

| Situación | Qué ve el operador |
|---|---|
| Todo bien | Lista con ✔. Pregunta "¿Salieron bien las 5 boletas?" con el foco en **[Sí]**. Con Enter se cierra la pregunta y se puede atender al siguiente cliente. |
| Reimprimir alguna | Casillas junto a cada número, motivo (lista: "Atasco", "Borrosa", "Cortada", "Otro") y la confirmación "☐ Retiré la boleta dañada". Luego sigue F3. |
| Una falla (por ejemplo, impresora sin papel) | La fila aparece en rojo: "000103 · Falló: la impresora no responde". Las siguientes esperan. Botón **[Reintentar]** (Alt+R), que devuelve el trabajo a PENDIENTE sin cambiar el número, y **[Sí salió]**, que lo marca como impreso si el papel sí salió. |
| La impresora no está lista (sin papel, apagada) | Las boletas quedan "En cola", con el problema a la vista, y salen solas cuando se resuelve. |
| El agente se detuvo a mitad de una boleta | Esa boleta aparece como fallida: "revise si el papel salió". No se repite sola. Las demás siguen. |
| Agente sin conexión | La barra superior muestra "🖨 Agente de impresión sin conexión". Las boletas quedan "En cola" y se imprimen solas cuando el agente vuelve. |
| El operador atiende a otro cliente antes de que termine el lote | El lote anterior pasa a "Últimas entregas" con su estado y sigue actualizándose. |

---

## F3 · Reimprimir una boleta (OPE/ADM)

Se accede desde F2, desde "Últimas entregas", desde el Historial o desde la ficha del cliente.

1. Se elige la boleta y **[Reimprimir]**.
2. Diálogo: motivo (obligatorio) y "☐ Retiré la boleta dañada" (obligatorio).
3. Si la boleta está ANULADA, todavía en cola, o su rifa ya terminó (sorteada o cancelada), no se puede reimprimir (RN-PRN-04).
4. Se confirma. El sistema crea la **copia n.º X**, que se imprime con la marca "REIMPRESIÓN n.º X", y la copia anterior **deja de ser válida** para el sorteo.
5. Toast: "Boleta 000103 enviada a reimprimir (copia 2)".

---

## F4 · Anular una boleta (ADM)

1. Historial o ficha del cliente → boleta → **[Anular]**.
2. Diálogo: "Anular la boleta 000103 de Juan Pérez. **Esta acción no se puede deshacer** y el número no se volverá a usar." Motivo (obligatorio) → [Anular boleta].
3. Si es una boleta ganadora, aparece "No se puede anular una boleta ganadora" (RN-ANU-02).
4. La boleta queda ANULADA, con auditoría. En las listas se ve tachada, con la etiqueta "Anulada".

---

## F5 · Sorteo y registro de ganadores (ADM)

```mermaid
flowchart TD
  A([Rifa → Sorteo]) --> B{¿Rifa CERRADA?}
  B -- "No (ACTIVA)" --> B1["'Para sortear, primero cierre la rifa:<br/>no se podrán entregar más boletas.' [Cerrar rifa]"] --> B
  B -- Sí --> C[/Elige el premio a sortear<br/>solo los que no tienen ganador/]
  C --> D[/Escanea el QR o digita el número<br/>de la boleta sacada de la urna/]
  D --> E{Validación}
  E -- Firma inválida --> E1["⛔ 'Boleta no válida: el código no corresponde a Tiqueo'<br/>(posible falsificación)"]
  E -- No existe o anulada --> E2["⛔ 'La boleta 000103 está ANULADA'"]
  E -- Copia superada --> E3["⛔ 'Esta es la copia 1; la válida es la copia 2'"]
  E -- De otro premio --> E4["↩ 'Esta boleta es del premio Celular: devuélvala a la urna'"]
  E1 & E2 & E3 & E4 --> F[Se registra en la auditoría<br/>para el acta] --> D
  E -- Válida --> G["✔ Tarjeta: 000101 · Juan Pérez · CC 1098765432<br/>Premio: Televisor 55&quot;<br/>[Confirmar ganador] [Cancelar]"]
  G -- Confirmar --> H[Ganador registrado]
  H --> I{¿Quedan premios<br/>sin ganador?}
  I -- Sí --> C
  I -- No --> J["Rifa → SORTEADA<br/>[Descargar acta PDF]"]
```

- Si se digita el número en lugar de escanear el QR, no se puede verificar la firma. El sistema lo advierte ("Verificación sin QR: confirme la boleta a la vista") y deja constancia en el acta.
- El acta PDF (RF-GAN-07) incluye: rifa, fecha, premios, ganadores, boletas devueltas a la urna o rechazadas (con el motivo), el usuario y la hora.

---

## F6 · Importar clientes desde Excel (ADM)

Asistente de cuatro pasos en una sola pantalla:

| Paso | Contenido |
|---|---|
| **1. Archivo** | Arrastrar o elegir un archivo `.xlsx`/`.xls` (máximo 10 MB). Si tiene varias hojas, se elige una. |
| **2. Columnas** | Tabla de "Columna del Excel → Campo de Tiqueo", propuesta automáticamente por los encabezados y recordada de la importación anterior. Cédula, nombres, apellidos y teléfono son obligatorios; la autorización de datos es opcional. |
| **3. Vista previa** | Contadores en forma de filtro: **Nuevas · Iguales · Con cambios · Duplicadas · Incompletas · Inválidas**. Cada fila muestra su motivo. En "Con cambios" se ve "Actual → Nuevo" campo por campo, con la opción de actualizar u omitir, y **[Actualizar todas]** / **[Omitir todas]**. Por defecto se **omiten**. |
| **4. Resultado** | "Se crearon 120, se actualizaron 8, se omitieron 15 y 3 tuvieron errores." **[Descargar filas con error (.xlsx)]** **[Ir a clientes]** |

Mientras no se confirme el paso 3, no se guarda nada. Si el análisis tiene más de 30 minutos, hay que volver a cargar el archivo.

---

## F7 · Ciclo de vida de una rifa (ADM)

```mermaid
stateDiagram-v2
  [*] --> BORRADOR : crear
  BORRADOR --> ACTIVA : activar (nombre, fecha y ≥1 premio)
  ACTIVA --> CERRADA : cerrar ("no se entregan más boletas")
  CERRADA --> ACTIVA : reabrir
  CERRADA --> SORTEADA : todos los premios con ganador
  BORRADOR --> CANCELADA
  ACTIVA --> CANCELADA
  CERRADA --> CANCELADA
  SORTEADA --> [*]
  CANCELADA --> [*]
```

- **Cancelar** una rifa que ya tiene boletas pide un motivo y una confirmación doble. Las boletas se conservan.
- **Editar** con boletas entregadas (D-24): el nombre, los premios y la fecha se pueden cambiar. Aviso: "Las boletas ya impresas no cambian; las reimpresiones usarán los datos nuevos".
- Un premio con boletas no tiene botón de eliminar (RN-RIF-04).

---

## F8 · Primer arranque, inicio de sesión y bloqueo

1. **Primer arranque** (todavía no hay usuarios): la pantalla "Bienvenido a Tiqueo · Cree el administrador" pide usuario, nombre y contraseña dos veces. Después se entra directamente a Configuración → General (nombre visible, logo y mensaje) y luego a crear la primera rifa.
2. **Login**: usuario y contraseña. Tras 5 intentos fallidos aparece "Usuario bloqueado por 5 minutos".
3. Si `debe_cambiar_password` está activo (por ejemplo, tras un restablecimiento), se obliga a cambiar la contraseña antes de seguir.
4. **Bloqueo por inactividad** a los 15 minutos: la pantalla se cubre con "Sesión bloqueada · [contraseña]" y, al desbloquear, el trabajo sigue donde estaba.
5. **Sesión vencida** (8 horas o reinicio del servicio): se vuelve al login y, después de entrar, se regresa a la pantalla en la que se estaba.

---

## F9 · Respaldos (ADM)

| Acción | Flujo |
|---|---|
| Automático | A la hora configurada, o al arrancar si el equipo estaba apagado a esa hora. Si falla, la barra superior muestra un aviso a ADM: "⚠ El último respaldo falló (ver detalle)". |
| Manual | Configuración → Respaldos → **[Respaldar ahora]**. |
| A USB | Se elige un respaldo → **[Copiar a USB]** → se elige la unidad detectada → "Copiado y verificado en E:\". |
| Restaurar | Se elige un respaldo → aviso en rojo: "Se reemplazarán **todos** los datos actuales por los del 18/12/2026 10:00" → se escribe la palabra RESTAURAR → se hace un respaldo previo automático → modo mantenimiento → todos vuelven a iniciar sesión con los usuarios del respaldo. |

---

## F10 · Verificar una boleta (OPE/ADM)

Se accede desde `/verificar` o con Ctrl+K → "Verificar boleta". Se escanea el QR y Tiqueo responde con uno de estos resultados:

- ✔ **Válida**: número, rifa, premio, cliente, copia vigente y estado.
- ⚠ **Copia superada**.
- ⛔ **Anulada**.
- ⛔ **Firma inválida**.

No modifica nada. Solo queda en la auditoría.

---

## F11 · Permitir el acceso desde un celular (ADM)

1. **Configuración → Acceso**, en el equipo principal: se enciende el interruptor y se confirma.
2. Tiqueo revisa la red. Si Windows la trata como pública o falta la regla de firewall, lo dice y muestra qué hacer.
3. En el celular se escanea el **código 1**, se acepta la advertencia, se descarga el certificado y se instala. Una sola vez por dispositivo.
4. Se escanea el **código 2** y se inicia sesión con el usuario de siempre.
5. Al apagar el interruptor, los demás dispositivos dejan de conectarse de inmediato.

| Situación | Mensaje |
|---|---|
| El equipo no tiene red | "Este equipo no está conectado a una red local. Conéctelo al Wi-Fi o al cable de red." |
| Puerto ocupado | "No se pudo abrir el puerto 8443. Puede que otro programa lo esté usando." |

---

## Decisiones de este documento (aprobadas como D-34)

1. **F1:** confirmación extra solo cuando falta la autorización de datos o la cantidad supera 20; en el caso normal, 3 pulsaciones de Enter.
2. **F2:** motivos predefinidos de reimpresión (Atasco, Borrosa, Cortada y Otro).
3. **F5:** **digitar el número sin QR** está permitido, con una advertencia y constancia en el acta.
4. **F6:** el análisis de la importación vence a los 30 minutos.
5. **F8:** tras crear el administrador, el asistente lleva a Configuración y luego a crear la primera rifa.
6. **F9:** la restauración exige escribir la palabra **RESTAURAR**.

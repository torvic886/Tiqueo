# Tiqueo · Mockups v1.1

| Campo | Valor |
|---|---|
| Documento | 06 · Mockups de pantallas |
| Fecha | 2026-12-19 |
| Estado | **v1 aprobada el 2026-12-19 (D-35).** La v1.1 añade el diseño responsivo (D-36). |
| Archivo | [mockups/tiqueo-mockups.html](../mockups/tiqueo-mockups.html) (se abre con doble clic; funciona sin internet) |
| Base | D-09 (interfaz híbrida) · [Flujos](05_FLUJOS.md) · [Requisitos](02_REQUISITOS.md) |

## Cómo revisarlo

- Navega con la **barra superior**: Generar, Historial, Rifas, Clientes, Reportes y ⚙ Configuración.
- En **Generar**, la barra inferior "Escenario" muestra los estados del flujo F1/F2: cliente existente, cliente nuevo, cliente inactivo, imprimiendo, "¿Salieron bien?" e impresora con error. Esa barra **solo existe en el mockup**.
- **Ctrl+K** abre la búsqueda universal. **F2** vuelve a Generar.
- Rifas → **Ir al sorteo** muestra el registro de ganadores. Clientes → **Importar Excel** muestra la vista previa de la importación.
- Todos los datos son **ficticios**.

## Pantallas incluidas

| # | Pantalla del brief | Dónde está | Flujo |
|---|---|---|---|
| 1 | Inicio / Dashboard | **Generar es el inicio** (D-09). Los indicadores están en Reportes. | F1 |
| 2 | Clientes | Clientes | — |
| 3 | Importación Excel | Clientes → Importar Excel (paso 3, vista previa) | F6 |
| 4 | Rifas y premios | Rifas, más Sorteo | F5, F7 |
| 5 | Generar boletas | Generar, con 6 escenarios | F1, F2 |
| 6 | Historial | Historial: boletas, entregas y cola de impresión | F3, F4 |
| 7 | Reportes | Reportes | — |
| 8 | Configuración | Configuración → Boleta (con vista previa del ticket de 80 mm), impresora y respaldos | F9 |

## Decisiones visuales que se proponen

1. **Paleta:** azul noche `#0F1B33` en la barra superior y los textos; fondo `#F4F6FA`; superficies blancas. Un solo color de acción, el azul `#2F6FED`. Estados en verde (impresa), ámbar (en curso o pendiente) y rojo (fallida).
2. **Tipografía:** Inter, incluida en la aplicación. Los números de boleta y las horas usan una fuente monoespaciada, para que se lean y alineen bien.
3. **Generar en dos columnas:** a la izquierda la operación (cédula grande, tarjeta del cliente, premio con las teclas 1, 2 y 3, cantidad y botón F9); a la derecha el seguimiento (números asignados, impresión en vivo y últimas entregas).
4. **Selector de premio como tarjetas** con atajos numéricos, en lugar de una lista desplegable: es más rápido y evita errores.
5. **Boleta:** logo, nombre visible, rifa, premio, fecha del sorteo, número grande, participante, cédula, fecha de entrega, autorización, QR y agradecimiento.
6. **Sin menú lateral**, con 5 destinos más ⚙ y la rifa activa siempre visible.

## v1.1 · Responsivo (D-36)

| Ancho | Navegación | Cambios |
|---|---|---|
| ≥ 1180 px (PC) | Barra superior completa | Generar en dos columnas |
| 960–1180 px | Barra superior; la búsqueda queda como icono | Generar en una columna; las tablas se desplazan horizontalmente |
| < 960 px (tablet vertical) | **Barra inferior** con 5 destinos (sin menú lateral) | Una columna |
| < 640 px (celular) | Barra inferior; arriba quedan la rifa activa, la búsqueda, la impresora y el usuario | Cédula y premios a todo el ancho, botones 1·2·5·10 táctiles y sin atajos de teclado visibles. En Sorteo aparece el botón **"Usar la cámara"** |

**Comprobación (F12):** las 16 pantallas se midieron en el navegador a 360, 768 y 1366 px, sin desbordes. A 360 px, con pantalla táctil, los botones y enlaces miden al menos 44 px de alto; en las listas se toca la fila completa. Historial y Usuarios pasan a fichas en tablet vertical. Falta comprobarlo en un celular y una tablet reales (D-02).

## Pantallas aún sin dibujar

Ficha de cliente, edición de rifa, usuarios, auditoría, login y los pasos 1, 2 y 4 de la importación. Se dibujarán al llegar a cada módulo.

# Tiqueo · Manual breve

Para quien atiende el mostrador y para el administrador. Tiqueo se abre en el navegador, desde el acceso directo **Tiqueo**.

---

## 1. Para quien atiende

### Entregar boletas

1. Compruebe arriba a la izquierda que esté elegida la **rifa correcta**.
2. Escriba la **cédula** y pulse **Enter**.
   - Si el cliente es nuevo, complete sus datos y marque que autorizó el tratamiento de datos.
   - Si está inactivo, Tiqueo pregunta si desea activarlo.
3. Elija el **premio** y escriba la **cantidad**.
4. Pulse **Enter**. Las boletas se numeran solas y salen por la impresora.
5. Mire las boletas y responda **¿Salieron bien?** Si todas salieron, pulse **Enter**.
6. Ponga las boletas en la urna.

| Tecla | Qué hace |
|---|---|
| F2 | Va a la cédula |
| F9 | Genera las boletas |
| 1 a 9 | Elige el premio |
| Alt + R | Reintenta las fallidas o abre Reimprimir |
| Esc | Cancela |
| Ctrl + K | Busca un cliente, una boleta o una pantalla |

### Si algo sale mal con una boleta

| Qué pasó | Qué hacer |
|---|---|
| Dice **Falló** y el papel **no** salió | Resuelva el problema y pulse **Reintentar** |
| Dice **Falló**, pero el papel **sí** salió | Pulse **Sí salió**. No la reintente: habría dos iguales en la urna |
| Salió borrosa, cortada o atascada | Pulse **Reimprimir**, elija el motivo y **retire la dañada**. La nueva tiene el mismo número |
| Dice **En cola** | Espere. Sale sola cuando la impresora esté lista |

**El número de una boleta nunca cambia**, aunque falle o se reimprima.

### Al terminar

Cierre la sesión desde el círculo con sus iniciales, arriba a la derecha.

---

## 2. Para el administrador

### Preparar una rifa

1. En **Rifas**, cree la rifa con su nombre y la fecha del sorteo.
2. Agregue los **premios**. Si quiere, póngales una imagen (solo se ve en pantalla) y ordénelos con las flechas.
3. Pulse **Activar**. Desde ese momento se pueden entregar boletas.

La ficha de la rifa muestra las boletas entregadas y anuladas, los participantes y las boletas de cada premio.

### Hacer el sorteo

1. Abra la rifa y pulse **Cerrar rifa**: ya no se entregan más boletas.
2. Pulse **Ir al sorteo** y elija el premio.
3. Saque una boleta de la urna y **escanee su QR**, o escriba el número.
4. Tiqueo revisa la boleta:
   - Si es de otro premio, **devuélvala a la urna** y saque otra.
   - Si está anulada, fue reemplazada o es falsa, no vale: apártela y saque otra.
5. Compruebe los datos y confirme el ganador. **No se puede cambiar después.**
6. Repita con cada premio y descargue el **acta en PDF**.

### Anular una boleta

En **Historial**, abra la boleta, pulse **Anular boleta** y escriba el motivo. No se puede deshacer y el número no se vuelve a usar. **Retire el papel de la urna.**

### Usuarios

En **Configuración → Usuarios** puede crear operadores, desactivarlos y restablecer contraseñas. La contraseña temporal vence a los 30 minutos y sirve para un solo ingreso.

### Importar clientes desde Excel

1. Entre a **Clientes → Importar Excel** y elija el archivo. Sirve con tres columnas: nombre, cédula y celular.
2. Compruebe que cada dato tenga su columna y pulse **Revisar filas**.
3. Revise la lista. Si el nombre viene en una sola columna, mire que los nombres y los apellidos hayan quedado bien separados. Si alguno quedó mal, impórtelo y corríjalo después en la ficha del cliente.
4. Pulse **Importar**. Los clientes que ya existen no cambian, a menos que usted lo elija.

### Respaldos: lo más importante

Tiqueo hace un respaldo cada día, pero queda **en el mismo equipo**. Si el disco se daña, se pierde con lo demás.

**Una vez por semana**, y siempre antes de un sorteo:

1. Conecte una memoria USB.
2. En **Configuración → Respaldos**, pulse **Copiar a USB** en el más reciente.
3. Espere el aviso **Copiado y comprobado** y guarde la memoria en otro lugar.

La memoria contiene los datos de sus clientes: guárdela bajo llave.

---

## 3. Cuando algo no funciona

| Qué ve | Qué hacer |
|---|---|
| La página no abre | Espere un minuto si acaba de encender el equipo. Si sigue igual, reinícielo |
| **Sin conexión** junto a la impresora | Espere 15 segundos. Si sigue igual, reinicie el equipo. Las boletas en cola no se pierden |
| **Revisar impresora** | Pulse el aviso para ver el problema: papel, tapa, cable o encendido |
| Nada sale y no hay avisos | En **Configuración → Impresora**, pulse **Imprimir una prueba** |
| Olvidó la contraseña | El administrador la restablece en Configuración → Usuarios |
| Aviso rojo de respaldo | Vaya a **Configuración → Respaldos**, lea la causa y pulse **Respaldar ahora** |
| El celular no conecta | Siga los pasos de **Configuración → Acceso** |

### Recuperar los datos

**Úselo solo si se perdieron o dañaron datos.** Todo lo registrado después del respaldo desaparece.

1. En **Configuración → Respaldos**, elija el respaldo y pulse **Restaurar**.
2. Escriba **RESTAURAR** para confirmar. Antes, Tiqueo guarda una copia de los datos actuales.
3. Inicie sesión de nuevo, con el usuario y la contraseña que había en ese respaldo.
4. **Revise los números:** si entregó boletas después del respaldo, Tiqueo ya no las conoce y volvería a usar esos números. Cuente las boletas de la urna antes de seguir entregando.

### Cambiar de impresora

1. Instálela en Windows **para todos los usuarios** del equipo.
2. En **Configuración → Impresora**, elíjala e imprima una prueba.
3. Revise las tildes, el corte y que el QR se lea.

Sirven las térmicas de **80 mm compatibles con ESC/POS** y con corte automático.

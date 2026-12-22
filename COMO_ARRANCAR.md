# Cómo arrancar Tiqueo (desarrollo)

Manual paso a paso para encender Tiqueo en este equipo, usarlo y apagarlo.

Tiqueo tiene **tres partes** y las tres deben estar encendidas:

| Parte | Qué es | Dirección |
|---|---|---|
| Base de datos | PostgreSQL en Docker | `localhost:5433` |
| Backend | Spring Boot (Java 21) | `localhost:8090` |
| Frontend | Angular (las pantallas) | **http://localhost:4200** ← la que abres en el navegador |

---

## 0. Antes de empezar (solo la primera vez, o si cambió el proyecto)

1. Abre una terminal de PowerShell en la carpeta del proyecto:
   ```powershell
   cd C:\Users\THINKPAD\Documents\worskspace_sb\Tiqueo
   ```
2. Instala las dependencias del frontend. Repítelo si alguien agregó paquetes, o si el frontend dice que falta algo:
   ```powershell
   npm --prefix frontend install
   ```

---

## 1. Encender Docker Desktop

Abre **Docker Desktop** desde el menú Inicio y espera a que abajo a la izquierda diga **"Engine running"**, en verde.

---

## 2. Encender la base de datos

En una terminal, dentro de la carpeta `Tiqueo`:

```powershell
docker compose -f deploy-dev/compose.yml up -d
```

- La base arranca en segundo plano, así que puedes seguir usando la misma terminal.
- Para comprobar que está bien, ejecuta `docker ps`. Debe aparecer `tiqueo-dev-db-1` con el estado **(healthy)**.

---

## 3. Encender el backend

Abre una **terminal nueva** (la llamaremos terminal 2), ve a la carpeta `Tiqueo` y ejecuta:

```powershell
cd C:\Users\THINKPAD\Documents\worskspace_sb\Tiqueo
.\mvnw.cmd -pl backend spring-boot:run
```

- Está listo cuando aparece **`Started TiqueoApplication`**.
- **No cierres esta terminal**: si la cierras, el backend se apaga.
- **Alternativa en STS:** clic derecho en `backend` → *Run As → Spring Boot App*.

---

## 4. Encender el frontend

Abre **otra terminal nueva** (terminal 3) y ejecuta:

```powershell
cd C:\Users\THINKPAD\Documents\worskspace_sb\Tiqueo
npm --prefix frontend start
```

- Está listo cuando aparece **`Local: http://localhost:4200/`**. La primera vez tarda unos 30 segundos.
- **No cierres esta terminal**: si la cierras, el frontend se apaga.

---

## 5. Entrar a Tiqueo

1. Abre **http://localhost:4200** en el navegador.
2. Usuario: **`admin`**.
3. Contraseña: está en `deploy-dev\credenciales-dev.local.md`. Ese archivo no se sube a GitHub.

---

## Abrir Tiqueo desde un celular (opcional)

El celular no usa el puerto 4200: entra por el backend, que muestra las pantallas ya compiladas.

1. Compila las pantallas. Repítelo cada vez que cambien:
   ```powershell
   npm --prefix frontend run build
   ```
2. En Tiqueo, entra como administrador a **Configuración → Acceso** y enciende el interruptor. Hazlo solo en una red de confianza. Si Windows pregunta por el firewall, marca **solo redes privadas**.
3. Sigue los pasos de esa pantalla: certificado, dirección y, si no conecta, red y firewall.
4. Al terminar, apaga el interruptor.

---

## Imprimir sin impresora: el agente simulado (opcional)

Sin el agente, las boletas quedan "En cola". En modo simulación, cada una se guarda como imagen en `deploy-dev\agente\boletas`.

1. Con el backend encendido, abre otra terminal (terminal 4). Compila el agente, solo la primera vez o si cambió:
   ```powershell
   .\mvnw.cmd -pl agente package
   ```
2. Enciéndelo:
   ```powershell
   java -jar agente/target/tiqueo-agente.jar --config deploy-dev/agente.properties --simular deploy-dev/agente/boletas
   ```
3. La barra superior de Tiqueo debe decir **"Simulación"**. Para apagarlo, pulsa **`Ctrl + C`**.

Necesita Java 21: compruébalo con `java -version`.

---

## 6. Apagar todo

1. En la terminal 3 (frontend), pulsa **`Ctrl + C`**.
2. En la terminal 2 (backend), pulsa **`Ctrl + C`**. Si lo arrancaste desde STS, usa el botón rojo ■ de la consola.
3. Apaga la base de datos:
   ```powershell
   docker compose -f deploy-dev/compose.yml down
   ```
   **Los datos no se pierden**: quedan guardados en `deploy-dev\datos` y vuelven a estar disponibles la próxima vez.

---

## Problemas frecuentes

| Qué ves | Causa | Qué hacer |
|---|---|---|
| `ERR_CONNECTION_REFUSED` en el navegador | El frontend no está encendido | Haz el paso 4 y espera a ver `Local: http://localhost:4200/` |
| La página carga, pero el inicio de sesión da error o "Error inesperado" | El backend no está encendido o se reinició | Haz el paso 3. Si el backend se reinició, vuelve a iniciar sesión |
| `docker: error during connect` o `cannot find the file specified` | Docker Desktop está apagado | Haz el paso 1 |
| `Port 4200 is already in use` o `Port 8090 ... in use` | Ya hay otra copia corriendo (otra terminal, STS o una sesión de Claude) | Abre directamente http://localhost:4200, o cierra la otra copia |
| `'ng' no se reconoce` o `Cannot find module` | Faltan las dependencias del frontend | Haz el paso 0.2 |
| El backend falla con `Connection refused` hacia la base de datos | La base de datos no está encendida | Haz el paso 2 y comprueba con `docker ps` |
| Error de Java, por ejemplo `toolchain` o `release 21` | Falta el JDK 21 o no está en `~/.m2/toolchains.xml` | Revisa que exista `C:\Program Files\Eclipse Adoptium\jdk-21...` |

**No ejecutes `mvnw clean` con STS abierto**: los dos comparten la carpeta `target/` y se estorban.

---

## Resumen rápido

```powershell
# 1. Docker Desktop abierto ("Engine running")
cd C:\Users\THINKPAD\Documents\worskspace_sb\Tiqueo
docker compose -f deploy-dev/compose.yml up -d     # base de datos
.\mvnw.cmd -pl backend spring-boot:run             # terminal 2: backend
npm --prefix frontend start                        # terminal 3: frontend
# Navegador: http://localhost:4200  · usuario admin
```

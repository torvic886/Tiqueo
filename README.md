# Tiqueo

Rifas promocionales gratuitas: clientes, boletas numeradas, impresión térmica y sorteo. El diseño completo está en [documentacion/](documentacion/README.md).

## Estructura

| Carpeta | Qué es |
|---|---|
| `backend/` | Spring Boot 4.2 · Java 21. Paquete base `com.tiqueo`, un paquete por módulo (`api`, `dominio`, `infra`). |
| `agente/` | Agente de impresión ESC/POS (fase F6). |
| `frontend/` | Angular 21 · PrimeNG 21 · Tailwind 4. `core/` (sesión, HTTP, estructura), `features/` (pantallas), `shared/`. |
| `deploy-dev/` | PostgreSQL 17 en Docker para desarrollo. |
| `documentacion/`, `mockups/` | Diseño aprobado. |

## Desarrollo

Requisitos: JDK 21 registrado en `~/.m2/toolchains.xml`, Node 24, npm 11.21.3 o superior y Docker.

Para instalar las dependencias del frontend: `npm --prefix frontend install` (con npm 11.21.3 o superior; con la 11.3.0 falla) o `cd frontend; npx npm@11.21.3 install`.

```powershell
docker compose -f deploy-dev/compose.yml up -d
.\mvnw.cmd -pl backend spring-boot:run
npm --prefix frontend start
```

Abrir http://localhost:4200. El backend de desarrollo escucha en el puerto 8090.

Pruebas: `.\mvnw.cmd verify` (usa Testcontainers, necesita Docker) y `npm --prefix frontend test`.

No ejecutar `mvnw clean` con STS abierto: comparten la carpeta `target/`.

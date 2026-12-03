# Microservicios (Spring Boot 3.3 · Spring Cloud 2023.0 · Java 17 · Maven)

```
App Android ──► api-gateway :8080 ──┬─► lb://usuarios-service   (8081)  cuentas y perfil
                     │              ├─► lb://contenido-service  (8082)  puntos y cápsulas
                     │              └─► lb://progreso-service   (8083)  progreso, puntajes y ranking
                     │                        │  └─ pide a contenido cuánto vale cada cápsula
                     │                        └──── y a usuarios los nombres para el ranking
                     └──── todos se registran en ──► eureka-server :8761
```

| Servicio | Puerto | Base de datos | Responsabilidad |
| ----- | ----- | ----- | ----- |
| `eureka-server` | 8761 | — | Registro de servicios (Netflix Eureka). Panel: `http://localhost:8761` |
| `api-gateway` | 8080 | — | Punto de entrada único (Spring Cloud Gateway). Busca cada servicio en Eureka y le reenvía la petición |
| `usuarios-service` | 8081 | `usuarios` (H2 archivo / MySQL `usuarios_db`) | Registro, login y perfil |
| `contenido-service` | 8082 | `contenido` (H2 archivo / MySQL `contenido_db`) | CRUD de puntos turísticos y cápsulas QR |
| `progreso-service` | 8083 | `progreso` (H2 archivo / MySQL `progreso_db`) | Cápsulas completadas, puntajes (cápsulas + bono de selfie) y ranking |

**La app Android solo conoce al gateway** (`http://10.0.2.2:8080/api/` desde el emulador). El gateway no tiene las direcciones de los servicios escritas: las pide a Eureka por nombre (`lb://usuarios-service`, etc.) y reparte entre las instancias registradas.

**Comunicación entre servicios:** `progreso-service` también usa Eureka para llamar a los otros dos por nombre (`RestClient` con `@LoadBalanced`):
- a `contenido-service` (`GET /api/capsulas/{id}`) para saber **cuántos puntos vale la cápsula**: el servidor decide, no la app;
- a `usuarios-service` (`GET /api/usuarios`, `GET /api/usuarios/{id}`) para validar al usuario y poner los nombres en el ranking.

Si uno de ellos no responde, `progreso-service` contesta **503** (la app lo trata como "sin conexión").

## Rutas del gateway

| Ruta que recibe el gateway | Se envía a |
| ----- | ----- |
| `/api/usuarios/{id}/progreso/**`, `/api/ranking` | `progreso-service` (ruta con prioridad: se evalúa primero) |
| `/api/usuarios/**`, `/api/auth/**` | `usuarios-service` |
| `/api/puntos/**`, `/api/capsulas/**` | `contenido-service` |

Las rutas se reenvían tal cual (sin reescribir el path), así que la app usa las mismas URLs de siempre. Si el servicio de destino no está registrado o está caído, el gateway responde **503**. Configuración en `api-gateway/src/main/resources/application.yml`.

## Cómo ejecutarlos
Requisitos: JDK 17+ y Maven (o el Maven de IntelliJ). En cinco terminales, **en este orden**:
```
cd microservicios/eureka-server     && mvn spring-boot:run
cd microservicios/usuarios-service  && mvn spring-boot:run
cd microservicios/contenido-service && mvn spring-boot:run
cd microservicios/progreso-service  && mvn spring-boot:run
cd microservicios/api-gateway       && mvn spring-boot:run
```
- Comprobar: `http://localhost:8761` muestra los 4 servicios en `UP`, y `http://localhost:8080/api/ranking` responde. Si el gateway da 503, espera ~20 s a que se registren.
- Por defecto usuarios, contenido y progreso usan **H2 en archivo** (carpeta `data/`), sin instalar nada. Consola: `http://localhost:8081/h2-console` (8082 y 8083 para los otros).
- Con **MySQL**: `docker compose up -d` y luego `mvn spring-boot:run -Dspring-boot.run.arguments=--spring.profiles.active=mysql` en usuarios, contenido y progreso.
- Pruebas: `mvn test` en `usuarios-service`, `contenido-service`, `progreso-service` y `api-gateway`.
- Variable `EUREKA_URL`: dirección de Eureka para los clientes (por defecto `http://localhost:8761/eureka`; en Docker `http://eureka:8761/eureka`).

> **Bases creadas antes de progreso-service:** al arrancar, `usuarios-service` borra solo la columna `puntaje` y la tabla `progreso` antiguas de su base (ver `DatosIniciales`). Los puntajes antiguos no se copian a `progreso-service`: todos parten en 0 (los datos son sintéticos).

## Endpoints — usuarios-service (vía gateway: `http://localhost:8080/api`)
| Método | Ruta | Descripción | Respuestas |
| ----- | ----- | ----- | ----- |
| POST | `/usuarios` | Registrar jugador | 201, 400, 409 (alias repetido) |
| POST | `/auth/login` | Iniciar sesión | 200, 401 |
| GET | `/usuarios` · `/usuarios/{id}` | Listar / obtener (sin clave ni puntaje) | 200, 404 |
| PUT | `/usuarios/{id}` | Editar nombre, correo, teléfono | 200, 400, 404 |
| PUT | `/usuarios/{id}/clave` | Cambiar contraseña `{"claveActual","claveNueva"}` | 204, 401, 404 |
| DELETE | `/usuarios/{id}` | Eliminar usuario (desaparece también del ranking) | 204, 404 |

## Endpoints — progreso-service (vía gateway: `http://localhost:8080/api`)
| Método | Ruta | Descripción | Respuestas |
| ----- | ----- | ----- | ----- |
| POST | `/usuarios/{id}/progreso/{capsulaId}` | Completar cápsula. Los puntos los da contenido-service (el cuerpo `{"puntos":n}` que manda la app se ignora). Idempotente | 200, 404 (usuario o cápsula), 503 |
| POST | `/usuarios/{id}/progreso/{capsulaId}/selfie` | Bono de +100 por la selfie validada, una sola vez por cápsula | 200, 404 (cápsula no completada) |
| GET | `/usuarios/{id}/progreso` | Ids de cápsulas completadas | 200, 404, 503 |
| GET | `/ranking` | Usuarios por puntaje (mayor primero) | 200, 503 |

Respuesta de completar/selfie: `{"usuarioId":3,"capsulaId":1,"nuevo":true,"puntajeTotal":125}` (`nuevo` = si sumó puntos esta vez).

## Endpoints — contenido-service (vía gateway: `http://localhost:8080/api`)
| Método | Ruta | Descripción |
| ----- | ----- | ----- |
| GET / POST | `/puntos` | Listar / crear punto |
| GET / PUT / DELETE | `/puntos/{id}` | Obtener / editar / borrar (borra sus cápsulas) |
| GET | `/puntos/{id}/capsulas` | Cápsulas de un punto |
| GET / POST | `/capsulas` | Listar / crear cápsula (QR único → 409 si se repite) |
| GET / PUT / DELETE | `/capsulas/{id}` | Obtener / editar / borrar |
| GET | `/capsulas/qr/{codigo}` | Buscar cápsula por código QR |

Los errores de los servicios devuelven `{"estado":404,"mensaje":"..."}`. Las claves se guardan con BCrypt y nunca se devuelven.
Cuentas sintéticas creadas al iniciar: `Admin/123`, `GenCont/123`, `demo/demo1234`.

## Docker

- Solo MySQL: `docker compose up -d` y arrancar los servicios con Maven (usuarios, contenido y progreso con `--spring.profiles.active=mysql`).
- Todo en contenedores: `docker compose --profile completo up -d --build` (MySQL + Eureka 8761 + usuarios + contenido + progreso + gateway 8080). En este modo los tres servicios de negocio **no publican puertos**: solo se llega a ellos por el gateway.
- Ver registros: `docker compose logs -f eureka gateway usuarios contenido progreso` · Apagar: `docker compose --profile completo down` (con `-v` borra también los datos).
- Guía completa: `docs/PASO_A_PASO_DOCKER.md`.

# Paso a paso: comprobar los microservicios con Docker

Docker es la forma **recomendada** de levantar el backend completo: con un solo comando arrancan MySQL, Eureka, los tres microservicios y el API Gateway. (También se puede con Maven, en 5 terminales: ver `PASO_A_PASO_EJECUCION.md`.)

## Arquitectura que se levanta
```
App Android ──► api-gateway :8080 ──┬─► usuarios-service   (registrado en Eureka)
                     │              ├─► contenido-service  (registrado en Eureka)
                     │              └─► progreso-service   (registrado en Eureka; llama a contenido y usuarios)
                     └──── todos se registran en ──► eureka-server :8761
```
- **Eureka** (`http://localhost:8761`): registro de servicios. Cada microservicio se anota ahí con su nombre.
- **API Gateway** (`http://localhost:8080`): única puerta de entrada. Recibe `/api/...` y lo reenvía al servicio que corresponde, buscándolo en Eureka (`lb://usuarios-service`, `lb://contenido-service`).
- `usuarios`, `contenido` y `progreso` **no publican puertos** en el PC: solo se llega a ellos a través del gateway.

## Qué hay y qué no hay (importante)
- `docker compose up -d` (sin nada más) levanta **solo MySQL**. Si ves solo `aprendoia-mysql`, es lo esperado con ese comando.
- Para levantar todo hay que usar el **perfil `completo`** (paso 2). La carpeta `microservicios/` debe tener `eureka-server/`, `api-gateway/`, `usuarios-service/` y `contenido-service/`, cada una con su `Dockerfile`.

## 0. Requisitos
- Docker Desktop instalado y **abierto** (abajo a la izquierda debe decir *Engine running*).
- Libres los puertos **3306, 8080 y 8761**. Cierra los servicios de Maven (Ctrl+C) y cualquier MySQL local.
- Una terminal abierta **dentro de la carpeta `microservicios/`** (donde está `docker-compose.yml`). Comprobar: `dir` (Windows) o `ls` (Mac/Linux) debe mostrar `docker-compose.yml`, `eureka-server`, `api-gateway`, `usuarios-service` y `contenido-service`.

## 1. (Si ya levantaste solo MySQL) no hace falta borrar nada
Compose reutiliza `aprendoia-mysql` y agrega los otros cinco.

## 2. Levantar todo
```
docker compose --profile completo up -d --build
```
- La primera vez tarda **varios minutos** (descarga imágenes y compila 5 proyectos con Maven dentro de Docker). Es normal que parezca detenido.
- Termina con seis líneas tipo `Container ... Started` (MySQL en `Healthy`).
- Si falla compilando, copia el error completo (las últimas ~30 líneas).

## 3. Verificar que estén los 6 contenedores
```
docker compose ps
```
Deben verse *running*: `aprendoia-mysql` (healthy), `aprendoia-eureka` (0.0.0.0:8761->8761), `aprendoia-gateway` (0.0.0.0:8080->8080), `aprendoia-usuarios`, `aprendoia-contenido` y `aprendoia-progreso` (estos tres sin puertos publicados: es lo correcto).
En Docker Desktop: pestaña *Containers* → flecha `>` del grupo **microservicios** para expandirlo.
📸 `docker_ps.png`

## 4. Ver el registro en Eureka
Abre **http://localhost:8761**. En *Instances currently registered with Eureka* deben aparecer **API-GATEWAY**, **USUARIOS-SERVICE**, **CONTENIDO-SERVICE** y **PROGRESO-SERVICE**, cada uno con estado `UP`.
Si falta alguno, espera ~20 segundos y recarga (los servicios se registran apenas terminan de arrancar).
📸 `eureka_panel.png`

Logs de arranque, si algo falla:
```
docker compose logs eureka gateway usuarios contenido progreso
```

## 5. Probar los endpoints a través del gateway (navegador)
Todo entra por el puerto **8080**:

| Prueba | Dirección | Debe mostrar | Servicio que responde |
| ----- | ----- | ----- | ----- |
| Ranking | http://localhost:8080/api/ranking | JSON con Admin, GenCont y demo (con `puntaje`) | progreso (+ nombres de usuarios) |
| Usuarios | http://localhost:8080/api/usuarios | Lista de usuarios | usuarios |
| Puntos | http://localhost:8080/api/puntos | 7 puntos turísticos | contenido |
| Cápsulas | http://localhost:8080/api/capsulas | 7 cápsulas (AIJS-001…007) | contenido |
| Cápsula por QR | http://localhost:8080/api/capsulas/qr/AIJS-001 | 1 cápsula | contenido |

📸 `gateway_endpoints.png`

## 6. Probar un login y una escritura (PowerShell)
Login:
```
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/auth/login -ContentType "application/json" -Body '{"nombreUsuario":"demo","clave":"demo1234"}'
```
Debe devolver los datos de `demo`. Con una clave incorrecta debe dar error 401.

Crear un punto y comprobarlo:
```
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/puntos -ContentType "application/json" -Body '{"nombre":"Punto de prueba","descripcion":"Creado desde PowerShell","latitud":-33.44,"longitud":-70.65,"altitud":540}'
```
Luego abre http://localhost:8080/api/puntos: debe aparecer (8 puntos). Bórralo con `Invoke-RestMethod -Method Delete -Uri http://localhost:8080/api/puntos/ID` (usa el `id` que devolvió).
En Mac/Linux usa `curl -X POST ... -H "Content-Type: application/json" -d '{...}'`.

## 6b. Probar progreso-service y la comunicación entre servicios (PowerShell)
La app manda los puntos de la cápsula, pero el servidor **los ignora** y le pregunta a contenido-service cuánto vale (`AIJS-001` vale 10):
```
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/usuarios/3/progreso/1 -ContentType "application/json" -Body '{"puntos":1000}'
```
Debe devolver `nuevo: True` y `puntajeTotal: 10` (no 1000). Repetirlo devuelve `nuevo: False` (no suma dos veces).

Bono de la selfie (+100, una sola vez):
```
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/usuarios/3/progreso/1/selfie
```
Debe devolver `puntajeTotal: 110`. Luego http://localhost:8080/api/ranking muestra a `demo` primero, con 110 puntos (los nombres los entrega usuarios-service).
📸 `progreso_ranking.png`

## 7. Probar que el gateway depende de Eureka (opcional, buena evidencia)
```
docker compose stop contenido
```
- http://localhost:8080/api/puntos responde **503** de inmediato (el gateway no tiene a quién enviarlo), mientras http://localhost:8080/api/ranking sigue funcionando.
- En http://localhost:8761, `CONTENIDO-SERVICE` desaparece del registro en unos 30–40 segundos.
- Completar una cápsula nueva (`POST /api/usuarios/3/progreso/2`) también responde **503**: progreso-service no puede preguntar cuánto vale. Una cápsula ya completada sigue respondiendo 200.
- `docker compose start contenido` → vuelve a registrarse y `/api/puntos` responde de nuevo.

## 8. Confirmar que los datos están en MySQL
```
docker exec -it aprendoia-mysql mysql -uroot -proot -e "SHOW DATABASES;"
docker exec -it aprendoia-mysql mysql -uroot -proot -e "SELECT id, nombre_usuario, puntaje FROM usuarios_db.usuarios;"
docker exec -it aprendoia-mysql mysql -uroot -proot -e "SELECT id, codigo_qr, titulo FROM contenido_db.capsulas;"
```
Deben existir `usuarios_db` y `contenido_db` con datos. 📸 `docker_mysql.png`

Persistencia: `docker compose --profile completo restart` y repite el paso 5: los datos siguen.

## 9. Probar con la app
- Teléfono por USB (configuración por defecto): `adb reverse tcp:8080 tcp:8080`; `gradle.properties` ya trae `urlApi=http://localhost:8080/api/`.
- Emulador: comentar la línea `urlApi=...` de `gradle.properties` y hacer *Gradle Sync* (usa `http://10.0.2.2:8080/api/`, el gateway).
- Teléfono por Wi-Fi: `./gradlew assembleDebug -PurlApi=http://IP_DEL_PC:8080/api/` (abrir el puerto 8080 en el firewall).
- En la app, entra con `Admin/123`, crea un punto y revisa http://localhost:8080/api/puntos.

## 10. Apagar
- Detener y quitar contenedores (conserva los datos): `docker compose --profile completo down`
- Borrar también la base: `docker compose --profile completo down -v`
- Después de cambiar código de un servicio: `docker compose --profile completo up -d --build`

## Problemas frecuentes
| Síntoma | Causa / solución |
| ----- | ----- |
| Solo aparece `aprendoia-mysql` | Se usó `docker compose up -d` sin `--profile completo` |
| `no configuration file provided` / `no such service` | La terminal no está en `microservicios/` |
| `Cannot connect to the Docker daemon` | Abrir Docker Desktop y esperar a *Engine running* |
| `port is already allocated` | Hay otra cosa en 3306/8080/8761: cerrar Maven/MySQL local, o cambiar el puerto de la izquierda (ej. `"8090:8080"`) |
| El gateway responde **503** | El servicio aún no aparece en Eureka (espera ~20 s y recarga http://localhost:8761) o está caído: `docker compose logs usuarios` / `contenido` |
| El gateway responde **404** | La ruta no existe en el gateway: revisar que empiece con `/api/usuarios`, `/api/auth`, `/api/ranking`, `/api/puntos` o `/api/capsulas` |
| Un servicio se reinicia (*Restarting*) | `docker compose logs usuarios`; suele ser MySQL aún iniciando: espera 30 s |
| Build falla descargando dependencias | Revisar internet; reintentar con `docker compose --profile completo build --no-cache` |
| `Public Key Retrieval is not allowed` | Falta `allowPublicKeyRetrieval=true` en la URL MySQL de `application.yml` (ya viene incluido) |
| La app no conecta | Probar primero el paso 5 en el navegador del PC; en teléfono real usar la IP del PC y abrir el puerto 8080 en el firewall |

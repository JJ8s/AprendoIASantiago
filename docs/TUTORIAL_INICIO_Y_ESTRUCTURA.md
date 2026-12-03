# Tutorial: iniciar el proyecto (demo con celular por USB) y cómo está armado

## Parte 1 — Paso a paso para iniciarlo

### 0. Requisitos
- **Android Studio** reciente (compatible con AGP 9.4.1 y Gradle 9.6).
- **Docker Desktop** abierto (*Engine running*). Alternativa sin Docker: JDK 17+ y Maven.
- **Celular Android 7+** con cable USB que transmita datos (no solo carga), y con internet propio (wifi o datos) para el mapa y el clima.

### 1. Levantar el backend (siempre primero)
En una terminal, desde la carpeta del proyecto:
```
cd microservicios
docker compose --profile completo up -d --build
docker compose ps
```
- La primera vez tarda varios minutos (compila los 5 proyectos dentro de Docker).
- `docker compose ps` debe mostrar **6 contenedores**: `aprendoia-mysql`, `aprendoia-eureka`, `aprendoia-usuarios`, `aprendoia-contenido`, `aprendoia-progreso`, `aprendoia-gateway`.

Espera ~20 segundos y comprueba en el navegador del PC:
| Dirección | Debe mostrar |
| ----- | ----- |
| `http://localhost:8761` | Panel de Eureka con `API-GATEWAY`, `USUARIOS-SERVICE`, `CONTENIDO-SERVICE` y `PROGRESO-SERVICE` en `UP` |
| `http://localhost:8080/api/ranking` | JSON con Admin, GenCont y demo |
| `http://localhost:8080/api/puntos` | JSON con 7 puntos turísticos |

Si el gateway responde **503**, los servicios aún no se registran en Eureka: espera y recarga.

<details><summary>Alternativa sin Docker (Maven, 5 terminales, en este orden)</summary>

```
cd microservicios/eureka-server     && mvn spring-boot:run
cd microservicios/usuarios-service  && mvn spring-boot:run
cd microservicios/contenido-service && mvn spring-boot:run
cd microservicios/progreso-service  && mvn spring-boot:run
cd microservicios/api-gateway       && mvn spring-boot:run
```
Usan H2 (base en archivo) y no necesitan MySQL.
</details>

### 2. Abrir la app en Android Studio
1. *File > Open* → seleccionar la carpeta **raíz** del proyecto (`AprendoIASantiago-main`, la que tiene `settings.gradle.kts`), **no** la carpeta `app/`.
2. Esperar el **Gradle Sync** (abajo a la derecha). La primera vez descarga Gradle 9.6, un JDK y las librerías: necesita internet y unos minutos. Si pregunta por descargar un JDK, aceptar.
3. Si el Sync falla, copiar el error completo de la pestaña *Build*.

### 3. Preparar el celular
1. *Ajustes > Acerca del teléfono* → tocar **7 veces** *Número de compilación* → se activan las *Opciones de desarrollador*.
2. *Opciones de desarrollador* → activar **Depuración USB** (en Xiaomi también *Instalar vía USB*).
3. Conectar el cable y aceptar en el celular **¿Permitir depuración USB?** (marcar "permitir siempre").

### 4. Crear el túnel USB hacia el gateway
En la pestaña **Terminal** de Android Studio:
```
adb devices
adb reverse tcp:8080 tcp:8080
adb reverse --list
```
- `adb devices` debe mostrar el celular como `device` (si dice `unauthorized`, falta aceptar el aviso del paso 3).
- Si `adb` no se reconoce, usar la ruta completa: `& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" reverse tcp:8080 tcp:8080`.
- Qué hace: el `localhost:8080` **del celular** pasa a ser el `localhost:8080` **del PC** (el gateway).
- **El túnel se pierde** al desconectar el cable o reiniciar el celular: repetir `adb reverse`.

### 5. Comprobar desde el celular
Abrir en el **Chrome del celular**: `http://localhost:8080/api/ranking` → debe verse el JSON. Si se ve, la app también va a conectar.

### 6. Ejecutar la app
`gradle.properties` ya trae `urlApi=http://localhost:8080/api/` (configuración para USB). En Android Studio: elegir el celular en la lista de dispositivos (arriba) → **Run ▶**.

### 7. Guion de la demostración
| # | Acción en la app | Qué demuestra | Dónde verificarlo |
| ----- | ----- | ----- | ----- |
| 1 | Bienvenida → registrar un jugador nuevo | Registro en usuarios-service | `http://localhost:8080/api/usuarios` |
| 2 | Entrar con `demo / demo1234` | Login contra el microservicio (modo estricto) | — |
| 3 | Mapa → tocar un punto → Detalle con **Clima ahora** | API externa Open-Meteo (Retrofit) | Pantalla del punto |
| 4 | Escáner → mostrar el QR de `AIJS-001` (generado en el PC) | Progreso: progreso-service pregunta a contenido cuánto vale | `http://localhost:8080/api/ranking` (demo suma 10) |
| 5 | Ver el video de la cápsula y tomar la **selfie** | Bono +100 validado con ML Kit y enviado al servidor | Ranking: demo con 110 |
| 6 | Escanear el mismo QR otra vez | Anti-duplicados (no suma) | Ranking sin cambios |
| 7 | Perfil → Ayuda → **Novedades** | API externa JSONPlaceholder (CRUD) | Pantalla Novedades |
| 8 | Cerrar sesión → `Admin / 123` → crear, editar y borrar un punto y una cápsula | CRUD contra contenido-service | `http://localhost:8080/api/puntos` y `/api/capsulas` |
| 9 | Admin → Jugadores → editar / eliminar el jugador del paso 1 | CRUD contra usuarios-service | `http://localhost:8080/api/usuarios` |
| 10 | `GenCont / 123` → crear una cápsula | Rol creador de contenido | `http://localhost:8080/api/capsulas` |
| 11 | En el PC: `docker compose stop contenido` y abrir `/api/puntos` | El gateway responde 503 y Eureka lo quita del registro | `http://localhost:8761` |

### 8. Apagar
```
docker compose --profile completo down
```
(con `-v` al final borra también las bases de datos).

### 9. Problemas frecuentes
| Síntoma | Solución |
| ----- | ----- |
| "No hay conexión con el servidor de usuarios" al entrar | Backend apagado o falta `adb reverse tcp:8080 tcp:8080` (paso 4) |
| `adb devices` dice `unauthorized` | Aceptar el aviso de depuración en el celular; desconectar y reconectar el cable |
| `adb devices` no muestra nada | Cable solo de carga, o falta activar Depuración USB |
| Gateway responde 503 | Esperar ~20 s a que los servicios aparezcan en Eureka |
| El mapa sale en gris | El celular no tiene internet propio (wifi o datos) |
| Quiero usar el emulador | Comentar `urlApi=...` en `gradle.properties` → *Sync* → Run (usa `10.0.2.2:8080`) |
| La app se cierra al abrir | Desinstalarla del celular y volver a ejecutar |

---

## Parte 2 — ¿Dónde está cada cosa?

### ¿Dónde está el proyecto Spring Boot?
En la carpeta **`microservicios/`**. No es uno solo: son **5 proyectos Spring Boot independientes**, cada uno con su propio `pom.xml`:

| Carpeta | Qué es | Puerto | Clase principal (`@SpringBootApplication`) |
| ----- | ----- | ----- | ----- |
| `microservicios/eureka-server/` | Registro de servicios (Eureka) | 8761 | `EurekaServerApplication.java` |
| `microservicios/api-gateway/` | Puerta de entrada única (Spring Cloud Gateway) | 8080 | `ApiGatewayApplication.java` |
| `microservicios/usuarios-service/` | Cuentas: registro, login, perfil | 8081 | `UsuariosApplication.java` |
| `microservicios/contenido-service/` | Puntos turísticos y cápsulas QR | 8082 | `ContenidoApplication.java` |
| `microservicios/progreso-service/` | Progreso, puntajes y ranking | 8083 | `ProgresoApplication.java` |

Además: `microservicios/docker-compose.yml` levanta los 5 + MySQL, y cada carpeta tiene un `Dockerfile`.

### ¿Dónde están los proyectos Java?
**Todo el código Java es el de los microservicios** (Java 17, Maven), dentro de `microservicios/<servicio>/src/main/java/cl/triskeledu/...`.
La **app Android no es Java: está en Kotlin** (`app/src/main/java/com/example/aprendoiasantiago/`; la carpeta se llama `java` por convención de Android, pero los archivos son `.kt`). Los scripts de Gradle tampoco son Java: son Kotlin (`.gradle.kts`).

| Lenguaje | Dónde | Se construye con |
| ----- | ----- | ----- |
| Java 17 | `microservicios/*/src/` | **Maven** (`pom.xml`) |
| Kotlin + Jetpack Compose | `app/src/` | **Gradle** (`build.gradle.kts`) |

---

## Parte 3 — Cómo funciona la estructura interna

### La app Android (MVVM)
```
app/src/main/java/com/example/aprendoiasantiago/
├── MainActivity.kt / AprendoApp.kt   Punto de entrada; AprendoApp crea el AppContainer una sola vez
├── AppContainer.kt                    "Inyección manual": crea la BD, los Retrofit y todos los repositorios
├── navigation/AppNavigation.kt        Todas las pantallas y a cuál va cada rol (Admin, GenCont, jugador)
├── ui/<pantalla>/...Screen.kt         Pantallas Compose (solo dibujan y avisan clics)
├── ui/viewmodels/...ViewModel.kt      Estado de cada pantalla (StateFlow); llaman a los repositorios
├── data/repository/                   Lógica de datos: deciden si van a Room, al servidor o a ambos
├── data/local/                        Room (SQLite): entidades, DAOs, migraciones, datos de ejemplo
├── data/remote/                       Retrofit: MicroserviciosApi (gateway), ClimaApi, ApiService (JSONPlaceholder)
├── domain/                            Reglas puras (validaciones, distancias, rutas)
└── ml/, ubicacion/, notificaciones/   ML Kit (rostros), GPS y avisos
```
Regla de MVVM: **Pantalla → ViewModel → Repositorio → (Room | Retrofit)**. Las pantallas nunca hablan directo con la base ni con la red.

### Cada microservicio (capas Spring)
```
src/main/java/cl/triskeledu/<servicio>/
├── controller/   @RestController: recibe la petición HTTP (rutas /api/...) y ManejadorErrores (404, 409, 503…)
├── service/      Lógica de negocio (@Service, @Transactional)
├── repository/   Spring Data JPA: consultas a la base sin escribir SQL
├── model/        @Entity: las tablas
├── dto/          Lo que entra y sale por la API (nunca se expone la entidad ni la clave)
└── DatosIniciales.java   Carga los datos sintéticos al primer arranque
src/main/resources/application.yml   Puerto, base de datos (H2 o MySQL) y registro en Eureka
```

### Recorrido completo de un escaneo QR (ejemplo de punta a punta)
1. **Escáner** (CameraX + ML Kit) lee `AIJS-001` → `EscanerViewModel` → `JuegoRepository.procesarCodigo()`.
2. Room guarda el avance en una **transacción** (si ya estaba, no suma: anti-duplicados).
3. `ServidorRepository.notificarProgreso()` → Retrofit hace `POST http://localhost:8080/api/usuarios/3/progreso/1`.
4. Por el **cable USB** (`adb reverse`) la petición llega al **api-gateway** del PC.
5. El gateway ve que la ruta es de progreso y pregunta a **Eureka** dónde está `progreso-service`.
6. `ProgresoController` → `ProgresoService` → `ServiciosRemotos` pide a **contenido-service** (también vía Eureka) cuánto vale la cápsula → 10 puntos.
7. Se guarda en `progreso_db` y se responde `{"nuevo":true,"puntajeTotal":10}`; la app refresca el ranking.

---

## Parte 4 — Cómo funciona Gradle en este proyecto
Gradle es la herramienta que **compila la app, descarga las librerías, corre los tests y genera el APK**. Archivos que lo controlan:

| Archivo | Para qué sirve |
| ----- | ----- |
| `settings.gradle.kts` | Nombre del proyecto, qué módulos incluye (`:app`) y de dónde descargar librerías (Google y Maven Central) |
| `build.gradle.kts` (raíz) | Declara los plugins (Android, Compose, KSP) para que los usen los módulos |
| `app/build.gradle.kts` | **El importante.** `namespace`, `compileSdk 37`, `minSdk 24`, los `BuildConfig` (`URL_API`, `MODO_ESTRICTO`), la **firma** del APK (lee `keystore.properties`) y las **dependencias** (Compose, Room, Retrofit, CameraX, ML Kit, Media3, osmdroid, JUnit 5/Kotest/MockK) |
| `gradle/libs.versions.toml` | **Catálogo de versiones**: todas las versiones de librerías en un solo lugar (`libs.retrofit`, `libs.androidx.room.runtime`…) |
| `gradle.properties` | Ajustes de Gradle (memoria, caché) y **los nuestros**: `urlApi` (a qué gateway conecta la app) y opcional `modoEstricto` |
| `gradle/wrapper/gradle-wrapper.properties` | Qué versión de Gradle usar (9.6.0). `gradlew` / `gradlew.bat` la descargan solos: nadie necesita instalar Gradle |
| `gradle/gradle-daemon-jvm.properties` | Qué JDK usa el proceso de Gradle (25; se descarga solo si falta) |
| `keystore.properties` (no está en Git) | Contraseñas de la llave `.jks` para firmar el release. Plantilla: `keystore.properties.example` |

**Cómo llega `urlApi` al código:** `gradle.properties` (`urlApi=…`) → `app/build.gradle.kts` lo convierte en `BuildConfig.URL_API` → `MicroserviciosApi.kt` lo usa como dirección base de Retrofit. Por eso, al cambiarlo hay que hacer **Gradle Sync** y volver a ejecutar.

**Comandos útiles** (en la Terminal de Android Studio, desde la raíz):
| Comando | Qué hace |
| ----- | ----- |
| `./gradlew assembleDebug` | Compila la app (APK de prueba) |
| `./gradlew testDebugUnitTest` | Corre las pruebas unitarias (informe en `app/build/reports/tests/testDebugUnitTest/index.html`) |
| `./gradlew assembleRelease` | Genera el **APK firmado** (requiere `keystore.properties`) → `app/build/outputs/apk/release/` |
| `./gradlew signingReport` | Muestra la firma (captura para la entrega) |

**Y los microservicios usan Maven, no Gradle:** el equivalente de `build.gradle.kts` es el `pom.xml` de cada servicio. Comandos: `mvn spring-boot:run` (ejecutar), `mvn test` (pruebas), `mvn package` (generar el `.jar`, que es lo que hace el `Dockerfile`).

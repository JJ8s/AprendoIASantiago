# Aprendo IA Jugando en Santiago  _(versión con modo estricto activado por defecto)_

## 1. Nombre del proyecto

**Aprendo IA Jugando en Santiago** — app Android nativa (Kotlin + Jetpack Compose) de aprendizaje gamificado de
Inteligencia Artificial en entornos urbanos. El jugador recorre puntos turísticos de Santiago, **escanea códigos QR**,
mira **cápsulas en video** sobre IA, suma puntos, sube en el **ranking** y registra **evidencia fotográfica** validada
con ML Kit. Caso de estudio *Triskeledu SpA* · asignatura DSY1105 · Duoc UC. Todos los datos son sintéticos.

**Arquitectura:** MVVM. La app guarda todo en **Room/SQLite** (funciona sin internet) y se conecta mediante **Retrofit**
a un **API Gateway** (Spring Cloud Gateway) que enruta a **dos microservicios Spring Boot** (usuarios y contenido)
registrados en **Eureka**, y a **APIs externas** (clima y novedades).

## 2. Integrantes

| Integrante | Responsabilidad principal |
| ----- | ----- |
| **Jordy Solis** | Base de datos Room, repositorios, lógica de dominio, GPS/ML Kit, pruebas unitarias, integración con microservicios |
| **Alejandro Chandia** | Interfaz Compose, navegación por roles, paneles Admin y Creador de Contenido, multimedia (ExoPlayer), pruebas en emulador |



## 3. Funcionalidades

- **Jugador:** registro e inicio de sesión (multi-perfil), mapa osmdroid con puntos y rutas, escáner QR (CameraX + ML Kit),
  video de la cápsula (Media3), puntos anti-duplicados, selfie validada con IA (+100 puntos de bonificación, una vez por punto; se guarda también en la galería del teléfono) y foto del entorno, colección, historial,
  progreso y ranking.
- **Perfil (estilo iOS):** editar datos, cambiar avatar/foto, cambiar contraseña, notificaciones, permisos (ubicación y cámara),
  ayuda y soporte, cerrar sesión.
- **Detalle del punto:** descripción, distancia, cápsulas, puntos y **clima actual** (API externa).
- **Administrador (`Admin`):** gestión de jugadores (**editar** datos y eliminar), y CRUD de puntos turísticos y cápsulas (crear, **editar**, eliminar).
- **Creador de contenido (`GenCont`):** CRUD de cápsulas.
- **Conexión con microservicios:** registro, login, perfil, progreso, ranking y contenido se envían y reciben del servidor;
  si no hay red la app avisa y sigue con los datos locales.
- **Novedades:** lista y CRUD de publicaciones desde una API REST externa (Guía 14).

## 4. Endpoints utilizados

### 4.1 Microservicios propios (Spring Boot 3.3, Spring Cloud 2023.0, Java 17) — carpeta `microservicios/`

La app **no llama directo a los microservicios**: todas las peticiones van al **API Gateway** en `http://localhost:8080/api`
(emulador: `http://10.0.2.2:8080/api/`). El gateway busca cada servicio por nombre en **Eureka** (`http://localhost:8761`) y le reenvía la petición:

| Componente | Puerto | Función |
| ----- | ----- | ----- |
| `eureka-server` | 8761 | Registro de servicios (Netflix Eureka) |
| `api-gateway` | 8080 | Entrada única (Spring Cloud Gateway): `/api/usuarios/{id}/progreso`, `/api/ranking` → `lb://progreso-service`; `/api/usuarios`, `/api/auth` → `lb://usuarios-service`; `/api/puntos`, `/api/capsulas` → `lb://contenido-service` |
| `usuarios-service` | 8081 (interno) | Cuentas: registro, login y perfil |
| `contenido-service` | 8082 (interno) | Puntos turísticos y cápsulas |
| `progreso-service` | 8083 (interno) | Cápsulas completadas, puntajes y ranking. Llama por Eureka a contenido (cuánto vale cada cápsula) y a usuarios (nombres del ranking) |

**usuarios-service** · vía gateway `http://localhost:8080/api` · BD `usuarios`

| Método | Ruta | Uso en la app |
| ----- | ----- | ----- |
| POST | `/usuarios` | Registro de jugador (409 si el alias existe) |
| POST | `/auth/login` | Inicio de sesión |
| GET | `/usuarios`, `/usuarios/{id}` | Listar / obtener |
| PUT | `/usuarios/{id}` | Editar perfil |
| PUT | `/usuarios/{id}/clave` | Cambiar contraseña |
| DELETE | `/usuarios/{id}` | Eliminar jugador (panel Admin) |

**progreso-service** · vía gateway `http://localhost:8080/api` · BD `progreso`

| Método | Ruta | Uso en la app |
| ----- | ----- | ----- |
| POST | `/usuarios/{id}/progreso/{capsulaId}` | Registrar cápsula completada (idempotente). **Los puntos los decide el servidor** según contenido-service |
| POST | `/usuarios/{id}/progreso/{capsulaId}/selfie` | Bono de +100 por la selfie validada (una vez por cápsula) |
| GET | `/usuarios/{id}/progreso` | Cápsulas completadas |
| GET | `/ranking` | Ranking (puntajes + nombres de usuarios-service) |

**contenido-service** · vía gateway `http://localhost:8080/api` · BD `contenido`

| Método | Ruta | Uso en la app |
| ----- | ----- | ----- |
| GET / POST | `/puntos` | Listar / crear punto |
| GET / PUT / DELETE | `/puntos/{id}` | Ver / editar / borrar punto |
| GET | `/puntos/{id}/capsulas` | Cápsulas de un punto |
| GET / POST | `/capsulas` | Listar / crear cápsula (QR único, 409 si se repite) |
| GET / PUT / DELETE | `/capsulas/{id}` | Ver / editar / borrar cápsula |
| GET | `/capsulas/qr/{codigo}` | Buscar por QR |

Errores con formato `{"estado":404,"mensaje":"..."}`. Detalle completo en `microservicios/README.md`.

### 4.2 APIs externas (Retrofit)

| API | Endpoint | Uso |
| ----- | ----- | ----- |
| Open-Meteo | `GET https://api.open-meteo.com/v1/forecast?latitude=..&longitude=..&current=temperature_2m,apparent_temperature,wind_speed_10m,weather_code` | Sección "Clima ahora" en el Detalle del punto |
| JSONPlaceholder | `GET/POST/PUT/PATCH/DELETE https://jsonplaceholder.typicode.com/posts` | Pantalla Novedades (Perfil → Ayuda → Novedades) |

Cada API usa su propio cliente Retrofit; ninguna escribe en Room ni se mezcla con los microservicios.

## 5. Pasos para ejecutar

**Requisitos:** Android Studio reciente (AGP 9.x), JDK 17+, Docker Desktop (o Maven para ejecución local), emulador Pixel 7 API 35 o teléfono físico Android 7+ (API 24+).

1. **Levantar el backend (MySQL + Eureka + microservicios + API Gateway):**
    - **Opción recomendada — Todo en Docker** (MySQL en `3306`, Eureka en `8761`, API Gateway en `8080`; usuarios, contenido y progreso solo accesibles a través del gateway):
      ```bash
      cd microservicios
      docker compose --profile completo up -d --build
      docker compose ps
      ```
      Comprobar en `http://localhost:8761` que aparecen `API-GATEWAY`, `USUARIOS-SERVICE`, `CONTENIDO-SERVICE` y `PROGRESO-SERVICE`, y que `http://localhost:8080/api/ranking` responde.
    - **Opción alternativa — Solo MySQL en Docker + servicios con Maven** (en cinco terminales, en este orden):
      ```bash
      cd microservicios && docker compose up -d
      cd microservicios/eureka-server     && mvn spring-boot:run
      cd microservicios/usuarios-service  && mvn spring-boot:run "-Dspring-boot.run.profiles=mysql"
      cd microservicios/contenido-service && mvn spring-boot:run "-Dspring-boot.run.profiles=mysql"
      cd microservicios/progreso-service  && mvn spring-boot:run "-Dspring-boot.run.profiles=mysql"
      cd microservicios/api-gateway       && mvn spring-boot:run
      ```
      *(Sin el perfil `mysql`, usuarios, contenido y progreso usan H2 local y no hace falta Docker).*

2. **Ejecutar la app Android:**
    - **En teléfono físico por USB con `adb reverse` (configuración por defecto del proyecto, la de la demostración):**
        1. Conectar el celular con depuración USB activa, aceptar en el celular el aviso *¿Permitir depuración USB?* y crear el túnel al gateway desde la terminal de Android Studio:
           ```bash
           adb devices
           adb reverse tcp:8080 tcp:8080
           adb reverse --list
           ```
           `adb devices` debe mostrar el celular como `device` (no `unauthorized`). El túnel se pierde al desconectar el cable o reiniciar el celular: repetir `adb reverse`.
        2. Comprobar en el **Chrome del celular** que abre `http://localhost:8080/api/ranking` (si muestra el JSON, la app también llegará).
        3. `gradle.properties` ya trae `urlApi=http://localhost:8080/api/`: *Gradle Sync* → elegir el celular → **Run ▶**.
    - **En emulador:** comentar la línea `urlApi=...` de `gradle.properties` → *Gradle Sync* → elegir el emulador → **Run ▶** (la app usa el gateway en `http://10.0.2.2:8080/api/`).
    - **En teléfono físico por Wi-Fi (alternativa):** con el PC y el celular en la misma red y el puerto `8080` abierto en el firewall:
      ```bash
      ./gradlew assembleDebug -PurlApi=http://IP_DEL_PC:8080/api/
      ```

3. **Ingresar a la aplicación:** iniciar sesión con `Admin/123`, `GenCont/123`, `demo/demo1234` o registrar un jugador nuevo (ver sección 7).

4. **Ejecutar pruebas unitarias y comprobar cobertura:**
    - **App Android (200 pruebas con JUnit 5, Kotest y MockK):**
      ```bash
      ./gradlew testDebugUnitTest --rerun-tasks
      ```
      El reporte HTML se genera en `app/build/reports/tests/testDebugUnitTest/index.html`. Para ver el porcentaje de cobertura en Android Studio: clic derecho en `app/src/test/java` → *More Run/Debug* → *Run 'Tests in java' with Coverage* (detalle en `docs/PRUEBAS_Y_COBERTURA.md`).
    - **Microservicios:** ejecutar `mvn test` dentro de `microservicios/usuarios-service`, `microservicios/contenido-service`, `microservicios/progreso-service` y `microservicios/api-gateway`.

5. **Generar y verificar el APK firmado:**
    - Seguir `docs/GUIA_APK_FIRMADO.md` (`keytool` → `keystore.properties` → `./gradlew assembleRelease`).
    - Verificar la firma `release` con `./gradlew signingReport`.
    - El APK firmado se genera en `app/build/outputs/apk/release/app-release.apk` y se incluye junto a la llave `.jks` en la carpeta `entrega/`.

> Si cambia el esquema de Room o la URL del video de ejemplo, desinstala la app del emulador o teléfono antes de volver a ejecutar.

## 6. Captura del APK firmado y del .jks

| Evidencia | Archivo |
| ----- | ----- |
| APK firmado generado (`app-release.apk` en salida y `entrega/`) | `docs/capturas/apk_firmado.png` |
| Llave `.jks` generada (`aprendoia-release.jks`) | `docs/capturas/jks.png` |
| Reporte de firma (`./gradlew signingReport` — variante `release`) | `docs/capturas/signing_report.png` |

### APK firmado (`app-release.apk`)
![APK firmado](docs/capturas/apk_firmado.png)

### Llave de firma (`.jks`)
![Llave .jks](docs/capturas/jks.png)

### Validación de firma (`signingReport`)
![Reporte de firma release](docs/capturas/signing_report.png)

---

## 7. Roles del sistema y cuentas de acceso

La aplicación inicia en la portada animada de **Bienvenida** y da paso al selector **¿Quién juega hoy?**, permitiendo alternar entre múltiples perfiles registrados en el mismo teléfono o iniciar sesión según el rol requerido por el caso de estudio:

| Rol | Usuario / Alias | Contraseña | Funcionalidades Implementadas | 
| ----- | ----- | ----- | ----- | 
| **Administrador** *(En duro)* | `Admin` | `123` | Acceso exclusivo al **Panel de Administración (3 pestañas)**: gestión en tiempo real sobre SQLite de **Jugadores** (crear/eliminar), **Puntos Turísticos** (crear puntos georreferenciados con coordenadas/eliminar) y **Cápsulas** (crear/eliminar). | 
| **Creador de Contenido** *(En duro)* | `GenCont` | `123` | Acceso exclusivo al **Panel de Creador de Contenido**: alta, clasificación y eliminación de cápsulas educativas en video asociadas a códigos QR, puntos turísticos y puntajes. | 
| **Jugador de Prueba** | `demo` | `demo1234` | Perfil de cliente pre-cargado para recorrer el flujo completo del juego. | 
| **Nuevos Jugadores (Clientes)** | *A elección* | *A elección* | Registro local con validación de formulario, confirmación de contraseña y selección de avatar. Cada perfil mantiene su propio historial, colección y puntaje aislado en SQLite. | 

*Seguridad:* El inicio de sesión no distingue mayúsculas/minúsculas en el alias y las contraseñas jamás se almacenan en texto plano; se persiste su **hash SHA-256**.

**Perfiles sintéticos adicionales para el Ranking:** Camila R. (320 pts), Matías P. (270 pts), Valentina S. (210 pts), Diego T. (150 pts), Sofía L. (90 pts).

## 8. Puntos Georreferenciados y Códigos QR Oficiales

Los códigos QR utilizan identificadores limpios en **texto plano** que la aplicación cruza mediante consultas asíncronas contra la base de datos local SQLite:

| \# | Punto Turístico (Santiago) | Código QR (Texto) | Cápsula Educativa Asociada | Valor | 
| ----- | ----- | ----- | ----- | ----- | 
| 1 | Plaza de Armas | `AIJS-001` | ¿Qué es la Inteligencia Artificial? | 10 pts | 
| 2 | Cerro Santa Lucía | `AIJS-002` | Cómo aprende una máquina | 10 pts | 
| 3 | Cerro San Cristóbal | `AIJS-003` | Reconocimiento de imágenes | 15 pts | 
| 4 | Palacio de La Moneda | `AIJS-004` | La IA y los datos abiertos | 10 pts | 
| 5 | Centro Cultural GAM | `AIJS-005` | Cómo entiende una IA la voz y el idioma | 15 pts | 
| 6 | Mercado Central | `AIJS-006` | La IA en la vida diaria | 10 pts | 
| 7 | Museo Nacional de Bellas Artes | `AIJS-007` | Cuando la IA se equivoca: sesgos y errores | 15 pts | 

* **Generación para pruebas en vivo:** Puedes generar cualquiera de estos códigos en formato **Texto** (ej. `AIJS-002`) en plataformas como [qr.io](https://qr.io) y mostrarlo frente a la cámara del teléfono o webcam del computador.

* **Ingreso manual de respaldo:** La pantalla de escáner incluye un campo de texto para digitar el código manualmente en caso de pruebas rápidas sin cámara.

* **Rutas temáticas predefinidas:**

  * *Centro histórico*: La Moneda → Plaza de Armas → Mercado Central → Bellas Artes.

  * *Cerros y cultura*: Santa Lucía → GAM → San Cristóbal.

## 9. Flujo Completo de la Aplicación

### A. Flujo del Cliente (Jugador)

1. **Bienvenida y Selección Multi-Perfil:** Portada interactiva, creación de nuevos jugadores o selección rápida de perfiles registrados en el dispositivo.

2. **Dashboard Principal (`InicioScreen`):** Saludo personalizado, tarjeta de puntaje acumulado, barra de progreso hacia la meta, indicadores de cápsulas descubiertas y accesos directos.

3. **Mapa Interactivo (`MapaScreen`):** Mapa basado en OpenStreetMap (`osmdroid`) con los marcadores georreferenciados cargados desde SQLite. Los hitos completados cambian a color verde, permite activar rutas temáticas trazadas en pantalla y consultar el detalle de cada lugar.

4. **Escáner QR (`EscanerScreen`):** Lectura mediante **CameraX + Google ML Kit**.

   * Si el QR es válido y nuevo para ese jugador: registra la captura en una transacción atómica, suma el puntaje, almacena timestamp y coordenadas GPS (`latitud`, `longitud`, `altitud`).

   * Si ya fue escaneado por el mismo jugador: informa que ya está descubierto y **evita duplicar puntajes**.

   * Si no pertenece al sistema: rechaza la lectura con alerta visual.

5. **Reproductor de Cápsula (`CapsulaScreen` y `ReproductorVideo`):** Reproducción nativa de video `.mp4` mediante **Media3 (ExoPlayer)** consumiendo el recurso alojado en el repositorio, con manejo automático de ciclo de vida (`ON_PAUSE` y liberación de memoria con `DisposableEffect`).

6. **Selfie Turística y Evidencia (`EvidenciaScreen`):** Flujo de cámara en 2 pasos:

   * *Paso 1 (Selfie):* Validación en el dispositivo mediante **ML Kit Face Detection** (exige un único rostro visible, encuadrado y con buena iluminación).

   * *Paso 2 (Entorno):* Captura con cámara trasera del punto turístico.

7. **Colección y Perfil (`ColeccionScreen` / `PerfilScreen`):** Galería histórica de cápsulas desbloqueadas con acceso de repetición al video, desglose de progreso, tabla de **Ranking** y cambio de sesión.

### B. Flujo de Administración y Creación de Contenido

* **Panel de Administrador (`AdminScreen`):** Al autenticarse como `Admin`, el `NavHost` redirige a una vista de gestión con `TabRow` de 3 secciones (*Jugadores*, *Puntos* y *Cápsulas*) y botón flotante (`FAB`) que despliega diálogos reactivos para insertar o eliminar registros directamente en SQLite.

* **Panel de Creador (`GenContScreen`):** Al autenticarse como `GenCont`, accede al mantenedor dedicado de cápsulas educativas, permitiendo asociar título, URL de video `.mp4`, código QR único, punto turístico y puntaje.

## 10. Base de Datos Local (Room / SQLite)

Base de datos relacional local `aprendo_ia_santiago.db` gestionada con **Room**, **Corrutinas (`suspend`)** y **`Flow`** para actualización reactiva de la UI sin bloquear el hilo principal (*Main Thread*).

| Tabla (`@Entity`) | Descripción | Campos Principales | 
| ----- | ----- | ----- | 
| `usuarios` | Perfiles de jugadores y roles | `id`, `nombreUsuario` (UNIQUE), `claveHash` (SHA-256), `nombreVisible`, `puntaje` | 
| `puntos_turisticos` | Hitos georreferenciados de Santiago | `id`, `nombre`, `descripcion`, `latitud`, `longitud`, `altitud` | 
| `capsulas` | Videos cortos asociados a cada QR | `id`, `puntoId` (FK), `titulo`, `urlVideo`, `codigoQr` (UNIQUE), `puntos` | 
| `progreso` | Historial por jugador y evidencias | `usuarioId` + `capsulaId` (PK compuesta), `completada`, `fechaMillis`, `latitud`, `longitud`, `altitud`, `selfieUri`, `fotoEntornoUri` | 
| `rutas` / `ruta_puntos` | Recorridos turísticos sugeridos | `id`, `nombre`, `descripcion` / `rutaId` + `puntoId`, `orden` |
| `notificaciones` | Avisos por jugador | `id`, `usuarioId` (FK, borrado en cascada), mensaje, leída |

### Bases de datos de los microservicios (servidor)

| Servicio | Motor por defecto | Archivo | Motor alternativo | Consola |
| ----- | ----- | ----- | ----- | ----- |
| usuarios-service | H2 en archivo | `microservicios/usuarios-service/data/usuarios` | MySQL `usuarios_db` (perfil `mysql`) | `http://localhost:8081/h2-console` (JDBC `jdbc:h2:file:./data/usuarios`, usuario `sa`, sin clave) |
| contenido-service | H2 en archivo | `microservicios/contenido-service/data/contenido` | MySQL `contenido_db` (perfil `mysql`) | `http://localhost:8082/h2-console` (JDBC `jdbc:h2:file:./data/contenido`) |
| progreso-service | H2 en archivo | `microservicios/progreso-service/data/progreso` | MySQL `progreso_db` (perfil `mysql`) | `http://localhost:8083/h2-console` (JDBC `jdbc:h2:file:./data/progreso`) |

Las tablas las crea JPA/Hibernate automáticamente (`ddl-auto: update`) a partir de las entidades; no hay scripts SQL manuales.
Al primer arranque se cargan datos sintéticos (`DatosIniciales`). Para ver la base local de Room en Android Studio: *View > Tool Windows > App Inspection > Database Inspector*.

## 11. Arquitectura del Proyecto (MVVM)

```
UI (Jetpack Compose)  ──observa──►  ViewModel (StateFlow)  ──consume──►  Repositorios  ──┬──►  DAO (Room / SQLite)  [base local, funciona sin red]
                                                                                    ├──►  Retrofit → API Gateway (8080) → microservicios (vía Eureka)
                                                                                    └──►  Retrofit → APIs externas (Open-Meteo, JSONPlaceholder)

```

Backend (carpeta `microservicios/`):

```
App Android ──► api-gateway :8080 ──┬─► lb://usuarios-service   (8081, BD usuarios)   cuentas y perfil
                     │              ├─► lb://contenido-service  (8082, BD contenido)  puntos y cápsulas
                     │              └─► lb://progreso-service   (8083, BD progreso)   puntajes y ranking
                     │                        └─ llama por Eureka a contenido (valor de cada cápsula) y a usuarios (nombres)
                     └──── todos se registran en ──► eureka-server :8761
```

```
app/src/main/java/com/example/aprendoiasantiago/
├── AprendoApp.kt / AppContainer.kt     Inyección manual de dependencias e instancia única de BD y Repositorios
├── MainActivity.kt                     Punto de entrada y permisos de tiempo de ejecución
├── data/local/                         Room: Entidades, DAOs, AppDatabase, Migraciones, DatosEjemplo y SembradoInicial
├── data/repository/                    Auth, Perfil, Juego, Notificaciones, Sesion + ServidorRepository (microservicios), ClimaRepository y PostRepository (APIs externas)
├── data/remote/                        Retrofit: MicroserviciosApi (usuarios y contenido), ClimaApi (Open-Meteo), ApiService (JSONPlaceholder)
├── domain/                             Reglas de negocio puras (validadores de login, rostros, avance y rutas)
├── ml/                                 Detector de rostros con Google ML Kit
├── ubicacion/                          Proveedor de coordenadas GPS
├── navigation/                         AppNavigation.kt (NavHost, rutas protegidas por rol y barra inferior)
├── ui/
│   ├── admin/ & gencont/               Paneles CRUD de Administrador y Creador de Contenido (con diálogos de edición)
│   ├── punto/ & screens/               Detalle del punto (con clima), catálogo, historial, progreso y novedades
│   ├── bienvenida/ & login/            Portada animada, selección de jugador y registro
│   ├── inicio/ & mapa/                 Dashboard del jugador y mapa osmdroid
│   ├── escaner/, capsula/ & evidencia/ Lector QR CameraX, Reproductor ExoPlayer y captura de Selfie IA
│   ├── coleccion/ & perfil/            Galería de descubrimientos, estadísticas y ranking
│   └── viewmodels/                     ViewModels reactivos (Inicio, Mapa, Escaner, Capsula, Admin, GenCont, etc.)
└── utils/Hash.kt                       Encriptación SHA-256 para contraseñas

```

### Estructura del repositorio

```
├── app/                 App Android (Kotlin + Compose)
│   └── src/test, src/androidTest   Pruebas unitarias y de interfaz
├── microservicios/      eureka-server (8761), api-gateway (8080), usuarios-service (8081), contenido-service (8082) y progreso-service (8083), Spring Boot + Spring Cloud
├── docs/                Plan de la evaluación, pruebas/cobertura, guía de APK firmado, paso a paso de entrega
│   ├── capturas/        Evidencias (APK, .jks, tests, Trello, GitHub)
│   ├── media/           Videos del proyecto
│   └── historico/       README antiguo (solo referencia)
├── entrega/             APK firmado y .jks
└── keystore.properties.example
```

## 12. Cumplimiento de la Evaluación Parcial 4

| Requisito | Estado | Dónde está |
| ----- | ----- | ----- |
| Interfaz completa y funcional | ✅ | `ui/` · navegación en `navigation/AppNavigation.kt` |
| Microservicios Spring Boot con BD y endpoints | ✅ | `microservicios/` (`usuarios-service`, `contenido-service` y `progreso-service`, cada uno con su BD + MySQL en Docker) |
| Descubrimiento de servicios y API Gateway | ✅ | `microservicios/eureka-server` (Eureka, 8761) y `microservicios/api-gateway` (Spring Cloud Gateway, 8080) |
| Comunicación entre microservicios | ✅ | `progreso-service` llama por nombre (Eureka + `@LoadBalanced`) a `contenido-service` y `usuarios-service` (`ServiciosRemotos.java`) |
| App integrada con CRUD en tiempo real | ✅ | `data/remote/MicroserviciosApi.kt`, `ServidorRepository`, Admin/GenCont |
| API externa con Retrofit visible en la UI | ✅ | Clima (Open-Meteo en Detalle del punto) y Novedades (JSONPlaceholder) |
| Pruebas unitarias ≥ 80 % de la lógica | ✅ | `app/src/test` (200 pruebas en verde con JUnit, Kotest y MockK) |
| APK firmado + `.jks` en el repositorio | ✅ | `entrega/app-release.apk`, `entrega/aprendoia-release.jks` y `app/build.gradle.kts` |
| GitHub  | ✅ | Commits en app + `microservicios/` |


**GitHub:** repositorio público con acceso al docente; commits de cada integrante tanto en la app como en `microservicios/`.

## Modo estricto (sin microservicio de usuarios no hay login)

En esta versión el **modo estricto viene activado por defecto** (`MODO_ESTRICTO = true` en `app/build.gradle.kts`): el inicio de sesión y el registro dependen del microservicio `usuarios-service`. Si el servidor no responde, la app muestra *"No hay conexión con el servidor de usuarios. Enciende el microservicio e inténtalo de nuevo."* y bloquea el acceso.

- **Desactivarlo (modo offline con Room):** `./gradlew assembleDebug -PmodoEstricto=false` (o agregar `modoEstricto=false` en `gradle.properties`).
- Una clave incorrecta sigue mostrando *"Usuario o contraseña incorrectos"*; el aviso de servidor solo aparece cuando el microservicio no responde.
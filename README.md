# MultiTienda — Aplicación móvil de inventario multisucursal

**Proyecto académico | Desarrollo de Aplicaciones Móviles (DSY1105) | Duoc UC | EFT 2026**

MultiTienda es una aplicación Android para consultar y controlar inventarios de distintas tiendas o bodegas desde un dispositivo móvil. Permite seleccionar una sucursal, escanear códigos de barras, realizar conteos físicos, registrar movimientos, gestionar diferencias y reposiciones, y consultar reportes de inventario según los permisos de cada usuario.

El proyecto responde al caso académico **«App Mobile de Inventario Multi-Tienda con Escaneo de Códigos»**, asociado al contexto comercial de BexAI. La organización del caso figura **en reserva**. Se desarrolla como un **MVP académico con datos ficticios o anonimizados**, no como un sistema productivo de una empresa real.

## Funcionalidades principales

- **Autenticación y autorización:** inicio y cierre de sesión, validaciones de formularios y acceso diferenciado según el rol.
- **Persistencia local de sesión:** el token de autenticación se cifra con Android Keystore y se almacena mediante Room/SQLite cuando se elige mantener la sesión.
- **Sucursales:** selección de la tienda o bodega de trabajo y consulta de su inventario.
- **Escaneo de productos:** acceso a la cámara mediante CameraX y lectura de códigos de barras con ML Kit; ingreso manual como alternativa.
- **Operaciones de inventario:** búsqueda de productos, registro de entradas y salidas y conteos físicos.
- **Gestión y control:** revisión de diferencias de conteo, aprobación o rechazo, solicitudes de reposición y estados de sucursales.
- **Reportes:** consulta de movimientos e historial, filtrado por sucursal y exportación local a **CSV y PDF**.
- **Administración:** gestión de usuarios, roles/permisos y catálogo de productos según las autorizaciones disponibles.
- **Integraciones:** backend REST propio en Spring Boot y consulta de datos meteorológicos mediante la API externa Open-Meteo.

### Perfiles de usuario

| Perfil | Funciones principales |
|---|---|
| **Operador** | Seleccionar sucursal, escanear productos, consultar existencias y registrar operaciones permitidas. |
| **Encargado** | Revisar inventario y conteos, gestionar diferencias y solicitar reposiciones según permisos. |
| **Gerencia** | Consultar información consolidada, revisar historial, administrar estados autorizados y exportar reportes. |
| **Administrador** | Administrar usuarios, privilegios y catálogo; realizar acciones restringidas de mantenimiento. |

> **Nota:** los permisos efectivos son validados por el backend. No se confía únicamente en que la interfaz oculte botones. El caso original describe Operador, Encargado y Gerencia; la implementación incorpora también Administrador.

## Tecnologías utilizadas

| Capa | Tecnología |
|---|---|
| Aplicación móvil | Kotlin, Android Studio, Jetpack Compose, Material Design 3 |
| Arquitectura | MVVM, ViewModel, StateFlow y corrutinas |
| Navegación | Navigation Compose |
| Persistencia local | Room (SQLite) |
| Protección del token | Android Keystore y AES-GCM |
| Consumo HTTP | Retrofit, OkHttp y Gson |
| Cámara y códigos de barras | CameraX y Google ML Kit |
| Backend propio | **Un servicio** Spring Boot 3.5.13, Java/Kotlin y API REST |
| Persistencia remota | PostgreSQL |
| Despliegue remoto | Render |
| Pruebas Android | JUnit, MockK y Kotlin Coroutines Test |
| Cobertura | JaCoCo |
| Versionamiento | Git y GitHub |

**Identificador Android:** `com.duoc.appmultitienda`  
**Versión configurada:** `1.0` (`versionCode = 1`)  
**Compatibilidad:** Android 7.0 o superior (`minSdk = 24`)  
**SDK de compilación configurado:** 37

## Arquitectura de la solución

```text
                  ANDROID — MULTITIENDA
┌─────────────────────────────────────────────────────┐
│ View: Jetpack Compose / Material Design 3           │
│   ↓ eventos de usuario        ↑ estado (StateFlow)   │
│ ViewModel: validaciones y lógica de presentación     │
│   ↓                                                 │
│ Repositorios / Gateway                              │
│   ├─ Retrofit ─── HTTPS / API REST ───────────────┐ │
│   └─ Room ─────── sesión local cifrada             │ │
└───────────────────────────────────────────────────│─┘
                                                    ↓
                             Spring Boot (servicio/)
                                                    ↓
                                           PostgreSQL
                                            en Render
```

**Solo existe un backend propio**, ubicado en `servicio/`. El módulo de reportes consulta el inventario a través de ese mismo backend y genera los archivos CSV/PDF en el dispositivo. Open-Meteo es un servicio público externo, no un segundo microservicio del proyecto.

### Cómo funciona el inicio de sesión

1. El usuario ingresa las credenciales en la pantalla de login.
2. Spring Boot autentica al usuario y entrega un **token de sesión opaco** (no JWT).
3. Si se activa **«Mantener sesión en este dispositivo»**, Android cifra el token mediante AES-GCM y Android Keystore, y guarda el resultado en Room.
4. Las peticiones posteriores utilizan `Authorization: Bearer <token>`.
5. Al volver a abrir la app, se recupera el token local y se comprueba su vigencia en el servidor.
6. Al cerrar sesión, la copia local deja de ser utilizable y se intenta revocar el token en el backend.

El token tiene una vigencia de **8 horas** según la implementación del servidor. Room **no almacena la contraseña** del usuario. PostgreSQL conserva las cuentas y la huella criptográfica de los tokens de sesión. Se mantiene un lector de DataStore **solo para migrar sesiones antiguas**; los nuevos tokens se guardan en Room.

## Estructura del repositorio

```text
AppMultiTienda/
├── app/
│   ├── src/main/java/com/duoc/appmultitienda/
│   │   ├── core/
│   │   │   ├── data/          # Retrofit, repositorios, Room y token
│   │   │   ├── model/         # Modelos de datos
│   │   │   ├── navigation/    # Rutas y permisos
│   │   │   ├── ui/            # Pantallas y componentes comunes
│   │   │   └── validation/    # Validaciones
│   │   ├── gestion/           # Gestión, reportes y sesión
│   │   └── operador/          # Operaciones y escáner de códigos
│   ├── src/test/              # Pruebas unitarias JVM
│   ├── src/androidTest/       # Pruebas instrumentadas Android
│   └── build.gradle.kts       # Dependencias, cobertura y firma
├── servicio/                  # Backend Spring Boot
│   ├── src/main/
│   ├── src/test/
│   ├── pom.xml
│   └── Dockerfile
├── herramientas/              # Scripts auxiliares de prueba y firma
├── docs/                      # Documentación técnica complementaria
├── gradle.properties          # URL de API (sin contraseñas)
├── gradlew.bat                 # Gradle Wrapper para Windows
└── README.md
```

Archivos importantes para la defensa:

- `core/data/SesionEntity.kt`, `SesionDao.kt`, `SesionRoomDatabase.kt`: componentes de Room.
- `core/data/TokenRoomStore.kt` y `CifradoTokenSesion.kt`: persistencia y cifrado del token.
- `gestion/viewmodel/SesionViewModel.kt` y `gestion/ui/LoginScreen.kt`: flujo de autenticación MVVM.
- `core/data/InventarioApi.kt`, `CuentasApi.kt` e `InventarioRemoto.kt`: comunicación con REST.
- `operador/scanner/ScannerScreen.kt`: uso de CameraX y ML Kit.
- `gestion/viewmodel/GestionViewModel.kt`: gestión de conteos, diferencias y reposiciones.
- `gestion/export/`: generación de CSV/PDF.
- `core/ui/AppRoot.kt` y `core/navigation/Rutas.kt`: navegación y control por roles.

## Requisitos para ejecutar el proyecto

- Android Studio con soporte para Kotlin y Jetpack Compose.
- Android SDK instalado, incluyendo la plataforma requerida por la configuración (`compileSdk = 37`).
- JDK compatible con el plugin de Android del proyecto; **JDK 17 o 21** es preferible a versiones más nuevas no verificadas en esta entrega.
- Emulador Android o dispositivo físico Android 7.0 o posterior.
- Conexión a Internet para iniciar sesión y sincronizar datos con la API remota.

### 1. Abrir en Android Studio

1. Clonar o descargar el repositorio y abrir su **carpeta raíz** (`AppMultiTienda`), no solamente `app/`.
2. Esperar la sincronización de Gradle (**File → Sync Project with Gradle Files**).
3. Si aparece el error **`SDK location not found`**, comprobar la ubicación del SDK en Android Studio y crear `local.properties` en la raíz, por ejemplo:

   ```properties
   sdk.dir=C:/Users/TU_USUARIO/AppData/Local/Android/Sdk
   ```

4. Comprobar en `gradle.properties` la URL del backend:

   ```properties
   MULTITIENDA_API_URL=https://appmultitienda.onrender.com/
   ```

5. Seleccionar un emulador o dispositivo y ejecutar la configuración `app` con **Run**.

**Importante:** `local.properties` es específico de cada computador y está excluido del repositorio mediante `.gitignore`.

### 2. Compilar desde la terminal (Windows)

Abrir PowerShell en la raíz del proyecto:

```powershell
.\gradlew.bat :app:assembleDebug --no-configuration-cache
```

La APK de depuración se genera normalmente en:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### 3. Configurar otro backend (opcional)

La URL remota se obtiene mediante `BuildConfig.API_URL`. Para sobrescribirla durante una compilación de pruebas:

```powershell
.\gradlew.bat :app:assembleDebug "-PMULTITIENDA_API_URL=https://TU_BACKEND_DE_PRUEBAS/"
```

Para usar un servicio local desde un **emulador** suele emplearse `10.0.2.2` como dirección del computador anfitrión. Si se utiliza HTTP en desarrollo, se requiere configurar adecuadamente la política de tráfico de Android; la configuración actual está orientada al acceso HTTPS de Render.

## Backend Spring Boot

El servicio se encuentra en `servicio/` y utiliza una base PostgreSQL externa. La aplicación Android **no necesita Docker ni PostgreSQL instalados localmente** cuando se conecta a Render.

Para ejecutar el backend por separado se requiere JDK 17, Maven y una base PostgreSQL de **pruebas**. Configurar, fuera de Git, las siguientes variables de entorno:

```text
SPRING_DATASOURCE_URL
SPRING_DATASOURCE_USERNAME
SPRING_DATASOURCE_PASSWORD
ADMIN_PASSWORD
```

Luego ejecutar desde la raíz:

```powershell
mvn -f servicio/pom.xml spring-boot:run
```

**No utilizar la base productiva ni credenciales reales para pruebas que creen, modifiquen o eliminen registros.** Si los controladores de perfil, recuperación o documentación OpenAPI están solamente en el código local, deben desplegarse al servicio principal de Render antes de esperar que funcionen en la URL pública. Este README no presume que ese despliegue ya se realizó.

### Endpoints principales

| Método | Endpoint | Propósito |
|---|---|---|
| `POST` | `/api/sesion/token` | Autenticar y emitir token de sesión |
| `GET` | `/api/sesion` | Consultar la sesión vigente |
| `DELETE` | `/api/sesion/token` | Revocar la sesión |
| `GET` | `/api/inventario` | Consultar inventario |
| `POST` | `/api/inventario/movimientos` | Registrar entradas/salidas |
| `POST` | `/api/inventario/conteos` | Registrar conteos físicos |
| `POST` | `/api/inventario/conteos/{id}/decision` | Resolver diferencias |
| `POST` | `/api/inventario/reposiciones` | Solicitar reposiciones |
| `POST` | `/api/inventario/sucursales/{id}` | Modificar estado de sucursal |
| `POST` | `/api/inventario/catalogo` | Crear o editar producto |
| `GET, PUT` | `/api/mi-cuenta/perfil` | Consultar y actualizar perfil (backend actualizado) |
| `GET, POST` | `/api/usuarios` | Consultar y crear usuarios autorizados |

El servicio actualizado incorpora documentación OpenAPI en `/v3/api-docs` y una interfaz Swagger en `/swagger-ui/index.html`, **si esa versión está desplegada**.

## Pruebas automatizadas y cobertura

Las pruebas del proyecto evalúan componentes como validadores, ViewModels, navegación, repositorios, exportadores y almacenamiento de sesión.

### Ejecutar pruebas unitarias Android

```powershell
.\gradlew.bat :app:testDebugUnitTest --no-configuration-cache
```

### Generar el informe JaCoCo

```powershell
.\gradlew.bat :app:jacocoTestReport --no-configuration-cache
```

Informe HTML:

```text
app/build/reports/jacoco/jacocoTestReport/html/index.html
```

### Verificar el umbral mínimo del 80 %

```powershell
.\gradlew.bat :app:jacocoTestReport :app:verificarCoberturaLogica --no-configuration-cache
```

La tarea `verificarCoberturaLogica` exige **al menos 80 % de cobertura de líneas** sobre las clases de lógica incluidas en `app/build.gradle.kts`. Las implementaciones generadas automáticamente por Room (`*_Impl`) quedan excluidas de ese cálculo; no se excluye la lógica propia de sesión.

**Evidencia obtenida en Android Studio el 6 de diciembre de 2026:**

| Indicador JaCoCo | Resultado |
|---|---:|
| Cobertura de líneas | **84,23 %** (1.202 de 1.427) |
| Cobertura de instrucciones | **83 %** |
| Cobertura de ramas | **72 %** |
| Verificación del umbral de líneas | `BUILD SUCCESSFUL` |

> Esta medición corresponde al **conjunto de clases evaluadas por JaCoCo**, no al 84,23 % de todo el código de la aplicación. Si se modifica el proyecto, debe generarse nuevamente el informe y conservar la evidencia de esa versión.

### Pruebas instrumentadas y del backend

Las pruebas de Room y determinadas integraciones Android se encuentran en `app/src/androidTest/`. **Algunas pruebas instrumentadas pueden interactuar con un backend y escribir datos: ejecutarlas únicamente contra un entorno aislado de pruebas, no contra la base de Render utilizada para la demostración.**

Las pruebas del backend se ejecutan con:

```powershell
mvn -f servicio/pom.xml verify
```

Su resultado debe verificarse en el equipo que realice la entrega; el resultado JaCoCo de Android no acredita automáticamente las pruebas de Spring Boot.

## Generación y firma de la APK Release

Para generar la APK destinada a la entrega, desde Android Studio:

1. Ir a **Build → Generate Signed Bundle / APK**.
2. Seleccionar **APK** y presionar **Next**.
3. Crear un almacén de claves **JKS** o elegir uno existente; indicar alias y contraseñas.
4. Seleccionar la variante **`release`** y las versiones de firma compatibles (incluida V2).
5. Presionar **Create**.

La ubicación habitual del archivo es:

```text
app/build/outputs/apk/release/app-release.apk
```

Para comprobar su firma, utilizar `apksigner` desde las herramientas de compilación del SDK:

```powershell
apksigner verify --verbose --print-certs "app\build\outputs\apk\release\app-release.apk"
```

También está disponible el script `herramientas/firmar_release.ps1`. Este necesita el archivo JKS y las contraseñas, y compila la APK con la URL del backend elegida. **Ejecutar `assembleRelease` sin configurar ninguna firma no garantiza una APK firmada; verificar el resultado antes de entregar.**

**Seguridad de la clave:** los archivos `.jks`, `.keystore`, `keystore.properties` y las contraseñas **no deben publicarse en GitHub**. Conservar la misma clave en una ubicación privada para futuras actualizaciones y acordar un medio de entrega seguro si el docente solicita la clave.

## Demostración sugerida del MVP

1. Iniciar sesión con una cuenta de prueba y seleccionar una sucursal.
2. Escanear un código de barras mediante la cámara; mostrar también la búsqueda manual.
3. Consultar el producto y registrar una entrada o salida autorizada.
4. Actualizar el inventario y comprobar el movimiento.
5. Ingresar como Encargado y revisar un conteo o diferencia.
6. Ingresar como Gerencia y consultar/exportar un reporte CSV o PDF.
7. Demostrar que una cuenta sin permisos no puede realizar acciones restringidas.
8. Activar «Mantener sesión», cerrar y reabrir la aplicación para demostrar la persistencia con Room; luego cerrar sesión y comprobar que solicita credenciales.

La aplicación necesita conectividad para sincronizar las operaciones. Los reportes se elaboran con la información consultada al backend. En todas las demostraciones deben utilizarse **cuentas, productos y cantidades ficticios**.

## Seguridad y consideraciones académicas

- Comunicación remota por **HTTPS**.
- Autenticación mediante token Bearer opaco, sujeto a vencimiento y validación en el backend.
- Almacenamiento del token local **cifrado**, con clave protegida por Android Keystore.
- Roles y permisos comprobados en el servidor.
- Solicitud de permiso de cámara solo para las funciones que lo necesitan.
- Sin contraseñas de servidor ni claves de firma almacenadas en el repositorio.
- Datos sintéticos o anonimizados; no utilizar datos comerciales ni personales reales del socio del caso.
- Alcance limitado a un **MVP académico** y a su evaluación; no implica certificación para producción.

## Documentación complementaria

- [`GUIA_MIGRACION_ROOM.md`](GUIA_MIGRACION_ROOM.md): migración de la sesión local desde DataStore a Room.
- [`GUIA_BACKEND_UNICO_Y_TOKEN.md`](GUIA_BACKEND_UNICO_Y_TOKEN.md): diseño del backend único y flujo del token.
- [`docs/CONEXION_RENDER.md`](docs/CONEXION_RENDER.md): notas de conexión y despliegue.
- [`docs/INFORME_EFT.md`](docs/INFORME_EFT.md): registro técnico y verificaciones del proyecto.

## Equipo y asignatura

**Proyecto:** MultiTienda — App Mobile de Inventario Multi-Tienda con Escaneo de Códigos  
**Asignatura:** DSY1105 — Desarrollo de Aplicaciones Móviles  
**Institución:** Duoc UC  
**Equipo:** Esteban y Javier  
**Contexto académico del caso:** ecosistema comercial de BexAI; organización en reserva  
**Año:** 2026

---

*Desarrollado como proyecto académico para demostrar desarrollo Android, arquitectura MVVM, persistencia local, integración REST, pruebas de software y distribución mediante APK firmada.*

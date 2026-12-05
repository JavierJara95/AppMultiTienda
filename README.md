# MultiTienda

Aplicación Android de inventario por sucursal. Kotlin y Jetpack Compose muestran catálogo, movimientos, conteos, reposiciones, historial y reportes según el perfil. Retrofit conecta la app con el único servicio Spring Boot. PostgreSQL en Render guarda los datos de negocio. El APK solo necesita la dirección HTTPS del servicio.

## Render

1. Abre tu base PostgreSQL existente en el panel de Render. En **Info / Connect** identifica el hostname interno, el nombre de la base, el usuario y la contraseña.
2. En el **Web Service** de MultiTienda, abre **Environment**. Conserva los valores actuales si apuntan a esa misma base. Configura:
   - `SPRING_DATASOURCE_URL=jdbc:postgresql://HOST_INTERNO:5432/NOMBRE_BASE?sslmode=require`
   - `SPRING_DATASOURCE_USERNAME=USUARIO_POSTGRES`
   - `SPRING_DATASOURCE_PASSWORD=CONTRASEÑA_POSTGRES`
   - `ADMIN_PASSWORD`: clave inicial de al menos ocho caracteres. Se usa únicamente si la tabla de cuentas está vacía.
3. El servicio y la base deben estar en la misma región para usar el host interno. Usa el entorno Docker de Render con **Root Directory** `servicio` y **Dockerfile Path** `./Dockerfile` relativo a esa raíz. Si el servicio ya estaba funcionando con su Dockerfile, conserva la configuración. El servicio escucha en `PORT`.
4. Despliega el commit actualizado y espera el estado **Live**. Spring ejecuta `schema.sql`. Conserva las cuentas existentes y crea las tablas de inventario. Si vas a importar un inventario del dispositivo, hazlo antes de registrar operaciones.
5. En el proyecto Android, abre `gradle.properties` y comprueba `MULTITIENDA_API_URL=https://appmultitienda.onrender.com/`. Sincroniza Gradle y pulsa **Run**. Repite la instalación en el segundo dispositivo. El cambio de backend y el de Android forman parte de la misma actualización.

## Datos y permisos

| Tabla | Contenido |
|---|---|
| cuentas | Usuarios, hash de contraseña, roles, privilegios y estado de la cuenta |
| sesiones | Huella SHA-256 del token, cuenta y vencimiento |
| inventario_estado | Un documento JSON de inventario compartido, con sucursales, existencias por producto, movimientos, conteos, reposiciones e historial |
| inventario_recibos | Resultado de operaciones por usuario y clave de idempotencia, para que un reintento no duplique el movimiento |
| inventario_preferencias | Sucursal elegida, filtros y borradores por usuario |

El servidor obtiene la identidad de Spring Security, comprueba rol, permiso, sucursal y versión del saldo. Ejecuta cada operación en una transacción con bloqueo de la fila compartida. Esta decisión conserva el modelo anterior del proyecto y serializa las escrituras de inventario. Los reportes se calculan a partir de esos datos. El cliente mantiene el resultado de la consulta en memoria. Al marcar «Mantener sesión en este dispositivo», Android cifra el token con AES-GCM y una clave de Android Keystore y lo guarda en Preferences DataStore. Guarda por separado el nombre recordado. El token guardado se asocia a la URL del backend. La app requiere conexión para iniciar sesión y confirmar operaciones.

## Rutas del servicio

| Método | Ruta | Acción |
|---|---|---|
| POST | /api/sesion/token | Autenticar con HTTP Basic y emitir un token opaco aleatorio de 8 horas |
| GET | /api/sesion | Validar la sesión y consultar el perfil actual |
| DELETE | /api/sesion/token | Revocar el token Bearer presentado |
| GET, POST | /api/usuarios | Listar o crear cuentas |
| GET | /api/usuarios/roles | Consultar los privilegios por rol |
| PUT, DELETE | /api/usuarios/{nombre} | Editar, desactivar, reactivar o eliminar una cuenta |
| GET | /api/inventario | Consultar el inventario visible para el usuario |
| POST | /api/inventario/movimientos | Registrar entrada o salida |
| POST | /api/inventario/conteos | Registrar conteo físico |
| POST | /api/inventario/conteos/{id}/decision | Aprobar o rechazar una diferencia |
| POST | /api/inventario/reposiciones | Solicitar reposición |
| POST | /api/inventario/sucursales/{id} | Cambiar el estado de una sucursal |
| POST | /api/inventario/catalogo?esNuevo=true o false | Crear o editar producto |
| POST | /api/inventario/catalogo/{sku}/activo?activo=true o false | Activar o desactivar producto |
| GET | /api/inventario/preferencias | Leer preferencias propias |
| PUT, DELETE | /api/inventario/preferencias/{clave} | Guardar o eliminar una preferencia |

## Trasladar datos de una instalación anterior

Si solo usaste el catálogo inicial, el backend lo crea en PostgreSQL en la primera consulta. Si registraste cambios en Room, exporta primero una copia consistente de **la instalación que contiene el inventario correcto**. Las instalaciones antiguas tenían historiales independientes.

1. Abre la versión anterior en Android Studio con el emulador original. En **App Inspection → Database Inspector**, selecciona el proceso de MultiTienda y la base `gestion_preferencias.db`. Usa **Export to file**, selecciona la base completa y el formato de base SQLite. Conserva la copia fuera del repositorio. Mantén instalada la versión anterior hasta guardar esa copia.
2. Tras el despliegue del backend y **antes de la primera escritura de inventario** en la nube, abre PowerShell en la carpeta del proyecto. Con Python 3.9 o superior ejecuta:
   ```powershell
   py -m pip install "psycopg[binary]"
   py herramientas/importar_room.py "C:\respaldos\gestion_preferencias.db"
   ```
3. Pega la **External Database URL** de la base cuando el programa la pida. La entrada es oculta. La importación lee la copia SQLite, revisa las colecciones de inventario y carga los datos en una transacción. Los recibos requieren su historial asociado. Las preferencias se vinculan a cuentas existentes con el mismo nombre. El script informa de preferencias omitidas. Si el servidor ya tiene operaciones o una importación, se detiene sin sobrescribirlas.
4. Comprueba desde dos dispositivos la cantidad de un producto conocido y el historial de un movimiento anterior. Conserva la copia hasta terminar esa comprobación. Una segunda instalación con datos distintos requiere conciliación antes de importarlos.

## Demostración y pruebas

**Backend en el PC con la base en Render.** Configura en la terminal del PC las tres variables `SPRING_DATASOURCE_*` anteriores, usando ahora el hostname **externo** con `sslmode=require`. Configura también `ADMIN_PASSWORD`. Desde `servicio` ejecuta `mvn spring-boot:run` con JDK 17 y Maven. Desde la raíz y con el emulador abierto instala la versión de prueba:
```powershell
.\gradlew.bat :app:installDebug "-PMULTITIENDA_API_URL=http://10.0.2.2:8080/"
```
Para el celular compila e instala con la URL HTTPS de Render. Los dos servicios pueden consultar la misma base en la nube.

**Prueba funcional.** Inicia sesión con una cuenta que tenga el privilegio de movimiento. Registra la entrada de dos unidades. Desde una segunda sesión consulta el mismo SKU y sucursal, actualiza y verifica el saldo y el historial. Con una cuenta sin ese privilegio verifica que no pueda registrar la entrada.

**Pruebas automatizadas.** Desde `servicio`, ejecuta `mvn verify`. Desde la raíz, ejecuta `.\gradlew.bat testDebugUnitTest`. Las pruebas instrumentadas que hacen escrituras requieren un backend de pruebas aislado, con cuentas admin, op.alameda, enc.alameda y gerencia con los permisos correspondientes, y el catálogo inicial. Pasa al runner los argumentos `backendPruebas` (misma URL de la compilación de pruebas) y `clavePrueba` de esas cuentas. Las pruebas de servidor usan H2 exclusivamente en el ámbito de test. El servicio desplegado requiere PostgreSQL.

## Demostrar la persistencia de sesión

1. Inicia sesión con «Mantener sesión en este dispositivo» marcado. Android usa usuario y clave en la petición inicial por HTTPS. Las siguientes peticiones de Retrofit llevan el encabezado `Authorization: Bearer <token>`.
2. Fuerza la detención de la app sin borrar datos. Ábrela con conexión. El ViewModel solicita restaurar la sesión, el repositorio lee el token cifrado y consulta el perfil y el inventario en el backend.
3. Pulsa «Cerrar sesión» con conexión. La app borra la copia del dispositivo y el servicio revoca el token en PostgreSQL. Al abrir de nuevo, aparece el login. Sin conexión, el cierre elimina la copia local y el token del servidor expira al cumplirse las ocho horas.
4. Repite el ingreso con la casilla desmarcada. La sesión se mantiene solo en memoria mientras vive el proceso.

Archivos para la defensa: `Tokens.java` emite, verifica y revoca; `FiltroToken.java` autentica las peticiones; `CuentasApi.kt` obtiene y envía el token; `TokenDataStore.kt` cifra y persiste; `InventarioRemoto.kt` restaura el inventario con la sesión válida; `SesionViewModel.kt` coordina la interfaz. Las cuentas y permisos se consultan en la base al validar el token. Los clientes anteriores siguen pudiendo usar HTTP Basic.

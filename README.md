# MultiTienda — EFT / Render

Aplicación Android de inventario por sucursal. Kotlin, Jetpack Compose, MVVM, DataStore y Retrofit. **La configuración predeterminada vuelve a ser la del proyecto original de Javier: `https://appmultitienda.onrender.com/`. No necesita Docker Desktop ni PostgreSQL local para ejecutar Android.**

## Ejecutar como antes

1. Abre la carpeta raíz en Android Studio y conserva el SDK/JDK del proyecto original.
2. En `gradle.properties`, comprueba `MULTITIENDA_API_URL=https://appmultitienda.onrender.com/` y `MULTITIENDA_REPORTES_URL=` (vacío).
3. Sincroniza Gradle y pulsa Run. Usa las cuentas existentes. No inicialices una base nueva ni cambies las variables de Render.
4. El login, catálogo, inventario, escáner y reportes usan el servicio existente. Los endpoints nuevos de perfil, recuperación y Swagger requieren que Render despliegue el backend actualizado de esta copia.

## Actualizar el backend existente en Render

Antes de integrar, verifica la compilación y las pruebas, respalda PostgreSQL y revisa los cambios con Javier. En el Web Service existente conserva su repositorio, región, Root Directory `servicio`, Dockerfile `./Dockerfile` y variables `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` y `ADMIN_PASSWORD`. No publiques las credenciales. Docker se usa en la infraestructura de Render, no en tu PC. El Dockerfile original no fue modificado. Al desplegar el commit actualizado, Spring ejecuta `schema.sql`, que añade dos columnas de perfil y una tabla de recuperación mediante IF NOT EXISTS, sin eliminar datos. Verifica el estado Live y Swagger en `https://appmultitienda.onrender.com/swagger-ui/index.html`. La migración y el despliegue todavía no fueron ejecutados.

## Segundo servicio: opcional, no requerido para usar la aplicación

`servicio-reportes/` conserva la implementación adicional de reportes como alternativa para la rúbrica. **Por defecto no se llama a ese servicio**: Gerencia usa el adaptador original de inventario. Si el equipo decide desplegarlo, crear otro Web Service en Render con raíz `servicio-reportes`, una base PostgreSQL separada y variables `INVENTARIO_URL` (URL HTTPS del servicio principal), `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD`. Solo después de comprobar su funcionamiento, establecer `MULTITIENDA_REPORTES_URL` con su URL HTTPS terminada en `/`. Hasta entonces la integración de dos microservicios independientes no está acreditada. No se ha creado ni desplegado ese servicio.

## Pruebas y firma

- Windows, raíz del proyecto: `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`.
- Cobertura: `.\gradlew.bat :app:jacocoTestReport :app:verificarCoberturaLogica --no-configuration-cache`. La cobertura del 80% todavía no está demostrada.
- Backend: `mvn verify` dentro de `servicio` y, opcionalmente, `servicio-reportes`. Las pruebas unitarias no requieren Docker ni una base real.
- `herramientas/firmar_release.ps1` permite generar un APK firmado con Render original y el segundo servicio opcional. No publiques el JKS ni contraseñas.
- `compose.pruebas.yaml` y `herramientas/prueba_integracion_local.py` quedan únicamente para pruebas aisladas opcionales. Para ejecutarlas contra servicios locales, sobreescribe ambas URL mediante propiedades Gradle: `-PMULTITIENDA_API_URL=http://10.0.2.2:8080/ -PMULTITIENDA_REPORTES_URL=http://10.0.2.2:8081/`. Nunca apuntes las pruebas de escritura automatizada a la base real.
- Los cambios nuevos de perfil y recuperación deben probarse primero en una base de pruebas. Las funcionalidades originales también requieren regresión manual. No hay certificación de compilación o cobertura.

## Endpoints adicionales

| Método | Ruta | Función |
|---|---|---|
| GET, PUT | `/api/mi-cuenta/perfil` | Perfil editable |
| POST | `/api/usuarios/{nombre}/recuperacion` | Código de recuperación emitido por administrador autorizado |
| POST | `/api/recuperacion/confirmar` | Recuperar contraseña sin sesión |
| GET | `/v3/api-docs` | Documentación OpenAPI |
| POST | `/api/reportes/consultas` | Solo segundo servicio opcional |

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
Para el celular compila e instala con la URL HTTPS de Render. La app usa el servicio principal existente; el servicio de reportes opcional usa su propia base.

**Prueba funcional.** Inicia sesión con una cuenta que tenga el privilegio de movimiento. Registra la entrada de dos unidades. Desde una segunda sesión consulta el mismo SKU y sucursal, actualiza y verifica el saldo y el historial. Con una cuenta sin ese privilegio verifica que no pueda registrar la entrada.

**Pruebas automatizadas.** Desde `servicio`, ejecuta `mvn verify`. Desde la raíz, ejecuta `.\gradlew.bat testDebugUnitTest`. Las pruebas instrumentadas que hacen escrituras requieren un backend de pruebas aislado, con cuentas admin, op.alameda, enc.alameda y gerencia con los permisos correspondientes, y el catálogo inicial. Pasa al runner los argumentos `backendPruebas` (misma URL de la compilación de pruebas) y `clavePrueba` de esas cuentas. Las pruebas de servidor usan H2 exclusivamente en el ámbito de test. El servicio desplegado requiere PostgreSQL.

## Demostrar la persistencia de sesión

1. Inicia sesión con «Mantener sesión en este dispositivo» marcado. Android usa usuario y clave en la petición inicial por HTTPS. Las siguientes peticiones de Retrofit llevan el encabezado `Authorization: Bearer <token>`.
2. Fuerza la detención de la app sin borrar datos. Ábrela con conexión. El ViewModel solicita restaurar la sesión, el repositorio lee el token cifrado y consulta el perfil y el inventario en el backend.
3. Pulsa «Cerrar sesión» con conexión. La app borra la copia del dispositivo y el servicio revoca el token en PostgreSQL. Al abrir de nuevo, aparece el login. Sin conexión, el cierre elimina la copia local y el token del servidor expira al cumplirse las ocho horas.
4. Repite el ingreso con la casilla desmarcada. La sesión se mantiene solo en memoria mientras vive el proceso.

Archivos para la defensa: `Tokens.java` emite, verifica y revoca; `FiltroToken.java` autentica las peticiones; `CuentasApi.kt` obtiene y envía el token; `TokenDataStore.kt` cifra y persiste; `InventarioRemoto.kt` restaura el inventario con la sesión válida; `SesionViewModel.kt` coordina la interfaz. Las cuentas y permisos se consultan en la base al validar el token. Los clientes anteriores siguen pudiendo usar HTTP Basic.

## Corrección del perfil (06-12-2026)

La versión Android y la versión de Spring Boot en Render deben corresponder al mismo commit. El perfil utiliza `GET` y `PUT /api/mi-cuenta/perfil` con el token Bearer de la sesión; los cuatro roles pueden modificar únicamente su nombre visible y correo. La cuenta y sus permisos permanecen intactos. Las cuentas previas sin nombre visible muestran su identificador hasta que lo editen. El nuevo nombre se devuelve en `/api/sesion` al volver a iniciar sesión. La migración de `schema.sql` conserva los registros existentes.

Si aparece HTTP 403 mientras el resto de la aplicación funciona, comprueba el commit desplegado en Render: una versión antigua puede no tener el endpoint. El error 401 indica que debe renovarse la sesión; 404/405 indican que la operación no está disponible en el backend. Para corregir una versión desactualizada, integra el código completo (incluida la carpeta `servicio`), despliega ese commit en el Web Service existente de Render y espera a que figure Live antes de instalar el nuevo APK. No cambies la base PostgreSQL ni sus variables; no se necesita Docker local. Si Render falla al desplegar, revisa sus logs antes de sustituir la versión estable.

Prueba de aceptación: con una cuenta de cada rol, inicia sesión, abre el perfil, cambia nombre y correo de prueba, guarda, cierra el perfil y vuelve a abrirlo. Cierra sesión y entra otra vez: deben persistir los datos y el rol original. Verifica además que una cuenta sin sesión válida no puede leer ni modificar datos y que el catálogo y stock se mantienen. Usa datos ficticios durante las pruebas. Estas pruebas de dispositivo y despliegue están pendientes de ejecución.

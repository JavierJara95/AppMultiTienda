# MultiTienda · usuarios y privilegios
Aplicación de inventario en Kotlin y Jetpack Compose. El inventario y los reportes usan Room en el dispositivo. Las cuentas se autentican por Retrofit contra un único servicio Spring Boot. Este guarda las cuentas en H2 de archivo con claves protegidas por BCrypt. Android conserva la credencial HTTP Basic solo en memoria durante la sesión. Utilizar HTTPS en la nube.

## Ejecutar en Windows
1. Instalar Docker Desktop y abrirlo. Crear un archivo de texto llamado exactamente `.env` junto a compose.yaml. Escribir `ADMIN_PASSWORD=` seguido de una contraseña propia de al menos ocho caracteres (máximo 72 bytes). Se usa al inicializar la base vacía.
2. En esa carpeta ejecutar `docker compose up --build -d`. El Dockerfile ejecuta las pruebas del servicio antes de crear la imagen. El volumen cuentas conserva la base entre reinicios.
3. Abrir la carpeta que contiene settings.gradle.kts en Android Studio. Instalar Android SDK 37 y sincronizar Gradle. Ejecutar la variante debug en el emulador. Por defecto consulta http://10.0.2.2:8080/ (el PC anfitrión).
4. Entrar como **admin** con la clave definida. Abrir el menú superior → **Usuarios**. Escribir el nombre de la cuenta y contraseña, elegir rol, marcar privilegios y guardar.
5. Crear una operadora con solo **conteo**. Cerrar sesión e ingresar con la nueva cuenta. Seleccionar la sucursal y hacer un conteo. La acción de registrar movimientos queda restringida. La gestión de usuarios requiere ADMIN con el privilegio usuarios tanto en Android como en el servicio. El supervisor se llama ENCARGADO en el código.
6. Reiniciar el contenedor y repetir el login para comprobar persistencia. Las cuentas de demostración de la versión anterior se reemplazan por cuentas creadas por el administrador. Operadores y encargados reciben SUC-01 de forma predeterminada.

## API del servicio
| Método | Ruta | Función |
|---|---|---|
| GET | /api/sesion | Autentica con HTTP Basic y entrega nombre, rol, tiendas y permisos. Credenciales inválidas producen 401. |
| GET | /api/usuarios/roles | Lista los privilegios seleccionables de cada rol. Requiere usuarios. |
| POST | /api/usuarios | Alta de cuenta con autorización. Responde 201, 400 por datos inválidos, 403 sin privilegio o 409 por nombre duplicado. |

Ejemplo de cuerpo: `{"nombre":"camila","clave":"Ejemplo-2026","rol":"OPERADOR","permisos":["conteo"]}`. Usar claves propias en el despliegue.

## Nube
Crear un servicio Docker con contexto de build **servicio/** y su Dockerfile, una instancia y un volumen persistente montado en **/data**, escribible por UID 10001. Configurar ADMIN_PASSWORD como secreto y habilitar HTTPS en el host. El servidor lee PORT (por defecto 8080). En el archivo gradle.properties de usuario o proyecto, definir MULTITIENDA_API_URL con la URL HTTPS real terminada en barra. Volver a compilar Android. Comprobar login, alta y persistencia tras reinicio. El repositorio no contiene secretos ni una URL pública provisionada.

## Pruebas
Desde servicio, ejecutar `mvn test` con JDK 17 o superior y Maven. Desde la raíz, ejecutar `.\gradlew.bat testDebugUnitTest`. Con emulador iniciado, ejecutar `.\gradlew.bat connectedDebugAndroidTest`. Las pruebas instrumentadas de inventario inyectan un autenticador de prueba para poder verificar Room independientemente de la red. La verificación de extremo a extremo usa el servicio real según los pasos anteriores.

## Organización
- app: interfaz, navegación, validaciones, estado, escáner y persistencia local de la base original.
- CuentasApi.kt: contrato Retrofit y sesión remota.
- UsuariosScreen.kt: alta y selección individual de privilegios.
- servicio: autenticación, autorización, persistencia, endpoints, pruebas y Dockerfile.

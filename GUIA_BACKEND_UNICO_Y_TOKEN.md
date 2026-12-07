# MultiTienda EFT — Backend único y persistencia de sesión

## Cambios realizados sobre `MultiTienda_EFT.zip`

- Se eliminó la carpeta **`servicio-reportes/`**: no forma parte del entregable actual.
- Se eliminó el cliente Android `gestion/repository/ReportesRemotosRepository.kt`.
- Se retiraron `BuildConfig.REPORTES_URL`, `MULTITIENDA_REPORTES_URL`, el cliente Retrofit secundario y el selector de servicios.
- `GerenciaOriginalRoot.kt` ahora crea siempre `ReportesLocales(repo)`; mantiene el `ReportesSucursalesViewModel`, los filtros y la exportación PDF/CSV.
- Se ajustaron `compose.pruebas.yaml`, el script de pruebas HTTP y la firma release para un único servicio.
- **Sin cambios** en el backend principal (`servicio/`) y las pantallas de Operador. **Actualización posterior:** el guardado del token ahora usa Room.

## Cómo funciona el login persistente — ROOM

1. El usuario se autentica contra el mismo Spring Boot en Render; el backend entrega un **token opaco**, no un JWT.
2. `SesionViewModel.kt` controla «Mantener sesión en este dispositivo» y llama a `InventarioRemoto.login(usuario, clave, recordar)`.
3. **Si recordar = true**, `InventarioRemoto.kt` llama a `TokenRoomStore.guardar(token)`. Room guarda un `SesionEntity` en `multitienda_sesion.db`; `CifradoTokenSesion.kt` cifra previamente el token con AES-GCM y Android Keystore.
4. **Si recordar = false**, `TokenRoomStore.borrar()` escribe una fila de sesión con token nulo. La contraseña no se guarda en el dispositivo.
5. Al reabrir MultiTienda, `SesionViewModel.init` llama a `repo.restaurar()`, que utiliza `TokenRoomStore.leer()`. El token solo se acepta si el backend lo valida. Un **401** borra el token; los fallos temporales de red no lo borran.
6. Cerrar sesión borra el token local e intenta revocarlo en Render; también limpia el estado en memoria.
7. Para usuarios que ya tenían DataStore, la **primera lectura** importa automáticamente el token cifrado anterior a Room y después intenta eliminarlo del archivo legado `sesion.preferences_pb`. El formato AES-GCM y la clave Keystore son compatibles. **DataStore permanece como dependencia de compatibilidad, no como almacén activo.** En una futura versión, cuando ya todos hayan actualizado, podrá retirarse.

`SesionEntity.kt`, `SesionDao.kt`, `SesionRoomDatabase.kt`, `TokenRoomStore.kt` y `CifradoTokenSesion.kt` son los archivos importantes para explicar Room en la defensa.

**Límites:** el backend expira tokens a las **8 horas**; guardar un token no prolonga su vigencia. No persiste después de borrar datos/desinstalar la aplicación. Room guarda el token para la URL `BuildConfig.API_URL`, de forma que las sesiones de entornos diferentes no se confunden.

## Prueba manual sin afectar inventario

1. Abre Android Studio y sincroniza Gradle; comprueba `MULTITIENDA_API_URL=https://appmultitienda.onrender.com/`.
2. **Si actualizas la versión con DataStore**, instala el APK nuevo sobre la misma app, sin desinstalar ni borrar sus datos; mientras el token esté vigente, debe restaurarse desde Room tras la migración automática.
3. Inicia sesión con «Mantener sesión» activado; cierra completamente la aplicación **sin cerrar sesión** y vuelve a abrir. Debe restaurarse antes del vencimiento del token.
4. Cierra sesión y vuelve a abrir: debe presentar login.
5. Repite con «Mantener sesión» desactivado: no debe restaurarse al cerrar la aplicación.
6. En **App Inspection → Database Inspector** revisa `multitienda_sesion.db`, tabla `sesiones`: verás `servidor` y un token cifrado (no el texto claro). Después del logout, `tokenCifrado` debe ser NULL.

## Prueba instrumentada de Room

Archivo: `app/src/androidTest/java/com/duoc/appmultitienda/core/data/TokenRoomInstrumentadoTest.kt`.
La prueba utiliza una **base SQLite aislada** y un token ficticio: verifica escritura cifrada, lectura después de cerrar/reabrir Room y eliminación. No necesita internet ni altera una sesión real.

En Android Studio, clic derecho → **Run** sobre `TokenRoomInstrumentadoTest.kt`. También puedes intentar:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.duoc.appmultitienda.core.data.TokenRoomInstrumentadoTest
```

Necesitas un emulador/dispositivo conectado para la prueba instrumentada.

## Comandos de comprobación (Windows, carpeta raíz)

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
mvn -f servicio/pom.xml clean verify
```

Para la prueba aislada Docker con **un solo** backend:

```powershell
docker compose -f compose.pruebas.yaml up --build -d
py herramientas/prueba_integracion_local.py
```

Requiere `ADMIN_PASSWORD` y `DB_PASSWORD` en el entorno de pruebas. **Nunca ejecutes el script de integración contra la base de Render**, ya que crea y modifica registros.

### Lo que todavía debes verificar

- Compilar el proyecto Android en Android Studio e iniciar sesión en un emulador o teléfono.
- Demostrar el reinicio y la restauración de la sesión; revisión estática de código no equivale a prueba en dispositivo.
- Consultar y exportar PDF/CSV desde Gerencia usando datos reales del backend principal.
- Ejecutar las pruebas y comprobar cobertura; no se ha certificado el 80%.
- Generar el APK firmado con la clave privada de entrega.

Este cambio no requiere crear otra base de datos ni hacer un nuevo despliegue por haber eliminado `servicio-reportes/`. Solo si el backend principal desplegado está desactualizado respecto de tu código será necesario actualizarlo por separado.

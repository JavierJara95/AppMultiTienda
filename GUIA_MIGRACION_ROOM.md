# MultiTienda EFT — Migración de sesión de DataStore a Room

## Qué cambió

- El almacenamiento local **principal** ahora es Room 2.8.5 (SQLite): `SesionEntity`, `SesionDao`, `SesionRoomDatabase` y `TokenRoomStore`.
- El token se cifra con AES-GCM y una clave Android Keystore antes de guardarse; **Room no cifra automáticamente las bases de datos**.
- `InventarioRemoto` ahora utiliza `TokenRoomStore`, conservando `login`, `restaurar`, `logout`, permisos y conexión con Render.
- Solo se conserva `TokenDataStoreLegado.kt` y la dependencia DataStore **temporalmente para migrar instalaciones antiguas sin perder la sesión**. El código nuevo **nunca escribe un token nuevo en DataStore**. Después de confirmar que todas las instalaciones han migrado, se podrá retirar esa compatibilidad.
- No se modificó `servicio/`: sigue existiendo **un solo microservicio**. Inventario y usuarios siguen en PostgreSQL de Render. Tampoco se modificaron las pantallas Operador ni Gerencia.

## Dónde mirar en Android Studio

- `app/src/main/java/com/duoc/appmultitienda/core/data/SesionEntity.kt`: estructura de la tabla `sesiones`.
- `.../SesionDao.kt`: consultas SQL, insert/replace.
- `.../SesionRoomDatabase.kt`: instancia SQLite.
- `.../CifradoTokenSesion.kt`: cifrado AES-GCM y clave Android Keystore.
- `.../TokenRoomStore.kt`: guardar, leer y borrar, e importación de la sesión legada.
- `.../InventarioRemoto.kt`: llamadas al almacenamiento Room al hacer login, restaurar y cerrar sesión.
- `.../TokenDataStoreLegado.kt`: compatibilidad con una versión anterior (solo lectura/limpieza).

## Instalación

1. Realiza una copia del proyecto actual y conserva el ZIP original.
2. Abre el proyecto actualizado en Android Studio, sincroniza Gradle y ejecuta `Build → Make Project`.
3. En una instalación previa: **no desinstales ni borres datos de la app antes de actualizar**, ya que se perdería el token existente.
4. Si la aplicación estaba abierta con un token vigente y «Mantener sesión» activado, tras instalar encima de la versión anterior debería restaurarse al iniciarla.
5. Para un ensayo limpio, inicia sesión de nuevo con «Mantener sesión» activado, cierra la app sin cerrar sesión y reábrela. Luego cierra sesión y repite la prueba.
6. Abre Database Inspector y revisa `multitienda_sesion.db` → `sesiones`: solo hay datos locales de sesión cifrados. Los datos oficiales de inventario siguen en Render.

## Comandos (Windows, en la carpeta principal)

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest
.\gradlew.bat :app:connectedDebugAndroidTest
mvn -f servicio/pom.xml clean verify
```

> La prueba de Room es instrumentada: requiere un dispositivo o emulador encendido.
> Para el comando Maven utiliza Java 21, no Java 25, pues el plugin Kotlin del backend no reconoce Java 25.

## Cómo explicar Room en la defensa

- **Entity** = una fila de SQLite (`servidor`, `tokenCifrado`). Una fila con token nulo evita resucitar un token antiguo tras cerrar sesión.
- **DAO** = interfaz que permite leer e insertar la sesión con `suspend`.
- **Database** = punto de entrada a SQLite, creado con `Room.databaseBuilder`.
- **Repository/Store** = `TokenRoomStore`, responsable de guardar, recuperar y borrar el token; separa persistencia de la interfaz.
- **ViewModel** = `SesionViewModel`, controla el estado del login y pide al repositorio la restauración.
- **Keystore** = proporciona la clave criptográfica no exportable; Room por sí solo no cifra el contenido.

## Límites y pruebas pendientes

- La compilación de Android y las pruebas instrumentadas **deben ejecutarse en tu Android Studio**; no se verificaron en un emulador aquí.
- Room no prolonga las 8 horas de validez del token ni permite conectarse sin Internet: el backend debe verificar el token.
- La copia cifrada antigua se intenta borrar tras migrarla. Si no se pudiera borrar por un error de almacenamiento, la fila Room tiene prioridad y evita reimportaciones.
- No cambiar la URL del backend entre prueba y defensa, salvo que se quiera iniciar sesión de nuevo para ese entorno.
- No publicar la base SQLite, tokens, credenciales o claves de firma en el repositorio.

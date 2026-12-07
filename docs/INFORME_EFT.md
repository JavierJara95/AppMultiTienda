# Corrección de conexión — 6 de diciembre de 2026

- Se restaura Render como destino predeterminado (`https://appmultitienda.onrender.com/`).
- El segundo servicio se eliminó del entregable; Gerencia usa siempre el backend principal con `ReportesLocales`.
- Docker local es opcional, no necesario para ejecutar Android. Se conserva el Dockerfile original de Render.
- Los cambios de perfil, recuperación y Swagger requieren desplegar el backend principal actualizado. No se ha cambiado GitHub ni Render ni la base existente. La migración aditiva debe probarse y respaldarse antes de desplegar.
- La compilación, los tests, la cobertura y la integración siguen pendientes de comprobación. No se puede declarar el 100% de la rúbrica; el único servicio propio es `servicio/` y su despliegue debe comprobarse.

---

## Registro de la versión anterior (configuración local supersedida)

# MultiTienda — informe técnico de preparación EFT DSY1105

**Base:** ZIP AppMultiTienda-master (2), commit b69628437a11d0ea5420b338aa4c27e3b484c3ca. Copia independiente; no se modificó GitHub, Render ni ninguna base real. No es una certificación de funcionamiento al 100%.

## Estado verificable

- Revisión estática del código original y de las modificaciones.
- 20 comprobaciones ejecutadas con Kotlin/JVM sobre validadores, permisos y reglas de inventario: 20 aprobadas. Evidencia: `comprobacion-logica.log`. No son los tests Gradle/JUnit completos.
- Android: 10 clases y 47 métodos `@Test` en `app/src/test`. Backend principal: 6 clases y 23 métodos `@Test`. La cantidad de pruebas corresponde solo a Android y al backend principal; verificar total tras los cambios. Total previo: 70 casos declarados, no ejecutados en conjunto. Se conservaron las pruebas instrumentadas originales.
- Intento de Gradle `:app:testDebugUnitTest :app:assembleDebug --no-daemon`: falló antes de compilar porque DNS no pudo resolver `services.gradle.org`. Evidencia: `gradle-intento.log`.
- No hay Maven, Android SDK/emulador ni Docker disponibles en el entorno de revisión. No se ejecutó la aplicación, PostgreSQL, Swagger, integración HTTP, cámara ni JaCoCo; no se generó APK. No afirmar que los tests pasan o que la cobertura es 80% hasta obtener los informes reales.

## Cambios implementados

| Área | Evidencia en código | Estado |
|---|---|---|
| Perfil propio | `PerfilController.java`, `PerfilCard.kt`, `CuentaViewModel.kt` | Implementado; falta prueba HTTP y visual |
| Recuperación sin sesión | `RecuperacionController.java`, `RecuperarClaveDialog.kt`, `AdministrarUsuariosScreen.kt` | Implementado; falta prueba HTTP y visual |
| Cambio de clave | `UsuariosApp.java`, `CambiarClaveCard.kt`, `CuentaValidator.kt` | Validación separada y revocación de sesiones; falta prueba completa |
| Registro | `UsuariosScreen.kt`, `UsuariosApp.java` | Se conserva registro por administrador; no hay autoasignación de privilegios |
| Roles | `Rutas.kt`, `Permisos.java`, `FiltroToken.java` | Se conservan ADMIN, OPERADOR, ENCARGADO, GERENCIA; falta prueba completa |
| Persistencia | `TokenRoomStore.kt`, `SesionRoomDatabase.kt`, `Tokens.java`, `schema.sql` | Room con token cifrado y PostgreSQL; falta prueba de reinicio |
| Catálogo | `CatalogoValidator.kt`, `CatalogoProductosScreen.kt` | Validación por campo desacoplada; se conserva alta, edición y baja lógica |
| Escáner/stock | `ScannerScreen.kt`, `OperadorViewModel.kt`, `Operaciones.kt` | Se conserva código original, se amplían pruebas del ViewModel; falta cámara real |
| Microservicios | `servicio/`, `compose.pruebas.yaml` | Un solo backend propio con PostgreSQL. Gerencia consume su inventario y genera PDF/CSV en Android; falta comprobar ejecución |
| Open-Meteo | `ClimaPublicoApi.kt`, `ClimaExternoCard.kt` | Original conservado; falta prueba con Internet |
| Swagger | `OpenApiConfig.java` | Configuración agregada en ambos; falta ejecución |
| Cobertura | `app/build.gradle.kts` | Reporte y umbral del 80% de líneas de lógica configurados; resultado desconocido |
| Firma | `app/build.gradle.kts`, `herramientas/firmar_release.ps1` | Configuración preparada; APK y JKS deben generarse y verificarse |

Decisiones: recuperación asistida mediante código de 256 bits, hash vinculado a la clave vigente, 30 minutos y un uso; no se agrega SMTP ni se inventan correos. El administrador verifica identidad y entrega el código por un canal privado. El perfil modifica nombre visible y correo de contacto, no identificador ni rol. Se conserva el backend principal del inventario; los informes de Gerencia consultan su inventario y se exportan como PDF/CSV desde Android. El token es opaco, no JWT; dura ocho horas. La casilla de sesión persistente no modifica su caducidad. El entorno local se separa de Render para evitar cambios en datos reales. No se publican secretos de firma.

## Rúbrica del encargo (20% del EFT)

| Indicador | Peso | Evidencia / situación |
|---|---:|---|
| IE1.3.1 POO | 10% | Interfaces `InventarioGateway`, `CuentaRepository`, `ReportesSucursalesRepository`; implementaciones concretas y ViewModels. Inspección estática. |
| IE2.3.1 Modularidad y persistencia | 10% | MVVM por capas, Room con token cifrado y PostgreSQL. Falta prueba real. |
| IE2.3.2 Colaboración | 10% | GitHub original existe; la actividad de cada estudiante y Trello deben demostrarse realmente. |
| IE2.4.1 Recursos nativos | 15% | CameraX/ML Kit y Storage Access Framework para CSV/PDF; verificar ambos en dispositivo. |
| IE3.1.1 Frontend | 15% | Flujos originales preservados y nuevas pantallas conectadas; verificar navegación, cuatro roles y validaciones. |
| IE3.1.2 Backend | 20% | Un backend propio, PostgreSQL y contratos REST; comprobar compilación, despliegue local/remoto y CRUD. |
| IE3.1.3 API externa | 5% | Open-Meteo vía Retrofit; verificar visualización y manejo de red. |
| IE3.2.1 Pruebas | 10% | 47 tests Android declarados y JaCoCo; falta ejecución y demostrar ≥80% de líneas de lógica. |
| IE3.3.1 APK | 5% | Firma configurada; falta APK release firmado y validado. |

No se asigna una nota ni un porcentaje de cumplimiento sin evidencia de ejecución.

## Prueba manual obligatoria (usar base aislada)

1. Levantar el backend principal de prueba siguiendo `README.md`. Abrir Android Studio y ejecutar debug.
2. Iniciar como admin, crear cuentas operador, encargado y gerencia con privilegios. Verificar que cada una tenga navegación y permisos distintos. Probar credenciales incorrectas.
3. Operador: Perfil → cambiar contraseña. Usar clave actual incorrecta: debe rechazarla. Ingresar clave nueva y confirmación válida: debe cerrar sesión. Probar clave antigua (rechazo), nueva (aceptación).
4. Admin: Administrar usuarios → Emitir código de recuperación para una cuenta ficticia. Cerrar sesión. Login → ¿Olvidaste tu contraseña? Ingresar código y nueva clave. Repetir código (rechazo). Entrar con nueva contraseña.
5. Perfil: ingresar nombre visible y correo ficticio. Guardar y volver a entrar; los datos deben persistir. Probar campos inválidos.
6. Mantener sesión: marcar casilla, cerrar completamente app y reabrir. Debe restaurar antes del vencimiento. Cerrar sesión y reabrir: debe pedir login. Desmarcar casilla y forzar detención: debe pedir login. Comprobar vencimiento en entorno de pruebas; no hace falta esperar ocho horas si se vence manualmente el registro en la BD de pruebas.
7. Admin: Catálogo → registrar SKU, código de barras numérico (8–14 dígitos), nombre, categoría, unidad, ubicación, mínimo y sucursal Alameda. Nuevo saldo = 0. Editar nombre. Intentar duplicar SKU/código (rechazo). No eliminar físicamente productos con historial.
8. Operador: seleccionar Alameda, abrir escáner, permitir cámara, escanear código impreso del producto. Ver ficha. Probar código inexistente y permiso rechazado. Alternativa ingreso manual no sustituye prueba de cámara.
9. Registrar entrada de 5 unidades, luego salida de 2. Confirmar saldo = 3, revisar comprobante e historial. Intentar salida de 4 (rechazo). Ingresar con otra sesión y actualizar: mismo saldo. Simular pérdida de red y comprobar mensaje y reintento sin duplicación.
10. Encargado: realizar conteo, resolver diferencia y solicitar reposición. Probar valores inválidos. Admin: cambiar estado de sucursal con cuenta de prueba.
11. Gerencia: actualizar reporte de movimientos; filtrar sucursal; verificar los movimientos del paso 9. Exportar CSV y PDF vía selector nativo; abrir los archivos. No debe tener acceso a administración.
12. Perfil/gerencia: verificar clima de Santiago y actualización. Simular pérdida de red sin afectar inventario.
13. Ejecutar `python herramientas/prueba_integracion_local.py` (prueba HTTP de integración en localhost exclusivamente). Capturar resultados. Ejecutar JUnit, cobertura y firma según README.

## Defensa (80% del EFT)

| Indicador | Peso | Demostración |
|---|---:|---|
| IE1.3.1 | 4% | Error de contraseña y red; localizar `CuentaViewModel.ejecutar` y `InventarioRemoto.llamada`. |
| IE2.3.1 | 5% | `TokenRoomStore.guardar/leer/borrar`; demostrar reinicio y logout. |
| IE2.3.2 | 5% | Explicar flujo Screen → StateFlow → ViewModel → Repository → Retrofit → REST → PostgreSQL. |
| IE2.4.1 | 5% | Manifest CAMERA, solicitud de permiso y selector SAF sin permiso de almacenamiento general. |
| IE2.4.2 | 5% | Escanear código real y guardar CSV/PDF. |
| IE3.1.1 | 5% | Diseño Material 3, navegación por rol, validaciones por campo y animación `Tarjeta`. |
| IE3.1.2 | 7% | Swagger del backend principal, controladores, tablas, token opaco, filtros y permisos. |
| IE3.1.3 | 12% | Practicar crear un formulario pequeño con modelo, ViewModel, StateFlow, validación y feedback. |
| IE3.1.4 | 20% | Practicar agregar Card, Button y campo validado; explicar impacto en backend si se modifica lógica de negocio. |
| IE3.2.1 | 5% | Explicar JUnit, MockK, AAA, coEvery/coVerify y diferencia con integración. |
| IE3.2.2 | 15% | Ejecutar tests reales; docente indicó cuatro componentes con 2–3 casos cada uno. |
| IE3.3.1 | 5% | Mostrar APK firmado, `apksigner`, JKS local y Gradle. |
| IE3.3.2 | 7% | Mostrar commits propios y tareas reales en Trello. |

Priorizar ejecución de la app, pruebas y práctica de cambios en vivo. La defensa prohíbe IA y materiales externos; usar esta guía solo para preparación. El formulario individual y la entrega AVA dependen de cada estudiante. No modificar el repositorio después del plazo oficial.

## Bloqueos pendientes antes de certificar

- Ejecutar Gradle y corregir errores que aparezcan. Verificar ruta real de clases/ejecución JaCoCo para la versión AGP instalada; el script falla explícitamente si no encuentra datos. Añadir casos según ramas descubiertas hasta medir ≥80%. No confundir 47 casos declarados con cobertura.
- Ejecutar `mvn verify` en `servicio` o las compilaciones de Docker. Probar con PostgreSQL real de pruebas.
- Desplegar el backend principal en HTTPS remoto y comprobarlos desde celular; probar Swagger.
- Ejecutar escáner, exportación, navegación, perfil y recuperación en dispositivo; verificar los resultados visuales.
- Generar APK release firmado con clave de entrega; comprobar instalación y login contra entorno remoto de pruebas. Guardar el JKS de forma privada y acordar con profesor la entrega segura de evidencia, sin publicar secretos.
- Completar autoría y evidencias reales: GitHub/Trello/AVA. La plantilla PPT Hito 3 original requiere completar nombres, contexto del socio formador, capturas reales y métricas verificables; no se inventaron.

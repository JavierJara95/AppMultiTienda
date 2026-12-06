package com.duoc.appmultitienda.core.ui

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.duoc.appmultitienda.core.data.*
import kotlinx.coroutines.launch
import retrofit2.HttpException

@Composable
fun AdministrarUsuariosScreen(
    usuarioActual: String,
    onClavePropiaRestablecida: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var filas by remember { mutableStateOf(emptyList<CuentaResumen>()) }
    var roles by remember { mutableStateOf(emptyMap<String,List<String>>()) }
    var edicion by remember { mutableStateOf<CuentaResumen?>(null) }
    var borrar by remember { mutableStateOf<CuentaResumen?>(null) }
    var codigoRecuperacion by remember { mutableStateOf<CodigoRecuperacion?>(null) }
    var destinatarioCodigo by remember { mutableStateOf("") }
    var confirmarCodigo by remember { mutableStateOf<CuentaResumen?>(null) }
    var restablecer by remember { mutableStateOf<CuentaResumen?>(null) }
    var nuevaClave by remember { mutableStateOf("") }
    var confirmarClave by remember { mutableStateOf("") }
    var errorClave by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf("") }
    fun ejecutar(accion: suspend () -> Unit) {
        if (ocupado) return
        ocupado = true
        mensaje = ""
        scope.launch {
            try { accion() }
            catch(e: HttpException) {
                mensaje = when(e.code()) {
                    409 -> "Debe quedar un administrador activo con permiso de usuarios."
                    401,403 -> "No cuentas con permisos para realizar esto"
                    404 -> "La cuenta ya no existe. Actualiza la lista."
                    else -> "El servidor rechazó la operación."
                }
            } catch(e: java.io.IOException) { mensaje = "No se pudo confirmar la operación. Actualiza la lista." }
            finally { ocupado = false }
        }
    }
    fun cargar() = ejecutar {
        roles = CuentasRemotas.roles()
        filas = CuentasRemotas.listar()
    }
    LaunchedEffect(Unit) { cargar() }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {
            Text("Administrar usuarios", style=MaterialTheme.typography.headlineSmall)
            TextButton({ cargar() }, enabled=!ocupado) { Text("Actualizar lista") }
            if (ocupado) LinearProgressIndicator()
            if (mensaje.isNotEmpty()) Text(mensaje)
        }
        items(filas, key={it.nombre}) { cuenta ->
            Tarjeta {
                Text(cuenta.nombre, style=MaterialTheme.typography.titleMedium)
                Text(cuenta.rol + if (cuenta.activa) " · Activa" else " · Inactiva")
                Row {
                    TextButton({ edicion=cuenta }, enabled=!ocupado) { Text("Editar") }
                    TextButton({ borrar=cuenta }, enabled=!ocupado) { Text("Eliminar") }
                    TextButton(onClick = {
                        nuevaClave = ""
                        confirmarClave = ""
                        errorClave = ""
                        restablecer = cuenta
                    }, enabled = !ocupado) { Text("Cambiar clave") }
                }
                TextButton(onClick = { confirmarCodigo = cuenta }, enabled = !ocupado && cuenta.activa) { Text("Emitir código de recuperación") }
            }
        }
    }
    confirmarCodigo?.let { cuenta ->
        AlertDialog(onDismissRequest = { confirmarCodigo = null }, title = { Text("Verificar identidad") },
            text = { Text("Emite el código solo si verificaste la identidad de ${cuenta.nombre}. Entrégalo por un canal privado. Reemplazará cualquier código previo.") },
            confirmButton = { TextButton(onClick = { confirmarCodigo = null; ejecutar {
                destinatarioCodigo = cuenta.nombre
                codigoRecuperacion = CuentasRemotas.emitirRecuperacion(cuenta.nombre)
            } }, enabled = !ocupado) { Text("Identidad verificada") } },
            dismissButton = { TextButton(onClick = { confirmarCodigo = null }) { Text("Cancelar") } })
    }
    codigoRecuperacion?.let { codigo ->
        AlertDialog(onDismissRequest = { codigoRecuperacion = null }, title = { Text("Código para $destinatarioCodigo") },
            text = { Column { Text("Válido por ${codigo.minutos} minutos. Un solo uso."); androidx.compose.foundation.text.selection.SelectionContainer { Text(codigo.codigo) } } },
            confirmButton = { TextButton(onClick = { codigoRecuperacion = null }) { Text("Cerrar") } })
    }
    edicion?.let { cuenta ->
        AlertDialog(onDismissRequest={ edicion=null }, title={ Text("Editar " + cuenta.nombre) },
            text={ Column(Modifier.verticalScroll(rememberScrollState())) {
                Row { Checkbox(cuenta.activa,{ edicion=cuenta.copy(activa=it) }); Text("Cuenta activa") }
                Text("Rol")
                roles.keys.sorted().forEach { rol ->
                    Row { RadioButton(cuenta.rol==rol,{ if (rol!=cuenta.rol) edicion=cuenta.copy(rol=rol,permisos=emptySet()) }); Text(rol) }
                }
                Text("Permisos")
                roles[cuenta.rol].orEmpty().forEach { permiso ->
                    Row { Checkbox(permiso in cuenta.permisos,{ marcado ->
                        edicion=cuenta.copy(permisos=if(marcado) cuenta.permisos+permiso else cuenta.permisos-permiso)
                    }); Text(permiso) }
                }
            } }, confirmButton={TextButton({
                edicion=null
                ejecutar {
                    CuentasRemotas.editar(cuenta)
                    filas=filas.map { if(it.nombre==cuenta.nombre) cuenta else it }
                    mensaje="Cambios guardados."
                }
            },enabled=cuenta.permisos.isNotEmpty()){Text("Guardar")}},
            dismissButton={TextButton({edicion=null}){Text("Cancelar")}})
    }
    // Admin puede fijar una nueva clave sin conocer la anterior.
    // La contraseña nunca se recibe del servidor ni se muestra al abrir el diálogo.
    restablecer?.let { cuenta ->
        AlertDialog(
            onDismissRequest = { if (!ocupado) restablecer = null },
            title = { Text("Contraseña de ${cuenta.nombre}") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Se invalidarán las sesiones activas de esta cuenta.")
                    CampoContrasena(
                        valor = nuevaClave,
                        onValor = { nuevaClave = it; errorClave = "" },
                        etiqueta = "Nueva contraseña", habilitado = !ocupado
                    )
                    CampoContrasena(
                        valor = confirmarClave,
                        onValor = { confirmarClave = it; errorClave = "" },
                        etiqueta = "Confirmar contraseña", habilitado = !ocupado
                    )
                    if (errorClave.isNotBlank()) {
                        Text(errorClave, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !ocupado, onClick = {
                    errorClave = when {
                        nuevaClave.isBlank() || nuevaClave.length < 8 ||
                            nuevaClave.toByteArray(Charsets.UTF_8).size > 72 ->
                            "La contraseña debe tener al menos 8 caracteres y máximo 72 bytes."
                        nuevaClave != confirmarClave -> "Las contraseñas no coinciden."
                        else -> ""
                    }
                    if (errorClave.isNotBlank()) return@TextButton
                    ocupado = true
                    scope.launch {
                        try {
                            CuentasRemotas.restablecerClave(cuenta.nombre, nuevaClave)
                            nuevaClave = ""
                            confirmarClave = ""
                            restablecer = null
                            if (cuenta.nombre == usuarioActual) {
                                onClavePropiaRestablecida()
                            } else {
                                mensaje = "Contraseña actualizada para ${cuenta.nombre}. Sesiones cerradas."
                            }
                        } catch (e: HttpException) {
                            errorClave = when (e.code()) {
                                400 -> "Contraseña no válida."
                                401, 403 -> "Sesión vencida o falta permiso de administrador."
                                404 -> "Cuenta inexistente o falta desplegar el backend actualizado en Render."
                                else -> "No se pudo actualizar la contraseña (HTTP ${e.code()})."
                            }
                        } catch (_: java.io.IOException) {
                            errorClave = "Sin conexión. No se pudo confirmar el cambio."
                        } finally {
                            ocupado = false
                        }
                    }
                }) { Text(if (ocupado) "Actualizando…" else "Guardar contraseña") }
            },
            dismissButton = {
                TextButton(enabled = !ocupado, onClick = { restablecer = null }) { Text("Cancelar") }
            }
        )
    }
    borrar?.let { cuenta ->
        AlertDialog(onDismissRequest={borrar=null},title={Text("Eliminar usuario")},
            text={Text("¿Eliminar definitivamente la cuenta de " + cuenta.nombre + "?")},
            confirmButton={TextButton({
                borrar=null
                ejecutar {
                    CuentasRemotas.eliminar(cuenta.nombre)
                    filas=filas.filterNot { it.nombre==cuenta.nombre }
                    mensaje="Cuenta eliminada."
                }
            }){Text("Eliminar")}},dismissButton={TextButton({borrar=null}){Text("Cancelar")}})
    }
}

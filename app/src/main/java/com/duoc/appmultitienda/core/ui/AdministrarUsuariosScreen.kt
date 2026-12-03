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
fun AdministrarUsuariosScreen() {
    val scope = rememberCoroutineScope()
    var filas by remember { mutableStateOf(emptyList<CuentaResumen>()) }
    var roles by remember { mutableStateOf(emptyMap<String,List<String>>()) }
    var edicion by remember { mutableStateOf<CuentaResumen?>(null) }
    var borrar by remember { mutableStateOf<CuentaResumen?>(null) }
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
                }
            }
        }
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

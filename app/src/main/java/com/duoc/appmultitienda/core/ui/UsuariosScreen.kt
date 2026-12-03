package com.duoc.appmultitienda.core.ui

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.duoc.appmultitienda.core.data.*
import kotlinx.coroutines.launch
import retrofit2.HttpException

@Composable
fun UsuariosScreen() {
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var opciones by remember { mutableStateOf(emptyMap<String,List<String>>()) }
    var nombre by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var rol by remember { mutableStateOf("OPERADOR") }
    var permisos by remember { mutableStateOf(emptySet<String>()) }
    var mensaje by remember { mutableStateOf("") }
    var ocupado by remember { mutableStateOf(false) }
    var intento by remember { mutableIntStateOf(0) }
    LaunchedEffect(intento) {
        try { opciones = CuentasRemotas.roles(); mensaje = "" }
        catch (e: java.io.IOException) { mensaje = "No se pudo conectar." }
        catch (e: HttpException) {
            if (e.code() == 403) contexto.avisarPermisoDenegado()
            mensaje = "No se pudieron cargar los permisos."
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Crear usuario", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(nombre,{ nombre=it }, enabled=!ocupado, label={Text("Usuario (minúsculas)")}, singleLine=true)
        OutlinedTextField(clave,{ clave=it }, enabled=!ocupado, label={Text("Contraseña (mínimo 8 caracteres)")},
            singleLine=true, visualTransformation=PasswordVisualTransformation())
        opciones.keys.sorted().forEach { tipo ->
            Row { RadioButton(rol==tipo, { rol=tipo; permisos=emptySet() }, enabled=!ocupado); Text(tipo) }
        }
        Text("Privilegios de la cuenta")
        opciones[rol].orEmpty().forEach { permiso ->
            Row { Checkbox(permiso in permisos, { marcado ->
                permisos = if(marcado) permisos + permiso else permisos - permiso
            }, enabled=!ocupado); Text(permiso.replaceFirstChar { it.uppercase() }) }
        }
        if(mensaje.isNotEmpty()) Text(mensaje)
        if(opciones.isEmpty()) TextButton({ intento++ }) { Text("Recargar permisos") }
        Button(enabled=!ocupado && permisos.isNotEmpty(), onClick={
            if(!nombre.matches(Regex("[a-z0-9._-]{3,40}"))) mensaje="Usa 3 a 40 letras minúsculas, números o . _ -"
            else if(clave.length<8 || clave.toByteArray().size>72) mensaje="Revisa la longitud de la contraseña."
            else {
                ocupado=true
                scope.launch {
                    try {
                        CuentasRemotas.crear(Alta(nombre,clave,rol,permisos))
                        mensaje="Cuenta creada: $nombre"; nombre=""; clave=""; permisos=emptySet()
                    } catch(e: HttpException) {
                        mensaje=when(e.code()){409 -> "Ese usuario ya existe.";403 -> { contexto.avisarPermisoDenegado(); "" };else -> "El servidor rechazó la solicitud."}
                    } catch(e: java.io.IOException){ mensaje="No se pudo confirmar la creación." }
                    finally { ocupado=false }
                }
            }
        }) { Text("Crear cuenta") }
    }
}

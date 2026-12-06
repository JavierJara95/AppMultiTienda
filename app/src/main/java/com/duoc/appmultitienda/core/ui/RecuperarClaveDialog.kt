package com.duoc.appmultitienda.core.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.duoc.appmultitienda.core.data.CuentaRepositoryRemoto
import com.duoc.appmultitienda.core.viewmodel.CuentaViewModel
import com.duoc.appmultitienda.vmFactory

@Composable
fun RecuperarClaveDialog(usuario: String, cerrar: () -> Unit) {
    val vm: CuentaViewModel = viewModel(key = "recuperar", factory = vmFactory { CuentaViewModel(CuentaRepositoryRemoto) })
    val s by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.limpiar(); vm.editarClave(usuario = usuario) }
    fun salir() { vm.limpiar(); cerrar() }
    AlertDialog(onDismissRequest = { if (!s.ocupado) salir() }, title = { Text("Recuperar contraseña") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!s.exito) {
                Text("Solicita al administrador un código de recuperación tras verificar tu identidad. Vence en 30 minutos y solo se usa una vez.")
                OutlinedTextField(s.usuario, { vm.editarClave(usuario = it) }, label = { Text("Usuario") }, singleLine = true,
                    enabled = !s.ocupado, isError = "usuario" in s.errores, modifier = Modifier.fillMaxWidth(),
                    supportingText = { s.errores["usuario"]?.let { Text(it) } })
                CampoContrasena(s.codigo, { vm.editarClave(codigo = it) }, "Código de recuperación", habilitado = !s.ocupado, esError = "codigo" in s.errores)
                s.errores["codigo"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                CampoContrasena(s.nueva, { vm.editarClave(nueva = it) }, "Nueva contraseña", habilitado = !s.ocupado, esError = "nueva" in s.errores)
                s.errores["nueva"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                CampoContrasena(s.confirmar, { vm.editarClave(confirmar = it) }, "Confirmar contraseña", habilitado = !s.ocupado, esError = "confirmar" in s.errores)
                s.errores["confirmar"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
            s.mensaje?.let { Text(it, color = if (s.exito) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
            if (s.ocupado) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }, confirmButton = {
        TextButton(onClick = { if (s.exito) salir() else vm.recuperar() }, enabled = !s.ocupado) {
            Text(if (s.exito) "Volver al inicio de sesión" else "Restablecer")
        }
    }, dismissButton = { if (!s.exito) TextButton(onClick = { salir() }, enabled = !s.ocupado) { Text("Cancelar") } })
}

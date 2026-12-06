package com.duoc.appmultitienda.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.duoc.appmultitienda.core.data.CuentaRepositoryRemoto
import com.duoc.appmultitienda.core.viewmodel.CuentaViewModel
import com.duoc.appmultitienda.vmFactory

@Composable
fun PerfilCard(usuario: String) {
    val vm: CuentaViewModel = viewModel(key = "perfil:$usuario", factory = vmFactory { CuentaViewModel(CuentaRepositoryRemoto) })
    val s by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(usuario) { vm.limpiar(); vm.cargarPerfil() }
    DisposableEffect(vm) { onDispose { vm.limpiar() } }
    Tarjeta {
        Text("Editar mi perfil", style = MaterialTheme.typography.titleMedium)
        Text("La cuenta y el rol no se modifican desde el perfil.")
        if (!s.perfilCargado) {
            if (s.ocupado) LinearProgressIndicator(Modifier.fillMaxWidth())
            else TextButton(onClick = vm::cargarPerfil) { Text("Reintentar carga del perfil") }
        } else {
            OutlinedTextField(s.perfil.nombreVisible, { vm.editarPerfil(nombre = it) }, Modifier.fillMaxWidth(),
                enabled = !s.ocupado, label = { Text("Nombre visible") }, singleLine = true,
                isError = "nombre" in s.errores, supportingText = { s.errores["nombre"]?.let { Text(it) } })
            OutlinedTextField(s.perfil.correo, { vm.editarPerfil(correo = it) }, Modifier.fillMaxWidth(),
                enabled = !s.ocupado, label = { Text("Correo de contacto") }, singleLine = true,
                isError = "correo" in s.errores, supportingText = { s.errores["correo"]?.let { Text(it) } })
            Principal("Guardar perfil", enabled = !s.ocupado, busy = s.ocupado, onClick = vm::guardarPerfil)
        }
        s.mensaje?.let { Text(it, color = if (s.exito) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
    }
}

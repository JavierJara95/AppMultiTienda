package com.duoc.appmultitienda.core.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.duoc.appmultitienda.core.data.CuentaRepositoryRemoto
import com.duoc.appmultitienda.core.viewmodel.CuentaViewModel
import com.duoc.appmultitienda.vmFactory

/** Validación y operaciones asíncronas fuera de la UI. */
@Composable
fun CambiarClaveCard(usuario: String, alCompletar: () -> Unit) {
    val vm: CuentaViewModel = viewModel(key = "cambio-clave:$usuario", factory = vmFactory { CuentaViewModel(CuentaRepositoryRemoto) })
    val s by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(usuario) { vm.limpiar() }
    DisposableEffect(vm) { onDispose { vm.limpiar() } }
    LaunchedEffect(s.exito, s.ocupado) { if (s.exito && !s.ocupado) { vm.limpiar(); alCompletar() } }
    Tarjeta {
        Text("Cambiar mi contraseña", style = MaterialTheme.typography.titleMedium)
        CampoContrasena(s.actual, { vm.editarClave(actual = it) }, "Contraseña actual", habilitado = !s.ocupado, esError = "actual" in s.errores)
        s.errores["actual"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        CampoContrasena(s.nueva, { vm.editarClave(nueva = it) }, "Contraseña nueva (mínimo 8 caracteres)", habilitado = !s.ocupado, esError = "nueva" in s.errores)
        s.errores["nueva"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        CampoContrasena(s.confirmar, { vm.editarClave(confirmar = it) }, "Confirmar contraseña nueva", habilitado = !s.ocupado, esError = "confirmar" in s.errores)
        s.errores["confirmar"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        s.mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Principal("Actualizar contraseña", enabled = !s.ocupado, busy = s.ocupado, onClick = vm::cambiar)
    }
}

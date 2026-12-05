package com.duoc.appmultitienda.core.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.duoc.appmultitienda.core.data.CuentasRemotas
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

/** Formulario real: la clave actual se verifica en Spring Boot, no en Android. */
@Composable
fun CambiarClaveCard(alCompletar: () -> Unit) {
    var claveActual by remember { mutableStateOf("") }
    var claveNueva by remember { mutableStateOf("") }
    var confirmacion by remember { mutableStateOf("") }
    var mensaje by remember { mutableStateOf("") }
    var cargando by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Tarjeta {
        Text("Cambiar mi contraseña", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            claveActual, { claveActual = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Contraseña actual") }, enabled = !cargando,
            visualTransformation = PasswordVisualTransformation(), singleLine = true
        )
        OutlinedTextField(
            claveNueva, { claveNueva = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Contraseña nueva (mínimo 8 caracteres)") }, enabled = !cargando,
            visualTransformation = PasswordVisualTransformation(), singleLine = true
        )
        OutlinedTextField(
            confirmacion, { confirmacion = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Confirmar contraseña nueva") }, enabled = !cargando,
            visualTransformation = PasswordVisualTransformation(), singleLine = true
        )
        mensaje.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Principal("Actualizar contraseña", enabled = !cargando, busy = cargando) {
            mensaje = when {
                claveActual.isBlank() -> "Ingresa la contraseña actual."
                claveNueva.length < 8 || claveNueva.toByteArray(Charsets.UTF_8).size > 72 ->
                    "La contraseña nueva debe tener al menos 8 caracteres y máximo 72 bytes."
                claveNueva != confirmacion -> "La confirmación no coincide."
                claveNueva == claveActual -> "Utiliza una contraseña diferente de la anterior."
                else -> ""
            }
            if (mensaje.isNotEmpty()) return@Principal
            cargando = true
            scope.launch {
                try {
                    CuentasRemotas.cambiarMiClave(claveActual, claveNueva)
                    claveActual = ""; claveNueva = ""; confirmacion = ""
                    alCompletar() // Cerrar sesión: todos los tokens fueron revocados.
                } catch (e: HttpException) {
                    mensaje = when (e.code()) {
                        400 -> "La contraseña actual es incorrecta o la nueva no es válida."
                        401, 403 -> "Sesión caducada. Vuelve a iniciar sesión."
                        404 -> "Actualiza el backend de Render para habilitar esta función."
                        else -> "Error del servicio: ${e.code()}."
                    }
                } catch (_: IOException) {
                    mensaje = "Sin conexión. No se pudo confirmar el cambio."
                } finally {
                    cargando = false
                }
            }
        }
    }
}

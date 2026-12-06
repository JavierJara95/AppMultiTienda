package com.duoc.appmultitienda.core.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.duoc.appmultitienda.core.data.*
import com.duoc.appmultitienda.core.validation.CuentaValidator
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

data class CuentaUi(
    val perfil: PerfilDatos = PerfilDatos(),
    val usuario: String = "", val codigo: String = "", val actual: String = "",
    val nueva: String = "", val confirmar: String = "",
    val errores: Map<String, String> = emptyMap(), val ocupado: Boolean = false,
    val mensaje: String? = null, val exito: Boolean = false, val perfilCargado: Boolean = false,
)

class CuentaViewModel(private val repo: CuentaRepository) : ViewModel() {
    private val _ui = MutableStateFlow(CuentaUi())
    val ui = _ui.asStateFlow()

    fun editarPerfil(nombre: String? = null, correo: String? = null) {
        if (_ui.value.ocupado) return
        _ui.update { it.copy(perfil = PerfilDatos(nombre ?: it.perfil.nombreVisible, correo ?: it.perfil.correo),
            errores = emptyMap(), mensaje = null, exito = false) }
    }
    fun editarClave(usuario: String? = null, codigo: String? = null, actual: String? = null, nueva: String? = null, confirmar: String? = null) {
        if (_ui.value.ocupado) return
        _ui.update { it.copy(usuario = usuario ?: it.usuario, codigo = codigo ?: it.codigo,
            actual = actual ?: it.actual, nueva = nueva ?: it.nueva, confirmar = confirmar ?: it.confirmar,
            errores = emptyMap(), mensaje = null, exito = false) }
    }
    private fun ejecutar(accion: suspend () -> Unit) {
        if (_ui.value.ocupado) return
        _ui.update { it.copy(ocupado = true, mensaje = null, exito = false) }
        viewModelScope.launch {
            try { accion() }
            catch (e: HttpException) {
                _ui.update { it.copy(mensaje = when (e.code()) {
                    400 -> "Datos inválidos, contraseña incorrecta o código vencido."
                    401 -> "Tu sesión ya no es válida. Cierra sesión y vuelve a ingresar."
                    403 -> "El servidor rechazó la solicitud (403). Si puedes usar las demás funciones, verifica que el backend de Render esté actualizado."
                    404, 405 -> "Esta función no está disponible en la versión del backend de Render. Actualiza el servicio e inténtalo nuevamente."
                    else -> "Error del servidor (${e.code()})."
                }) }
            } catch (_: IOException) {
                _ui.update { it.copy(mensaje = "Sin conexión. No se pudo confirmar la operación.") }
            } finally { _ui.update { it.copy(ocupado = false) } }
        }
    }
    fun cargarPerfil() = ejecutar {
        val perfil = repo.leer()
        _ui.update { it.copy(perfil = perfil, perfilCargado = true) }
    }
    fun guardarPerfil() {
        val s = _ui.value
        if (s.ocupado || !s.perfilCargado) return
        val errores = CuentaValidator.perfil(s.perfil.nombreVisible, s.perfil.correo)
        _ui.update { it.copy(errores = errores) }
        if (errores.isNotEmpty()) return
        ejecutar {
            val guardado = repo.guardar(PerfilDatos(s.perfil.nombreVisible.trim(), s.perfil.correo.trim()))
            _ui.update { it.copy(perfil = guardado, exito = true, mensaje = "Perfil guardado.") }
        }
    }
    fun recuperar() {
        val s = _ui.value
        if (s.ocupado) return
        val errores = CuentaValidator.recuperacion(s.usuario, s.codigo, s.nueva, s.confirmar)
        _ui.update { it.copy(errores = errores) }
        if (errores.isNotEmpty()) return
        ejecutar {
            repo.recuperar(SolicitudRecuperacion(s.usuario.trim().lowercase(), s.codigo.trim(), s.nueva))
            _ui.update { it.copy(codigo = "", nueva = "", confirmar = "", exito = true, mensaje = "Contraseña recuperada. Inicia sesión con la nueva clave.") }
        }
    }
    fun cambiar() {
        val s = _ui.value
        if (s.ocupado) return
        val errores = CuentaValidator.cambio(s.actual, s.nueva, s.confirmar)
        _ui.update { it.copy(errores = errores) }
        if (errores.isNotEmpty()) return
        ejecutar {
            repo.cambiar(s.actual, s.nueva)
            _ui.update { it.copy(actual = "", nueva = "", confirmar = "", exito = true, mensaje = "Contraseña actualizada.") }
        }
    }
    fun limpiar() { if (!_ui.value.ocupado) _ui.value = CuentaUi() }
}

package com.duoc.appmultitienda.gestion.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.duoc.appmultitienda.gestion.model.*
import com.duoc.appmultitienda.gestion.repository.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class ReportesSucursalesViewModel(
    private val repository: ReportesSucursalesRepository
) : ViewModel() {
    val sucursales = repository.sucursales
    private val _seleccion = MutableStateFlow<String?>(null)
    val seleccion: StateFlow<String?> = _seleccion
    private val _mensaje = MutableStateFlow<String?>(null)
    val mensaje: StateFlow<String?> = _mensaje
    private val _filas = MutableStateFlow<List<FilaReporte>>(emptyList())
    val filas: StateFlow<List<FilaReporte>> = _filas

    private var versionConsulta = 0
    private var consulta: kotlinx.coroutines.Job? = null
    private val _ocupado = MutableStateFlow(false)
    val ocupado = _ocupado.asStateFlow()
    init { actualizarReporte() }
    fun seleccionar(id: String?) { _seleccion.value = id; actualizarReporte() }
    fun actualizarReporte() {
        val version = ++versionConsulta
        consulta?.cancel()
        _ocupado.value = true
        _mensaje.value = null
        _filas.value = emptyList()
        consulta = viewModelScope.launch {
            try { _filas.value = repository.obtenerMovimientos(_seleccion.value) }
            catch (e: com.duoc.appmultitienda.core.model.FalloDatos) { _mensaje.value = e.message }
            finally { if (version == versionConsulta) _ocupado.value = false }
        }
    }
    fun cambiarEstado(id: String, activa: Boolean) = viewModelScope.launch {
        _mensaje.value = if (repository.cambiarEstado(id, activa)) "Estado de sucursal actualizado (simulación)" else "Sucursal no encontrada"
    }
    fun notificarExportacion(resultado: String) { _mensaje.value = resultado }
    fun limpiarMensaje() { _mensaje.value = null }
    fun csvActual(): String = CsvExportador.generar(_filas.value)
}

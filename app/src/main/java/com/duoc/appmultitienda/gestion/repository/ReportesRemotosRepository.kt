package com.duoc.appmultitienda.gestion.repository

import com.duoc.appmultitienda.core.data.CuentasRemotas
import com.duoc.appmultitienda.core.model.FalloDatos
import com.duoc.appmultitienda.gestion.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.HttpException
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import java.io.IOException

data class SolicitudReporte(val sucursalId: String?)
data class RespuestaReporte(val sucursales: List<SucursalGestion>, val filas: List<FilaReporte>)
interface ReportesApi {
    @POST("api/reportes/consultas") suspend fun consultar(@Header("Authorization") token: String, @Body solicitud: SolicitudReporte): RespuestaReporte
}
class ReportesRemotosRepository : ReportesSucursalesRepository {
    private val _sucursales = MutableStateFlow<List<SucursalGestion>>(emptyList())
    override val sucursales = _sucursales.asStateFlow()
    override suspend fun cambiarEstado(id: String, activa: Boolean) = false
    override suspend fun obtenerMovimientos(sucursalId: String?): List<FilaReporte> {
        val reporte = try { CuentasRemotas.consultarReportes(SolicitudReporte(sucursalId)) }
        catch (e: HttpException) { throw FalloDatos(when (e.code()) {
            401 -> "Sesión vencida. Inicia sesión nuevamente."
            403 -> "No tienes permiso para consultar reportes."
            else -> "No se pudo consultar el servicio de reportes (${e.code()})."
        }, status = e.code()) }
        catch (_: IOException) { throw FalloDatos("Servicio de reportes no disponible. Revisa la conexión y su URL.") }
        _sucursales.value = reporte.sucursales
        return reporte.filas
    }
}

package com.duoc.appmultitienda.core.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.duoc.appmultitienda.core.data.InventarioGateway
import com.duoc.appmultitienda.gestion.model.FilaReporte
import com.duoc.appmultitienda.gestion.model.SucursalGestion
import com.duoc.appmultitienda.gestion.repository.ReportesSucursalesRepository
import com.duoc.appmultitienda.gestion.ui.ReportesSoloEntry
import com.duoc.appmultitienda.gestion.viewmodel.ReportesSucursalesViewModel
import com.duoc.appmultitienda.gestion.viewmodel.SesionViewModel
import com.duoc.appmultitienda.vmFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.collectAsState


/** Solo Gerencia original: recibir, consultar y exportar CSV y PDF. */
private class ReportesLocales(private val repo: InventarioGateway) : ReportesSucursalesRepository {
    private val _sucursales = MutableStateFlow<List<SucursalGestion>>(emptyList())
    override val sucursales: StateFlow<List<SucursalGestion>> = _sucursales

    override suspend fun cambiarEstado(id: String, activa: Boolean): Boolean = false

    override suspend fun obtenerMovimientos(sucursalId: String?): List<FilaReporte> {
        repo.refrescar()
        val s = repo.datos.value.snapshot
        _sucursales.value = s.sucursales.map { SucursalGestion(it.id, it.nombre, it.direccion, it.activa) }
        return s.movimientos.filter { sucursalId == null || it.tiendaId == sucursalId }.map { m ->
            val nombre = s.existencias.firstOrNull { it.tiendaId == m.tiendaId && it.producto.sku == m.sku }?.producto?.nombre ?: m.sku
            FilaReporte(m.id, m.tiendaId, nombre, m.tipo, m.cantidad, m.instanteUtc)
        }
    }
}

@Composable
fun GerenciaOriginalRoot(
    repo: InventarioGateway,
    sesion: SesionViewModel
) {
    val adapter = remember(repo) {
        ReportesLocales(repo)
    }

    val vm: ReportesSucursalesViewModel = viewModel(
        key = "gerencia-informes-original",
        factory = vmFactory {
            ReportesSucursalesViewModel(adapter)
        }

    )

    val datosActuales = repo.datos.collectAsState().value

    val contexto =
        androidx.compose.ui.platform.LocalContext.current

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Marino
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {

            // ENCABEZADO
            Surface(color = Marino) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = 16.dp,
                            vertical = 8.dp
                        ),
                    horizontalArrangement =
                        Arrangement.SpaceBetween,
                    verticalAlignment =
                        Alignment.CenterVertically
                ) {

                    Text(
                        text = "Gerencia · Informes",
                        modifier = Modifier.weight(1f),
                        style =
                            MaterialTheme.typography.titleLarge,
                        color =
                            androidx.compose.ui.graphics.Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    TextButton(
                        onClick = sesion::logout
                    ) {
                        Text(
                            text = "Cerrar sesión",
                            color =
                                androidx.compose.ui.graphics.Color.White
                        )
                    }
                }
            }

            // TARJETA DE API EXTERNA
            ClimaExternoCard()

            // REPORTES DE INVENTARIO

            if ("reportes" in datosActuales.usuario?.permisos.orEmpty()) {
                Box(
                    modifier = Modifier.weight(1f)
                ) {
                    ReportesSoloEntry(vm)
                }
            } else {
                TextButton(
                    onClick = {
                        contexto.avisarPermisoDenegado()
                    }
                ) {
                    Text("Consultar informes")
                }
            }

    }
    }
}



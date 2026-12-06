package com.duoc.appmultitienda.core.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.text.style.TextOverflow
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
fun GerenciaOriginalRoot(repo: InventarioGateway, sesion: SesionViewModel) {
    val adapter = remember(repo) {
        // El servicio existente de Render es la fuente por defecto. El segundo
        // servicio solo se usa si fue desplegado y configurado explícitamente.
        if (com.duoc.appmultitienda.BuildConfig.REPORTES_URL.isNotBlank())
            com.duoc.appmultitienda.gestion.repository.ReportesRemotosRepository()
        else ReportesLocales(repo)
    }
    val vm: ReportesSucursalesViewModel = viewModel(
        key = "gerencia-informes:${repo.datos.value.usuario?.id}",
        factory = vmFactory { ReportesSucursalesViewModel(adapter) }
    )
    val contexto = androidx.compose.ui.platform.LocalContext.current
    val datosActuales by repo.datos.collectAsState()
    var mostrarCambioClave by remember { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxSize(), color = Marino) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Surface(color = Marino) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Gerencia · Informes",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        color = androidx.compose.ui.graphics.Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { mostrarCambioClave = true }) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Mi perfil y contraseña",
                            tint = androidx.compose.ui.graphics.Color.White
                        )
                    }
                    TextButton(onClick = sesion::logout) {
                        Text("Salir", color = androidx.compose.ui.graphics.Color.White)
                    }
                }
            }
            ClimaExternoCard()
            if ("reportes" in datosActuales.usuario?.permisos.orEmpty()) {
                Box(Modifier.weight(1f)) { ReportesSoloEntry(vm) }
            } else {
                TextButton(onClick = { contexto.avisarPermisoDenegado() }) {
                    Text("Consultar informes")
                }
            }
        }
    }
    if (mostrarCambioClave) {
        AlertDialog(
            onDismissRequest = { mostrarCambioClave = false },
            title = { Text("Perfil de Gerencia") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    datosActuales.usuario?.let { PerfilCard(it.id) }
                    CambiarClaveCard(usuario = datosActuales.usuario?.id.orEmpty(), alCompletar = {
                        mostrarCambioClave = false
                        sesion.logout()
                    })
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { mostrarCambioClave = false }) { Text("Cerrar") }
            }
        )
    }
}

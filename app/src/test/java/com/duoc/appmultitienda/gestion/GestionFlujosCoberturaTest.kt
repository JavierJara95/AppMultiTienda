package com.duoc.appmultitienda.gestion

import com.duoc.appmultitienda.core.data.InventarioGateway
import com.duoc.appmultitienda.core.data.Preferencias
import com.duoc.appmultitienda.core.model.*
import com.duoc.appmultitienda.gestion.export.*
import com.duoc.appmultitienda.gestion.viewmodel.*
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

/** Recorre flujos de negocio que estaban en rojo en JaCoCo. */
@OptIn(ExperimentalCoroutinesApi::class)
class GestionFlujosCoberturaTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<InventarioGateway>(relaxed = true)
    private val prefs = mockk<Preferencias>(relaxed = true)
    private val writer = mockk<CsvWriter>()
    private val producto = Producto("SKU-1", "7801234567890", "Café", "Bebidas", "ud", "A1")
    private val existencia = Existencia("SUC-01", producto, 5, 2, 3L)
    private val sucursal = Sucursal("SUC-01", "Central", "Alameda", true, "enc", "", true)
    private val destino = Sucursal("SUC-02", "Bodega", "Norte", true, "enc", "", true)
    private val conteo = Conteo("C1", "SUC-01", "SKU-1", 5, 3, "Revisar", "op", "2026-04-20T00:00:00Z", "PENDIENTE", 3L, "", "", "", "")
    private val datos = MutableStateFlow(Datos(
        usuario = Usuario("enc", "Encargado", "ENCARGADO", listOf("SUC-01", "SUC-02")),
        snapshot = Snapshot(sucursales = listOf(sucursal, destino), existencias = listOf(existencia), conteos = listOf(conteo)),
        tiendaId = "SUC-01",
    ))

    @Before fun antes() {
        Dispatchers.setMain(dispatcher)
        every { repo.preferencias } returns prefs
        every { repo.datos } returns datos
        coEvery { prefs.leer(any()) } returns null
    }
    @After fun despues() { Dispatchers.resetMain() }
    private suspend fun iniciar() : GestionViewModel {
        val vm = GestionViewModel(repo, writer)
        return vm
    }
    private fun documento() = FiltrosReporte(tipo = "Stock", tiendaId = "SUC-01", desde = "2026-04-20", hasta = "2026-04-21")

    @Test fun resolverSinConteoNoLlamaBackend() = runTest(dispatcher) {
        val vm = iniciar(); advanceUntilIdle(); vm.resolver(); advanceUntilIdle()
        coVerify(exactly = 0) { repo.resolver(any(), any()) }
    }

    @Test fun resolverRechazaMotivoCorto() = runTest(dispatcher) {
        val vm = iniciar(); advanceUntilIdle(); vm.revisar(conteo, true); advanceUntilIdle()
        vm.motivo("no"); vm.resolver(); advanceUntilIdle()
        assertNotNull(vm.ui.value.resolucion.errorMotivo)
        coVerify(exactly = 0) { repo.resolver(any(), any()) }
    }

    @Test fun resolverAprobacionRegistraRespuesta() = runTest(dispatcher) {
        val evento = Evento("EV1", "SUC-01", "SKU-1", "AJUSTE", "ajuste", -2, 5, 3, "conteo validado", "", "enc", "2026-04-20T00:00:00Z", "ok")
        val recibo = Resolucion(conteo.copy(estado = "APROBADO"), existencia.copy(cantidad = 3), evento)
        coEvery { repo.resolver("C1", any()) } returns recibo
        val vm = iniciar(); advanceUntilIdle(); vm.revisar(conteo, true); advanceUntilIdle()
        vm.motivo("conteo validado"); vm.resolver(); advanceUntilIdle()
        assertEquals(recibo, vm.ui.value.reciboResolucion)
        assertFalse(vm.ui.value.resolucion.bloqueado)
        coVerify(exactly = 1) { repo.resolver("C1", match { it.aprobar && it.version == 3L }) }
    }

    @Test fun resolverErrorDeRedInciertoConservaOperacion() = runTest(dispatcher) {
        coEvery { repo.resolver(any(), any()) } throws FalloDatos("Sin respuesta", incierto = true)
        val vm = iniciar(); advanceUntilIdle(); vm.revisar(conteo, false); advanceUntilIdle()
        vm.motivo("conteo revisado"); vm.resolver(); advanceUntilIdle()
        assertTrue(vm.ui.value.resolucion.bloqueado)
        assertNotNull(vm.ui.value.resolucion.request)
        assertEquals("Sin respuesta", vm.ui.value.resolucion.mensaje)
    }

    @Test fun consultarSaldoVigenteActualizaVersion() = runTest(dispatcher) {
        val vm = iniciar(); advanceUntilIdle(); vm.revisar(conteo, true); advanceUntilIdle()
        datos.value = datos.value.copy(snapshot = datos.value.snapshot.copy(existencias = listOf(existencia.copy(version = 9L))))
        vm.revisarSaldoNuevo(); advanceUntilIdle()
        assertEquals(9L, vm.ui.value.resolucion.versionRevisada)
        coVerify { repo.refrescar() }
    }

    @Test fun reposicionValidaDevuelveComprobante() = runTest(dispatcher) {
        val recibo = Reposicion("R1", "SUC-01", "SKU-1", 4, "Reposición normal", "SUC-02", "enc", "2026-04-20T00:00:00Z", "PENDIENTE")
        coEvery { repo.reponer(any()) } returns recibo
        val vm = iniciar(); advanceUntilIdle(); vm.abrirReposicion(existencia); advanceUntilIdle()
        vm.editarReposicion("cantidad", "4")
        vm.editarReposicion("motivo", "Reposición normal")
        vm.reponer(); advanceUntilIdle()
        assertEquals(recibo, vm.ui.value.reciboReposicion)
        assertFalse(vm.ui.value.reposicion.bloqueado)
        coVerify { repo.reponer(match { it.cantidad == 4 && it.destinoId == "SUC-02" }) }
    }

    @Test fun reposicionErrorInciertoPermiteReintentarConMismaLlave() = runTest(dispatcher) {
        coEvery { repo.reponer(any()) } throws FalloDatos("Respuesta desconocida", incierto = true)
        val vm = iniciar(); advanceUntilIdle(); vm.abrirReposicion(existencia); advanceUntilIdle()
        vm.editarReposicion("cantidad", "4"); vm.editarReposicion("motivo", "Reposición normal")
        vm.reponer(); advanceUntilIdle()
        val pendiente = vm.ui.value.reposicion.request
        assertNotNull(pendiente)
        assertTrue(vm.ui.value.reposicion.bloqueado)
        vm.reponer(); advanceUntilIdle()
        coVerify(exactly = 2) { repo.reponer(pendiente!!) }
    }

    @Test fun prepararCsvYGuardarUnArchivo() = runTest(dispatcher) {
        coEvery { writer.guardar(any(), any()) } returns "archivo.csv"
        val vm = iniciar(); advanceUntilIdle(); vm.reporte(documento()); advanceUntilIdle()
        vm.prepararCsv(); advanceUntilIdle()
        assertEquals("ELEGIR", vm.ui.value.exportacion)
        assertNotNull(vm.ui.value.documento)
        vm.selectorAbierto(); assertEquals("SELECTOR", vm.ui.value.exportacion)
        vm.resultadoUri("content://documento/1"); advanceUntilIdle()
        assertEquals("EXITO", vm.ui.value.exportacion)
        assertEquals("archivo.csv", vm.ui.value.archivoGuardado)
        coVerify(exactly = 1) { writer.guardar("content://documento/1", any()) }
    }

    @Test fun exportarRechazaCancelarSelectorYFalloDeGuardado() = runTest(dispatcher) {
        val vm = iniciar(); advanceUntilIdle()
        vm.resultadoUri(null); advanceUntilIdle(); assertEquals("CANCELADO", vm.ui.value.exportacion)
        vm.resultadoUri("content://sin-documento"); advanceUntilIdle(); assertEquals("ERROR", vm.ui.value.exportacion)
        vm.falloSelector("No hay permisos"); assertEquals("No hay permisos", vm.ui.value.errorReporte)
    }

    @Test fun errorAlPrepararCsvMuestraError() = runTest(dispatcher) {
        coEvery { repo.refrescar() } throws FalloDatos("Sin Internet")
        val vm = iniciar(); advanceUntilIdle(); vm.reporte(documento()); advanceUntilIdle()
        vm.prepararCsv(); advanceUntilIdle()
        assertEquals("ERROR", vm.ui.value.exportacion)
        assertEquals("Sin Internet", vm.ui.value.errorReporte)
    }

    @Test fun cambioSucursalConfirmaEstado() = runTest(dispatcher) {
        val vm = iniciar(); advanceUntilIdle(); vm.proponerSucursal(sucursal); advanceUntilIdle()
        assertFalse(vm.ui.value.cambioRequest!!.activa)
        vm.cambiarSucursal(); advanceUntilIdle()
        coVerify(exactly = 1) { repo.cambiarSucursal("SUC-01", match { !it.activa }) }
        assertNull(vm.ui.value.sucursalPendiente)
        assertFalse(vm.ui.value.ocupadoSucursal)
    }

    @Test fun errorEnCambioSucursalSeComunica() = runTest(dispatcher) {
        coEvery { repo.cambiarSucursal(any(), any()) } throws FalloDatos("Operación rechazada", incierto = false)
        val vm = iniciar(); advanceUntilIdle(); vm.proponerSucursal(sucursal); advanceUntilIdle()
        vm.cambiarSucursal(); advanceUntilIdle()
        assertEquals("Operación rechazada", vm.ui.value.mensajeSucursal)
        assertFalse(vm.ui.value.ocupadoSucursal)
    }
}

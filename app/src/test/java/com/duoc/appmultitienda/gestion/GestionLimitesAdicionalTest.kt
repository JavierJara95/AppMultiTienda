package com.duoc.appmultitienda.gestion

import com.duoc.appmultitienda.core.data.InventarioGateway
import com.duoc.appmultitienda.core.data.Preferencias
import com.duoc.appmultitienda.core.model.*
import com.duoc.appmultitienda.gestion.export.*
import com.duoc.appmultitienda.gestion.viewmodel.*
import com.google.gson.Gson
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Pruebas reales de reintentos, consistencia de inventario y errores en gestión. */
@OptIn(ExperimentalCoroutinesApi::class)
class GestionLimitesAdicionalTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<InventarioGateway>(relaxed = true)
    private val prefs = mockk<Preferencias>(relaxed = true)
    private val writer = mockk<CsvWriter>()
    private val gson = Gson()
    private val producto = Producto("SKU-1", "7801234567890", "Cafe", "Bebidas", "ud", "A1")
    private val existencia = Existencia("SUC-01", producto, 5, 2, 3L)
    private val sucursal = Sucursal("SUC-01", "Central", "Alameda", true, "enc", "", true)
    private val destino = Sucursal("SUC-02", "Bodega", "Norte", true, "enc", "", true)
    private val conteo = Conteo("C1", "SUC-01", "SKU-1", 5, 3, "Revisar", "op", "2026-04-20T00:00:00Z", "PENDIENTE", 3L, "", "", "", "")
    private val datos = MutableStateFlow(Datos(
        usuario = Usuario("enc", "Encargado", "ENCARGADO", listOf("SUC-01", "SUC-02")),
        snapshot = Snapshot(sucursales = listOf(sucursal, destino), existencias = listOf(existencia), conteos = listOf(conteo)),
        tiendaId = "SUC-01"
    ))

    @Before fun antes() {
        Dispatchers.setMain(dispatcher)
        every { repo.preferencias } returns prefs
        every { repo.datos } returns datos
        coEvery { prefs.leer(any()) } returns null
    }
    @After fun despues() = Dispatchers.resetMain()

    private fun vm() = GestionViewModel(repo, writer)
    private fun reporte() = FiltrosReporte(tipo = "Movimientos", tiendaId = "SUC-01", desde = "2026-04-20", hasta = "2026-04-21")
    private fun reciboResolucion() = Resolucion(
        conteo.copy(estado = "RECHAZADO"), existencia,
        Evento("EV1", "SUC-01", "SKU-1", "AJUSTE", "ajuste", 0, 5, 5, "revision", "", "enc", "2026-04-20T00:00:00Z", "ok")
    )

    @Test fun recuperaDecisionPendienteYRespetaClaveIdempotente() = runTest(dispatcher) {
        val pendiente = ResolverRequest(false, "Revision pendiente", 3L, "llave-recuperada")
        coEvery { prefs.leer("resolver:enc:C1") } returns gson.toJson(pendiente)
        coEvery { repo.resolver("C1", any()) } returns reciboResolucion()
        val vm = vm(); advanceUntilIdle()
        vm.revisar(conteo, true); advanceUntilIdle()
        assertTrue(vm.ui.value.resolucion.bloqueado)
        assertEquals(pendiente, vm.ui.value.resolucion.request)
        vm.motivo("No debe modificarse")
        assertEquals(pendiente.motivo, vm.ui.value.resolucion.motivo)
        vm.resolver(); advanceUntilIdle()
        coVerify(exactly = 1) { repo.resolver("C1", pendiente) }
        assertEquals("RECHAZADO", vm.ui.value.reciboResolucion?.conteo?.estado)
    }

    @Test fun falloCiertoAlResolverEliminaBorrador() = runTest(dispatcher) {
        coEvery { repo.resolver(any(), any()) } throws FalloDatos("Rechazado por servidor", incierto = false)
        val vm = vm(); advanceUntilIdle()
        vm.revisar(conteo, false); advanceUntilIdle()
        vm.motivo("Motivo comprobable"); vm.resolver(); advanceUntilIdle()
        assertFalse(vm.ui.value.resolucion.bloqueado)
        assertNull(vm.ui.value.resolucion.request)
        assertEquals("Rechazado por servidor", vm.ui.value.resolucion.mensaje)
        coVerify { prefs.borrar("resolver:enc:C1") }
    }

    @Test fun conflictoDeVersionPermiteExaminarExistenciaActual() = runTest(dispatcher) {
        val vigente = existencia.copy(cantidad = 8, version = 9L)
        coEvery { repo.resolver(any(), any()) } throws FalloDatos("Version desactualizada", status = 409, vigente = vigente, incierto = false)
        val vm = vm(); advanceUntilIdle()
        vm.revisar(conteo, true); advanceUntilIdle()
        vm.motivo("Ajuste por conteo"); vm.resolver(); advanceUntilIdle()
        assertEquals(vigente, vm.ui.value.resolucion.conflicto)
        assertFalse(vm.ui.value.resolucion.bloqueado)
    }

    @Test fun noPermiteActualizarSaldoSiConteoYaFueResuelto() = runTest(dispatcher) {
        val vm = vm(); advanceUntilIdle()
        vm.revisar(conteo, true); advanceUntilIdle()
        datos.value = datos.value.copy(snapshot = datos.value.snapshot.copy(conteos = listOf(conteo.copy(estado = "APROBADO"))))
        vm.revisarSaldoNuevo(); advanceUntilIdle()
        assertTrue(vm.ui.value.resolucion.mensaje.orEmpty().contains("Otro encargado", ignoreCase = true))
        assertFalse(vm.ui.value.resolucion.ocupado)
    }

    @Test fun informaErrorAlActualizarSaldoEnServidor() = runTest(dispatcher) {
        coEvery { repo.refrescar() } throws FalloDatos("Sin Internet")
        val vm = vm(); advanceUntilIdle()
        vm.revisar(conteo, true); advanceUntilIdle()
        vm.revisarSaldoNuevo(); advanceUntilIdle()
        assertEquals("Sin Internet", vm.ui.value.resolucion.mensaje)
        assertFalse(vm.ui.value.resolucion.ocupado)
    }

    @Test fun reintentaReposicionConMismaSolicitudGuardada() = runTest(dispatcher) {
        val pendiente = ReposicionRequest("SUC-01", "SKU-1", 4, "Reposicion anterior", "SUC-02", "reposicion-pendiente")
        coEvery { prefs.leer("reponer:enc:SUC-01:SKU-1") } returns gson.toJson(pendiente)
        coEvery { repo.reponer(pendiente) } returns Reposicion("R1", "SUC-01", "SKU-1", 4, "Reposicion anterior", "SUC-02", "enc", "2026-04-20T00:00:00Z", "PENDIENTE")
        val vm = vm(); advanceUntilIdle()
        vm.abrirReposicion(existencia); advanceUntilIdle()
        assertEquals(pendiente, vm.ui.value.reposicion.request)
        assertTrue(vm.ui.value.reposicion.bloqueado)
        vm.editarReposicion("cantidad", "999")
        assertEquals("4", vm.ui.value.reposicion.cantidad)
        vm.reponer(); advanceUntilIdle()
        coVerify(exactly = 1) { repo.reponer(pendiente) }
        assertNotNull(vm.ui.value.reciboReposicion)
    }

    @Test fun errorCiertoEnReposicionBorraLlaveYPermiteModificar() = runTest(dispatcher) {
        coEvery { repo.reponer(any()) } throws FalloDatos("Stock no disponible", incierto = false)
        val vm = vm(); advanceUntilIdle()
        vm.abrirReposicion(existencia); advanceUntilIdle()
        vm.editarReposicion("cantidad", "4")
        vm.editarReposicion("motivo", "Reposicion por minimo")
        vm.reponer(); advanceUntilIdle()
        assertEquals("Stock no disponible", vm.ui.value.reposicion.mensaje)
        assertFalse(vm.ui.value.reposicion.bloqueado)
        assertNull(vm.ui.value.reposicion.request)
        coVerify { prefs.borrar("reponer:enc:SUC-01:SKU-1") }
    }

    @Test fun noPermiteReposicionSinSucursalDestino() = runTest(dispatcher) {
        datos.value = datos.value.copy(snapshot = datos.value.snapshot.copy(sucursales = listOf(sucursal)))
        val vm = vm(); advanceUntilIdle()
        vm.abrirReposicion(existencia); advanceUntilIdle()
        vm.editarReposicion("cantidad", "3")
        vm.editarReposicion("motivo", "Reposicion por minimo")
        vm.reponer(); advanceUntilIdle()
        assertTrue("destino" in vm.ui.value.reposicion.errores)
        coVerify(exactly = 0) { repo.reponer(any()) }
    }

    @Test fun erroresDePreferenciasSeMuestranEnHistorialYReporte() = runTest(dispatcher) {
        coEvery { prefs.escribir(any(), any()) } throws FalloDatos("Servicio de preferencias caido")
        val vm = vm(); advanceUntilIdle()
        vm.historial(HistorialFiltro(desde = "2026-04-20", hasta = "2026-04-21")); advanceUntilIdle()
        assertEquals("Servicio de preferencias caido", vm.ui.value.erroresHistorial["red"])
        vm.reporte(reporte()); advanceUntilIdle()
        assertEquals("Servicio de preferencias caido", vm.ui.value.errorReporte)
    }

    @Test fun filtroDeReporteNoSeEditaMientrasSeEligeArchivo() = runTest(dispatcher) {
        val vm = vm(); advanceUntilIdle()
        vm.reporte(reporte()); advanceUntilIdle()
        vm.prepararCsv(); advanceUntilIdle()
        assertEquals("ELEGIR", vm.ui.value.exportacion)
        val previo = vm.ui.value.reporte
        vm.reporte(reporte().copy(tipo = "Stock"))
        assertEquals(previo, vm.ui.value.reporte)
    }

    @Test fun falloAlGuardarCsvSeInformaSinAfirmarExito() = runTest(dispatcher) {
        coEvery { writer.guardar(any(), any()) } throws java.io.IOException("No se pudo escribir el archivo")
        val vm = vm(); advanceUntilIdle()
        vm.reporte(reporte()); advanceUntilIdle()
        vm.prepararCsv(); advanceUntilIdle()
        vm.resultadoUri("content://documentos/archivo"); advanceUntilIdle()
        assertEquals("ERROR", vm.ui.value.exportacion)
        assertEquals("No se pudo escribir el archivo", vm.ui.value.errorReporte)
        assertEquals("", vm.ui.value.archivoGuardado)
    }

    @Test fun solicitudPendienteDeSucursalConservaClaveYSePuedeCancelarPantalla() = runTest(dispatcher) {
        val pendiente = EstadoTiendaRequest(false, "misma-clave-sucursal")
        coEvery { prefs.leer("sucursal:enc:SUC-01") } returns gson.toJson(pendiente)
        val vm = vm(); advanceUntilIdle()
        vm.proponerSucursal(sucursal); advanceUntilIdle()
        assertEquals(pendiente, vm.ui.value.cambioRequest)
        vm.cerrarSucursal()
        assertNull(vm.ui.value.sucursalPendiente)
        vm.proponerSucursal(sucursal); advanceUntilIdle()
        vm.cambiarSucursal(); advanceUntilIdle()
        coVerify(exactly = 1) { repo.cambiarSucursal("SUC-01", pendiente) }
    }

    @Test fun errorCiertoDeSucursalLimpiaSolicitudRemota() = runTest(dispatcher) {
        coEvery { repo.cambiarSucursal(any(), any()) } throws FalloDatos("Sin permiso", incierto = false)
        val vm = vm(); advanceUntilIdle()
        vm.proponerSucursal(sucursal); advanceUntilIdle()
        vm.cambiarSucursal(); advanceUntilIdle()
        assertEquals("Sin permiso", vm.ui.value.mensajeSucursal)
        coVerify { prefs.borrar("sucursal:enc:SUC-01") }
    }
}

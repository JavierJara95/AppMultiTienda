package com.duoc.appmultitienda.gestion

import com.duoc.appmultitienda.core.data.*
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

@OptIn(ExperimentalCoroutinesApi::class)
class GestionViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<InventarioGateway>()
    private val prefs = mockk<Preferencias>(relaxed = true)
    private val writer = mockk<CsvWriter>()
    private val e = Existencia("SUC-01", Producto("DEMO-01","7801234567890","Demo","Demo","ud","A-01"), 5, 1, 3L)
    @Before fun preparar() {
        Dispatchers.setMain(dispatcher)
        every { repo.preferencias } returns prefs
        every { repo.datos } returns MutableStateFlow(Datos(Usuario("enc","enc","ENCARGADO",listOf("SUC-01")), Snapshot(sucursales = listOf(Sucursal("SUC-02","Norte","Demo",true,"enc","",true)), existencias = listOf(e))))
        coEvery { prefs.leer(any()) } returns null
    }
    @After fun terminar() { Dispatchers.resetMain() }
    @Test fun historialDetectaFechasInvertidas() = runTest(dispatcher) {
        val vm = GestionViewModel(repo, writer); advanceUntilIdle()
        vm.historial(HistorialFiltro(desde = "2026-02-02", hasta = "2026-01-01")); advanceUntilIdle()
        assertTrue("hasta" in vm.ui.value.erroresHistorial)
        coVerify { prefs.escribir("historial:enc", any()) }
    }
    @Test fun reposicionInvalidaNoSeEnvia() = runTest(dispatcher) {
        val vm = GestionViewModel(repo, writer); advanceUntilIdle(); vm.abrirReposicion(e); advanceUntilIdle()
        vm.editarReposicion("cantidad","0"); vm.reponer(); advanceUntilIdle()
        assertTrue("cantidad" in vm.ui.value.reposicion.errores); coVerify(exactly = 0) { repo.reponer(any()) }
    }
    @Test fun reporteDetectaPeriodoInvalido() = runTest(dispatcher) {
        val vm = GestionViewModel(repo, writer); advanceUntilIdle()
        vm.reporte(FiltrosReporte(desde="2026-03-01", hasta="2026-02-01")); advanceUntilIdle()
        assertNotNull(vm.ui.value.errorReporte)
    }
}

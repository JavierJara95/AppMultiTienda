package com.duoc.appmultitienda.gestion

import com.duoc.appmultitienda.gestion.repository.FakeReportesSucursalesRepository
import com.duoc.appmultitienda.gestion.viewmodel.ReportesSucursalesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class ReportesFlujosCoberturaTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun antes() { Dispatchers.setMain(dispatcher) }
    @After fun despues() { Dispatchers.resetMain() }

    @Test fun repositorioFiltraMovimientosPorSucursal() = runTest(dispatcher) {
        val repo = FakeReportesSucursalesRepository()
        assertEquals(4, repo.obtenerMovimientos(null).size)
        assertEquals(3, repo.obtenerMovimientos("SUC-01").size)
        assertTrue(repo.obtenerMovimientos("DESCONOCIDA").isEmpty())
    }

    @Test fun cambiarEstadoSoloEnSucursalExistente() = runTest(dispatcher) {
        val repo = FakeReportesSucursalesRepository()
        assertFalse(repo.cambiarEstado("NADA", false))
        assertTrue(repo.cambiarEstado("SUC-01", false))
        assertFalse(repo.sucursales.value.first { it.id == "SUC-01" }.activa)
        assertTrue(repo.cambiarEstado("SUC-01", true))
        assertTrue(repo.sucursales.value.first { it.id == "SUC-01" }.activa)
    }

    @Test fun viewModelInformaCambiosYExportaCsvReal() = runTest(dispatcher) {
        val vm = ReportesSucursalesViewModel(FakeReportesSucursalesRepository())
        advanceUntilIdle()
        assertEquals(4, vm.filas.value.size)
        assertTrue(vm.csvActual().contains("Arroz"))
        vm.cambiarEstado("SUC-01", false); advanceUntilIdle()
        assertTrue(vm.mensaje.value.orEmpty().contains("actualizado"))
        vm.limpiarMensaje(); assertNull(vm.mensaje.value)
        vm.notificarExportacion("Archivo exportado")
        assertEquals("Archivo exportado", vm.mensaje.value)
    }
}

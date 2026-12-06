package com.duoc.appmultitienda.gestion

import com.duoc.appmultitienda.gestion.model.*
import com.duoc.appmultitienda.gestion.repository.ReportesSucursalesRepository
import com.duoc.appmultitienda.gestion.viewmodel.ReportesSucursalesViewModel
import com.duoc.appmultitienda.core.model.FalloDatos
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class ReportesViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<ReportesSucursalesRepository>()
    private val fila = FilaReporte("M1", "SUC-01", "Producto", "ENTRADA", 2, "2026-01-01T00:00:00Z")
    @Before fun preparar() { Dispatchers.setMain(dispatcher); every { repo.sucursales } returns MutableStateFlow(emptyList()) }
    @After fun terminar() { Dispatchers.resetMain() }
    @Test fun cargaReporteRealDelRepositorio() = runTest(dispatcher) {
        coEvery { repo.obtenerMovimientos(null) } returns listOf(fila)
        val vm = ReportesSucursalesViewModel(repo); advanceUntilIdle()
        assertEquals(listOf(fila), vm.filas.value); assertFalse(vm.ocupado.value)
    }
    @Test fun filtroSeEnviaAlRepositorio() = runTest(dispatcher) {
        coEvery { repo.obtenerMovimientos(any()) } returns emptyList()
        val vm = ReportesSucursalesViewModel(repo); advanceUntilIdle(); vm.seleccionar("SUC-01"); advanceUntilIdle()
        coVerify { repo.obtenerMovimientos("SUC-01") }; assertEquals("SUC-01", vm.seleccion.value)
    }
    @Test fun errorNoDejaReporteAnterior() = runTest(dispatcher) {
        coEvery { repo.obtenerMovimientos(null) } returns listOf(fila)
        coEvery { repo.obtenerMovimientos("SUC-01") } throws FalloDatos("Sin conexión")
        val vm = ReportesSucursalesViewModel(repo); advanceUntilIdle(); vm.seleccionar("SUC-01"); advanceUntilIdle()
        assertTrue(vm.filas.value.isEmpty()); assertEquals("Sin conexión", vm.mensaje.value)
    }
}

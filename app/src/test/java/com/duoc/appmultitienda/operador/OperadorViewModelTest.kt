package com.duoc.appmultitienda.operador

import com.duoc.appmultitienda.core.data.*
import com.duoc.appmultitienda.core.model.*
import com.duoc.appmultitienda.operador.viewmodel.OperadorViewModel
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class OperadorViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<InventarioGateway>()
    private val prefs = mockk<Preferencias>(relaxed = true)
    private val e = Existencia("SUC-01", Producto("DEMO-01", "7801234567890", "Demo", "Demo", "ud", "A-01"), 5, 1, 3L)
    @Before fun preparar() {
        Dispatchers.setMain(dispatcher)
        every { repo.datos } returns MutableStateFlow(Datos(usuario = Usuario("op", "op", "OPERADOR", listOf("SUC-01")), snapshot = Snapshot(existencias = listOf(e)), tiendaId = "SUC-01"))
        every { repo.preferencias } returns prefs
        coEvery { prefs.leer(any()) } returns null
        coEvery { repo.buscar(e.producto.codigoBarras) } returns e
    }
    @After fun terminar() { Dispatchers.resetMain() }
    @Test fun escaneoValidoEncuentraProducto() = runTest(dispatcher) {
        val vm = OperadorViewModel(repo); vm.buscar(e.producto.codigoBarras); advanceUntilIdle()
        assertEquals(e, vm.ui.value.producto); assertFalse(vm.ui.value.buscando)
        coVerify { repo.buscar(e.producto.codigoBarras) }
    }
    @Test fun codigoInvalidoNoConsultaInventario() = runTest(dispatcher) {
        val vm = OperadorViewModel(repo); vm.buscar("?"); advanceUntilIdle()
        assertNotNull(vm.ui.value.errorBusqueda); coVerify(exactly = 0) { repo.buscar(any()) }
    }
    @Test fun productoNoEncontradoInformaError() = runTest(dispatcher) {
        coEvery { repo.buscar(any()) } throws FalloDatos("No encontrado")
        val vm = OperadorViewModel(repo); vm.buscar("ABC"); advanceUntilIdle()
        assertEquals("No encontrado", vm.ui.value.errorBusqueda); assertFalse(vm.ui.value.buscando)
    }
    @Test fun entradaGeneraComprobante() = runTest(dispatcher) {
        val recibo = Movimiento("M1", e.tiendaId, e.producto.sku, "ENTRADA", 2, 5, 7, "Compra demo", "", "op", "2026-01-01T00:00:00Z", "")
        coEvery { repo.movimiento(any()) } returns recibo
        val vm = OperadorViewModel(repo); vm.accion("ENTRADA"); vm.buscar(e.producto.codigoBarras); advanceUntilIdle()
        vm.editarMovimiento("cantidad", "2"); vm.editarMovimiento("motivo", "Compra demo"); vm.revisarMovimiento(); vm.confirmarMovimiento(); advanceUntilIdle()
        assertEquals(recibo, vm.ui.value.reciboMovimiento); assertFalse(vm.ui.value.movimiento.bloqueado)
        coVerify(exactly = 1) { repo.movimiento(match { it.cantidad == 2 && it.version == 3L && it.tipo == "ENTRADA" }) }
    }
    @Test fun salidaMayorAlSaldoNoEnvia() = runTest(dispatcher) {
        val vm = OperadorViewModel(repo); vm.accion("SALIDA"); vm.buscar(e.producto.codigoBarras); advanceUntilIdle()
        vm.editarMovimiento("cantidad", "6"); vm.editarMovimiento("motivo", "Venta demo"); vm.confirmarMovimiento(); advanceUntilIdle()
        assertTrue("cantidad" in vm.ui.value.movimiento.errores); coVerify(exactly = 0) { repo.movimiento(any()) }
    }
    @Test fun errorInciertoConservaLlaveParaReintento() = runTest(dispatcher) {
        coEvery { repo.movimiento(any()) } throws FalloDatos("Sin respuesta", incierto = true)
        val vm = OperadorViewModel(repo); vm.accion("ENTRADA"); vm.buscar(e.producto.codigoBarras); advanceUntilIdle()
        vm.editarMovimiento("cantidad", "1"); vm.editarMovimiento("motivo", "Compra demo"); vm.confirmarMovimiento(); advanceUntilIdle()
        val anterior = vm.ui.value.movimiento.request
        assertNotNull(anterior); assertTrue(vm.ui.value.movimiento.bloqueado)
        vm.confirmarMovimiento(); advanceUntilIdle()
        assertEquals(anterior, vm.ui.value.movimiento.request)
        coVerify(exactly = 2) { repo.movimiento(anterior!!) }
    }
    @Test fun conteoCeroGeneraComprobante() = runTest(dispatcher) {
        val recibo = Conteo("C1",e.tiendaId,e.producto.sku,5,0,"", "op","2026-01-01T00:00:00Z","PENDIENTE",3L,"","","","")
        coEvery { repo.contar(any()) } returns recibo
        val vm = OperadorViewModel(repo); vm.accion("conteo"); vm.buscar(e.producto.codigoBarras); advanceUntilIdle()
        vm.editarConteo("cantidad","0"); vm.enviarConteo(); advanceUntilIdle()
        assertEquals(recibo, vm.ui.value.reciboConteo)
        coVerify { repo.contar(match { it.contado == 0 }) }
    }
}

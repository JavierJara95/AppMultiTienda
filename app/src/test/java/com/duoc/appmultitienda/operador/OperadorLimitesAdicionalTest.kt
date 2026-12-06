package com.duoc.appmultitienda.operador

import com.duoc.appmultitienda.core.data.InventarioGateway
import com.duoc.appmultitienda.core.data.Preferencias
import com.duoc.appmultitienda.core.model.*
import com.duoc.appmultitienda.operador.viewmodel.*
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

/** Pruebas de operaciones reales del operador: borradores, validación, errores y reintentos. */
@OptIn(ExperimentalCoroutinesApi::class)
class OperadorLimitesAdicionalTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<InventarioGateway>(relaxed = true)
    private val prefs = mockk<Preferencias>(relaxed = true)
    private val gson = Gson()
    private val e = Existencia("SUC-01", Producto("SKU-1", "7801234567890", "Cafe", "Bebidas", "ud", "A1"), 5, 2, 3L)
    private val datos = MutableStateFlow(Datos(
        usuario = Usuario("op", "Operador", "OPERADOR", listOf("SUC-01")),
        snapshot = Snapshot(existencias = listOf(e)),
        tiendaId = "SUC-01"
    ))
    private val movKey = "borrador:op:SUC-01:SKU-1:movimiento"
    private val conteoKey = "borrador:op:SUC-01:SKU-1:conteo"

    @Before fun antes() {
        Dispatchers.setMain(dispatcher)
        every { repo.datos } returns datos
        every { repo.preferencias } returns prefs
        coEvery { prefs.leer(any()) } returns null
        coEvery { repo.buscar(any()) } returns e
    }
    @After fun despues() = Dispatchers.resetMain()
    private fun vm() = OperadorViewModel(repo)
    private fun movimiento() = Movimiento("M1", "SUC-01", "SKU-1", "ENTRADA", 2, 5, 7, "Compra de prueba", "", "op", "2026-04-20T00:00:00Z", "")
    private fun conteo() = Conteo("C1", "SUC-01", "SKU-1", 5, 3, "Revisar", "op", "2026-04-20T00:00:00Z", "PENDIENTE", 3L, "", "", "", "")

    @Test fun elegirProductoYPedirMovimientoCargaSaldoVigente() = runTest(dispatcher) {
        val vm = vm()
        vm.elegir(e); advanceUntilIdle()
        val actual = e.copy(cantidad = 10, version = 5L)
        datos.value = datos.value.copy(snapshot = Snapshot(existencias = listOf(actual)))
        vm.abrirMovimiento("SALIDA"); advanceUntilIdle()
        assertEquals("SALIDA", vm.ui.value.movimiento.tipo)
        assertEquals(actual, vm.ui.value.movimiento.base)
    }

    @Test fun conteoPuedeAbrirseDesdeProductoSeleccionado() = runTest(dispatcher) {
        val vm = vm()
        vm.elegir(e); advanceUntilIdle()
        vm.abrirConteo(); advanceUntilIdle()
        assertEquals(e, vm.ui.value.conteo.base)
        assertEquals("", vm.ui.value.conteo.cantidad)
    }

    @Test fun sinProductoSeleccionadoNoConfirmaOperacion() = runTest(dispatcher) {
        val vm = vm()
        vm.abrirMovimiento("SALIDA")
        vm.abrirConteo()
        vm.confirmarMovimiento()
        vm.enviarConteo()
        advanceUntilIdle()
        coVerify(exactly = 0) { repo.movimiento(any()) }
        coVerify(exactly = 0) { repo.contar(any()) }
    }

    @Test fun recuperaBorradorMovimientoYReutilizaIdempotencia() = runTest(dispatcher) {
        val req = MovimientoRequest("SUC-01", "SKU-1", "ENTRADA", 2, "Compra de prueba", "", 3L, "misma-llave-mov")
        coEvery { prefs.leer(movKey) } returns gson.toJson(BorradorMovimiento(req, 5))
        coEvery { repo.movimiento(req) } returns movimiento()
        val vm = vm()
        vm.accion("ENTRADA"); vm.elegir(e); advanceUntilIdle()
        assertTrue(vm.ui.value.movimiento.bloqueado)
        assertEquals(req, vm.ui.value.movimiento.request)
        vm.editarMovimiento("cantidad", "500")
        assertEquals("2", vm.ui.value.movimiento.cantidad)
        vm.confirmarMovimiento(); advanceUntilIdle()
        coVerify(exactly = 1) { repo.movimiento(req) }
        assertEquals(movimiento(), vm.ui.value.reciboMovimiento)
    }

    @Test fun recuperaBorradorDeConteoYNoDuplicaSolicitud() = runTest(dispatcher) {
        val req = ConteoRequest("SUC-01", "SKU-1", 3, "Revisar", 3L, "misma-llave-conteo")
        coEvery { prefs.leer(conteoKey) } returns gson.toJson(BorradorConteo(req, 5))
        coEvery { repo.contar(req) } returns conteo()
        val vm = vm()
        vm.accion("conteo"); vm.elegir(e); advanceUntilIdle()
        assertTrue(vm.ui.value.conteo.bloqueado)
        assertEquals(req, vm.ui.value.conteo.request)
        vm.enviarConteo(); advanceUntilIdle()
        coVerify(exactly = 1) { repo.contar(req) }
        assertEquals(conteo(), vm.ui.value.reciboConteo)
    }

    @Test fun conteoInvalidoNoSeEnviaAlBackend() = runTest(dispatcher) {
        val vm = vm(); vm.elegir(e); advanceUntilIdle()
        vm.abrirConteo(); advanceUntilIdle()
        vm.editarConteo("cantidad", "abc")
        vm.enviarConteo(); advanceUntilIdle()
        assertTrue("cantidad" in vm.ui.value.conteo.errores)
        coVerify(exactly = 0) { repo.contar(any()) }
    }

    @Test fun confirmacionMovimientoConErrorCiertoBorraBorrador() = runTest(dispatcher) {
        val saldoNuevo = e.copy(cantidad = 9, version = 4L)
        coEvery { repo.movimiento(any()) } throws FalloDatos("Version vencida", status = 409, vigente = saldoNuevo, incierto = false)
        val vm = vm()
        vm.accion("ENTRADA"); vm.elegir(e); advanceUntilIdle()
        vm.editarMovimiento("cantidad", "2")
        vm.editarMovimiento("motivo", "Compra de prueba")
        vm.confirmarMovimiento(); advanceUntilIdle()
        assertEquals(saldoNuevo, vm.ui.value.movimiento.base)
        assertFalse(vm.ui.value.movimiento.bloqueado)
        assertNull(vm.ui.value.movimiento.request)
        coVerify { prefs.borrar(movKey) }
    }

    @Test fun falloInciertoAlEnviarConteoConservaSolicitud() = runTest(dispatcher) {
        coEvery { repo.contar(any()) } throws FalloDatos("No se confirmo la respuesta", incierto = true)
        val vm = vm()
        vm.elegir(e); advanceUntilIdle()
        vm.abrirConteo(); advanceUntilIdle()
        vm.editarConteo("cantidad", "2")
        vm.enviarConteo(); advanceUntilIdle()
        val req = vm.ui.value.conteo.request
        assertNotNull(req)
        assertTrue(vm.ui.value.conteo.bloqueado)
        vm.enviarConteo(); advanceUntilIdle()
        coVerify(exactly = 2) { repo.contar(req!!) }
    }

    @Test fun falloCiertoEnConteoEliminaSolicitudPendiente() = runTest(dispatcher) {
        coEvery { repo.contar(any()) } throws FalloDatos("Solicitud invalida", incierto = false)
        val vm = vm()
        vm.elegir(e); advanceUntilIdle()
        vm.abrirConteo(); advanceUntilIdle()
        vm.editarConteo("cantidad", "3")
        vm.enviarConteo(); advanceUntilIdle()
        assertFalse(vm.ui.value.conteo.bloqueado)
        assertNull(vm.ui.value.conteo.request)
        assertEquals("Solicitud invalida", vm.ui.value.conteo.mensaje)
        coVerify { prefs.borrar(conteoKey) }
    }

    @Test fun buscarConAccionSalidaAbreMovimientoDelTipoCorrecto() = runTest(dispatcher) {
        val vm = vm(); vm.accion("SALIDA")
        vm.buscar(e.producto.codigoBarras); advanceUntilIdle()
        assertEquals("SALIDA", vm.ui.value.movimiento.tipo)
        assertEquals(e, vm.ui.value.movimiento.base)
        coVerify(exactly = 1) { repo.buscar(e.producto.codigoBarras) }
    }
}

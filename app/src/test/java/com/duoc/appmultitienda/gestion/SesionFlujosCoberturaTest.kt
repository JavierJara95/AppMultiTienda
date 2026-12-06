package com.duoc.appmultitienda.gestion

import com.duoc.appmultitienda.core.data.InventarioGateway
import com.duoc.appmultitienda.core.data.Preferencias
import com.duoc.appmultitienda.core.model.Datos
import com.duoc.appmultitienda.core.model.FalloDatos
import com.duoc.appmultitienda.gestion.viewmodel.SesionViewModel
import io.mockk.*
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class SesionFlujosCoberturaTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<InventarioGateway>(relaxed = true)
    private val prefs = mockk<Preferencias>(relaxed = true)
    @Before fun antes() {
        Dispatchers.setMain(dispatcher)
        every { repo.datos } returns MutableStateFlow(Datos())
        every { repo.preferencias } returns prefs
        coEvery { prefs.leer("usuario-recordado") } returns null
    }
    @After fun despues() { Dispatchers.resetMain() }

    @Test fun validaUsuarioYClaveAntesDeConsultarBackend() = runTest(dispatcher) {
        val vm = SesionViewModel(repo); advanceUntilIdle()
        vm.login(); advanceUntilIdle()
        assertTrue("usuario" in vm.acceso.value.errores)
        assertTrue("clave" in vm.acceso.value.errores)
        coVerify(exactly = 0) { repo.login(any(), any(), any()) }
    }

    @Test fun sesionRecordadaCargaUsuarioAlIniciar() = runTest(dispatcher) {
        coEvery { prefs.leer("usuario-recordado") } returns "esteban"
        val vm = SesionViewModel(repo); advanceUntilIdle()
        assertEquals("esteban", vm.acceso.value.usuario)
        coVerify { repo.restaurar() }
    }

    @Test fun errorDeLoginSeMuestraYPermiteReintento() = runTest(dispatcher) {
        coEvery { repo.login(any(), any(), any()) } throws FalloDatos("Credenciales incorrectas", status = 401)
        val vm = SesionViewModel(repo); advanceUntilIdle()
        vm.editar(usuario = "esteban", clave = "incorrecta", recordar = false)
        vm.login(); advanceUntilIdle()
        assertEquals("Credenciales incorrectas", vm.acceso.value.mensaje)
        assertFalse(vm.acceso.value.ocupado)
    }

    @Test fun salirBorraClaveYLlamaAlBackend() = runTest(dispatcher) {
        val vm = SesionViewModel(repo); advanceUntilIdle()
        vm.editar(usuario = "esteban", clave = "clave")
        vm.logout(); advanceUntilIdle()
        assertEquals("", vm.acceso.value.clave)
        coVerify(exactly = 1) { repo.logout() }
    }

    @Test fun fallaAlBorrarSesionSeComunica() = runTest(dispatcher) {
        coEvery { repo.logout() } throws IOException("No se pudo abrir Room")
        val vm = SesionViewModel(repo); advanceUntilIdle()
        vm.logout(); advanceUntilIdle()
        assertEquals("No se pudo borrar la sesión del dispositivo.", vm.acceso.value.mensaje)
    }

    @Test fun seleccionarSucursalEjecutaCallbackSoloSiTieneExito() = runTest(dispatcher) {
        val vm = SesionViewModel(repo); advanceUntilIdle()
        var huboCallback = false
        vm.seleccionar("SUC-01") { huboCallback = true }; advanceUntilIdle()
        assertTrue(huboCallback)
        coEvery { repo.seleccionar("SUC-02") } throws FalloDatos("Sin acceso")
        huboCallback = false
        vm.seleccionar("SUC-02") { huboCallback = true }; advanceUntilIdle()
        assertFalse(huboCallback)
    }
}

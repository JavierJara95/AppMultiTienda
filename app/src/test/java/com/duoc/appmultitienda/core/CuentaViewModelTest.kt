package com.duoc.appmultitienda.core

import com.duoc.appmultitienda.core.data.*
import com.duoc.appmultitienda.core.viewmodel.CuentaViewModel
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import java.io.IOException
import okhttp3.ResponseBody

@OptIn(ExperimentalCoroutinesApi::class)
class CuentaViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repo = mockk<CuentaRepository>()
    @Before fun preparar() { Dispatchers.setMain(dispatcher) }
    @After fun terminar() { Dispatchers.resetMain() }

    @Test fun guardaPerfilValido() = runTest(dispatcher) {
        coEvery { repo.leer() } returns PerfilDatos()
        val perfil = PerfilDatos("Ana Demo", "ana@example.com")
        coEvery { repo.guardar(perfil) } returns perfil
        val vm = CuentaViewModel(repo)
        vm.cargarPerfil(); advanceUntilIdle()
        vm.editarPerfil(nombre = " Ana Demo ", correo = "ana@example.com")
        vm.guardarPerfil(); advanceUntilIdle()
        coVerify(exactly = 1) { repo.guardar(perfil) }
        assertTrue(vm.ui.value.exito); assertEquals(perfil, vm.ui.value.perfil)
    }
    @Test fun perfilInvalidoNoLlamaAlBackend() = runTest(dispatcher) {
        coEvery { repo.leer() } returns PerfilDatos()
        val vm = CuentaViewModel(repo)
        vm.cargarPerfil(); advanceUntilIdle()
        vm.editarPerfil(nombre = "", correo = "invalido")
        vm.guardarPerfil(); advanceUntilIdle()
        coVerify(exactly = 0) { repo.guardar(any()) }
        assertEquals(setOf("nombre", "correo"), vm.ui.value.errores.keys)
    }
    @Test fun cambioLimpiaContraseñas() = runTest(dispatcher) {
        coEvery { repo.cambiar("Anterior123", "Nueva1234") } just Runs
        val vm = CuentaViewModel(repo)
        vm.editarClave(actual = "Anterior123", nueva = "Nueva1234", confirmar = "Nueva1234")
        vm.cambiar(); advanceUntilIdle()
        assertTrue(vm.ui.value.exito); assertEquals("", vm.ui.value.actual); assertEquals("", vm.ui.value.nueva)
        coVerify(exactly = 1) { repo.cambiar("Anterior123", "Nueva1234") }
    }
    @Test fun cambioInvalidoNoConsultaServidor() = runTest(dispatcher) {
        val vm = CuentaViewModel(repo)
        vm.editarClave(actual = "Anterior123", nueva = "Nueva1234", confirmar = "distinta")
        vm.cambiar(); advanceUntilIdle()
        coVerify(exactly = 0) { repo.cambiar(any(), any()) }; assertTrue("confirmar" in vm.ui.value.errores)
    }
    @Test fun recuperacionLimpiaCodigo() = runTest(dispatcher) {
        val solicitud = SolicitudRecuperacion("ana", "x".repeat(43), "Nueva1234")
        coEvery { repo.recuperar(solicitud) } just Runs
        val vm = CuentaViewModel(repo)
        vm.editarClave(usuario = " Ana ", codigo = solicitud.codigo, nueva = solicitud.nueva, confirmar = solicitud.nueva)
        vm.recuperar(); advanceUntilIdle()
        coVerify(exactly = 1) { repo.recuperar(solicitud) }; assertTrue(vm.ui.value.exito); assertEquals("", vm.ui.value.codigo)
    }
    @Test fun fallaDeRedNoConfirmaOperacion() = runTest(dispatcher) {
        coEvery { repo.cambiar(any(), any()) } throws IOException()
        val vm = CuentaViewModel(repo)
        vm.editarClave(actual = "Anterior123", nueva = "Nueva1234", confirmar = "Nueva1234")
        vm.cambiar(); advanceUntilIdle()
        assertFalse(vm.ui.value.exito); assertFalse(vm.ui.value.ocupado); assertNotNull(vm.ui.value.mensaje)
    }
    @Test fun error403NoSeConfundeConSesionVencida() = runTest(dispatcher) {
        val respuesta = retrofit2.Response.error<PerfilDatos>(
            403,
            ResponseBody.create(null, "")
        )
        coEvery { repo.leer() } throws retrofit2.HttpException(respuesta)
        val vm = CuentaViewModel(repo)
        vm.cargarPerfil(); advanceUntilIdle()
        assertFalse(vm.ui.value.perfilCargado)
        assertFalse(vm.ui.value.ocupado)
        assertTrue(vm.ui.value.mensaje.orEmpty().contains("403"))
    }
    @Test fun error404IndicaBackendDesactualizado() = runTest(dispatcher) {
        val respuesta = retrofit2.Response.error<PerfilDatos>(
            404,
            ResponseBody.create(null, "")
        )
        coEvery { repo.leer() } throws retrofit2.HttpException(respuesta)
        val vm = CuentaViewModel(repo)
        vm.cargarPerfil(); advanceUntilIdle()
        assertFalse(vm.ui.value.perfilCargado)
        assertTrue(vm.ui.value.mensaje.orEmpty().contains("Render"))
    }
}

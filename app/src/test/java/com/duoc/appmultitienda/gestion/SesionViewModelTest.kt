package com.duoc.appmultitienda.gestion

import com.duoc.appmultitienda.core.data.InventarioGateway
import com.duoc.appmultitienda.core.model.Datos
import com.duoc.appmultitienda.core.model.FalloDatos
import com.duoc.appmultitienda.gestion.viewmodel.SesionViewModel
import io.mockk.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SesionViewModelTest {
    private val principal = StandardTestDispatcher()
    private val repo = mockk<InventarioGateway>(relaxed = true)

    @Before fun preparar() {
        Dispatchers.setMain(principal)
        every { repo.datos } returns MutableStateFlow(Datos())
        coEvery { repo.preferencias.leer("usuario-recordado") } returns null
    }

    @After fun terminar() { Dispatchers.resetMain() }

    @Test fun restauraAntesDePermitirOtroIngreso() = runTest(principal) {
        val vm = SesionViewModel(repo)
        assertTrue(vm.acceso.value.ocupado)
        advanceUntilIdle()
        coVerify(exactly = 1) { repo.restaurar() }
        assertFalse(vm.acceso.value.ocupado)
    }

    @Test fun ingresoRecordadoLimpiaLaClave() = runTest(principal) {
        val vm = SesionViewModel(repo)
        advanceUntilIdle()
        vm.editar("ana", "ClaveDePrueba", true)
        vm.login()
        advanceUntilIdle()
        coVerify { repo.login("ana", "ClaveDePrueba", true) }
        assertEquals("", vm.acceso.value.clave)
    }

    @Test fun tokenVencidoPermiteVolverAlLogin() = runTest(principal) {
        coEvery { repo.restaurar() } throws FalloDatos("Sesión finalizada", status = 401)
        val vm = SesionViewModel(repo)
        advanceUntilIdle()
        assertEquals("Sesión finalizada", vm.acceso.value.mensaje)
        assertFalse(vm.acceso.value.ocupado)
    }
}

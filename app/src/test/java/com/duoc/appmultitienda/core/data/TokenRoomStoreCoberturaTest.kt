package com.duoc.appmultitienda.core.data

import android.content.Context
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.security.GeneralSecurityException

/** Comprueba la lógica Room con DAO simulado. La prueba instrumentada existente verifica SQLite real. */
class TokenRoomStoreCoberturaTest {
    private val contexto = mockk<Context>(relaxed = true)
    private val base = mockk<SesionRoomDatabase>()
    private val dao = mockk<SesionDao>()
    private val servidor = "https://pruebas.invalid/"

    @Before fun preparar() {
        mockkConstructor(CifradoTokenSesion::class)
        every { base.sesionDao() } returns dao
        coEvery { dao.guardar(any()) } just Runs
        coEvery { dao.leer(any()) } returns null
        every { anyConstructed<CifradoTokenSesion>().cifrar(any(), any()) } returns "texto-aes-ficticio"
        every { anyConstructed<CifradoTokenSesion>().descifrar(any(), any()) } returns "jwt-prueba"
    }
    @After fun limpiar() { unmockkConstructor(CifradoTokenSesion::class) }
    private fun store() = TokenRoomStore(contexto, base, importarLegado = false, servidor = servidor)

    @Test fun guardarCifraTokenAntesDeGuardarloEnDao() = runTest {
        store().guardar("jwt-original")
        verify { anyConstructed<CifradoTokenSesion>().cifrar("jwt-original", servidor) }
        coVerify { dao.guardar(SesionEntity(servidor, "texto-aes-ficticio")) }
    }

    @Test fun leerTokenExistenteLoDescifraParaRestaurarSesion() = runTest {
        coEvery { dao.leer(servidor) } returns SesionEntity(servidor, "texto-aes-ficticio")
        assertEquals("jwt-prueba", store().leer())
        verify { anyConstructed<CifradoTokenSesion>().descifrar("texto-aes-ficticio", servidor) }
    }

    @Test fun cerrarSesionConservaFilaVaciaComoTombstone() = runTest {
        store().borrar()
        coVerify { dao.guardar(SesionEntity(servidor, null)) }
    }

    @Test fun primeraLecturaSinDatosCreaFilaVaciaYNoRestaura() = runTest {
        assertNull(store().leer())
        coVerify { dao.guardar(SesionEntity(servidor, null)) }
    }

    @Test fun filaVaciaImpideReimportarTokenCerrado() = runTest {
        coEvery { dao.leer(servidor) } returns SesionEntity(servidor,null)
        assertNull(store().leer())
        coVerify(exactly = 0) { dao.guardar(any()) }
    }

    @Test fun tokenCifradoCorruptoSeInvalida() = runTest {
        coEvery { dao.leer(servidor) } returns SesionEntity(servidor, "corrupto")
        every { anyConstructed<CifradoTokenSesion>().descifrar(any(), any()) } throws GeneralSecurityException("clave inválida")
        assertNull(store().leer())
        coVerify { dao.guardar(SesionEntity(servidor, null)) }
    }

    @Test fun formatoDeCifradoInvalidoSeInvalida() = runTest {
        coEvery { dao.leer(servidor) } returns SesionEntity(servidor, "corrupto")
        every { anyConstructed<CifradoTokenSesion>().descifrar(any(), any()) } throws IllegalArgumentException("token incompleto")
        assertNull(store().leer())
        coVerify { dao.guardar(SesionEntity(servidor, null)) }
    }
}

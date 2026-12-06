package com.duoc.appmultitienda.core.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Usa una BASE DE DATOS DE PRUEBA separada y desactiva la importacion legada.
 * No altera la sesion real del usuario ni necesita conectarse a Render.
 */
@RunWith(AndroidJUnit4::class)
class TokenRoomInstrumentadoTest {
    @Test
    fun tokenCifradoPersisteAlReabrirRoomYSeBorraConLogout() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val nombreBase = "sesion_prueba_${System.nanoTime()}.db"
        val urlPrueba = "https://backend-pruebas.invalid/"
        var base = Room.databaseBuilder(
            contexto, SesionRoomDatabase::class.java, nombreBase,
        ).build()

        try {
            val tokenFicticio = "token-ficticio-para-probar-persistencia"
            val primerAcceso = TokenRoomStore(
                contexto, base, importarLegado = false, servidor = urlPrueba,
            )
            assertNull(primerAcceso.leer())
            primerAcceso.guardar(tokenFicticio)

            // Room contiene SOLO el dato cifrado (no el token en texto claro).
            val cifrado = base.sesionDao().leer(urlPrueba)?.tokenCifrado
            assertTrue("No se guardo el token cifrado", !cifrado.isNullOrBlank())
            assertNotEquals(tokenFicticio, cifrado)

            base.close() // simula cerrar la aplicacion
            base = Room.databaseBuilder(
                contexto, SesionRoomDatabase::class.java, nombreBase,
            ).build() // simula volver a abrirla

            val segundoAcceso = TokenRoomStore(
                contexto, base, importarLegado = false, servidor = urlPrueba,
            )
            assertEquals(tokenFicticio, segundoAcceso.leer())

            segundoAcceso.borrar()
            assertNull(segundoAcceso.leer())
            assertNull(base.sesionDao().leer(urlPrueba)?.tokenCifrado)
        } finally {
            base.close()
            contexto.deleteDatabase(nombreBase)
        }
    }
}

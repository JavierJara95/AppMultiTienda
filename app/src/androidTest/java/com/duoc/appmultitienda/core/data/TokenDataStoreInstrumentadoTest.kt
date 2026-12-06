package com.duoc.appmultitienda.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Ejecutar ÚNICAMENTE en una instalación/emulador de pruebas: sustituye y elimina
 * la sesión local de esa instalación. No se conecta al backend ni expone un token real.
 */
@RunWith(AndroidJUnit4::class)
class TokenDataStoreInstrumentadoTest {
    @Test
    fun tokenCifradoPersisteEntreInstanciasYSeBorraAlCerrarSesion() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val primerAcceso = TokenDataStore(contexto)
        // Solo en un emulador dedicado a pruebas: la prueba debe comenzar sin sesión.
        assertNull("Usa un emulador de pruebas sin una sesión iniciada", primerAcceso.leer())
        try {
            val tokenFicticio = "token-ficticio-para-comprobar-persistencia"
            primerAcceso.guardar(tokenFicticio)
            val segundaInstancia = TokenDataStore(contexto)
            assertEquals(tokenFicticio, segundaInstancia.leer())
        } finally {
            primerAcceso.borrar()
        }
        assertNull(TokenDataStore(contexto).leer())
    }
}

package com.duoc.appmultitienda.core

import com.duoc.appmultitienda.core.validation.CuentaValidator
import org.junit.Assert.*
import org.junit.Test

class CuentaValidatorTest {
    @Test fun perfilAceptaDatosValidos() = assertTrue(CuentaValidator.perfil("Ana Demo", "ana@example.com").isEmpty())
    @Test fun perfilRechazaNombreYCorreo() = assertEquals(setOf("nombre", "correo"), CuentaValidator.perfil(" ", "correo").keys)
    @Test fun perfilRechazaLongitudes() = assertEquals(setOf("nombre", "correo"), CuentaValidator.perfil("x".repeat(81), "a".repeat(121)+"@x.cl").keys)
    @Test fun cambioRechazaCamposInvalidos() = assertEquals(setOf("actual", "nueva", "confirmar"), CuentaValidator.cambio("", "123", "321").keys)
    @Test fun cambioNoAceptaReutilizacion() = assertTrue("nueva" in CuentaValidator.cambio("Clave1234", "Clave1234", "Clave1234"))
    @Test fun cambioAceptaNuevaClave() = assertTrue(CuentaValidator.cambio("Clave1234", "Nueva1234", "Nueva1234").isEmpty())
    @Test fun claveLimitaBytesUtf8() = assertTrue("nueva" in CuentaValidator.clave("ñ".repeat(37), "ñ".repeat(37)))
    @Test fun claveRechazaEspacios() = assertTrue("nueva" in CuentaValidator.clave("        ", "        "))
    @Test fun recuperacionValidaCodigoYUsuario() = assertEquals(setOf("usuario", "codigo"), CuentaValidator.recuperacion("?", "abc", "Nueva1234", "Nueva1234").keys)
    @Test fun recuperacionAceptaCodigoCompleto() = assertTrue(CuentaValidator.recuperacion(" Ana ", "a".repeat(43), "Nueva1234", "Nueva1234").isEmpty())
}

package com.duoc.appmultitienda.core

import com.duoc.appmultitienda.core.navigation.Rutas
import org.junit.Assert.*
import org.junit.Test

class RutasCoberturaAdicionalTest {
    @Test fun conjuntosDeRutasSePuedenConsultar() {
        assertTrue(Rutas.gestion.isNotEmpty())
        assertTrue(Rutas.gerencia.isNotEmpty())
        assertTrue(Rutas.operacion.isNotEmpty())
        assertTrue(Rutas.titulos.isNotEmpty())
    }
}

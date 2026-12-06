package com.duoc.appmultitienda.core

import com.duoc.appmultitienda.core.validation.CatalogoValidator
import org.junit.Assert.*
import org.junit.Test

class CatalogoValidatorTest {
    @Test fun productoValido() = assertTrue(CatalogoValidator.validar("DEMO-01", "7801234567890", "Producto demo", "Despensa", "ud", "A-01", "0", listOf("SUC-01")).isEmpty())
    @Test fun camposVacios() = assertEquals(setOf("sku", "barras", "nombre", "categoria", "unidad", "ubicacion", "minimo", "sucursales"), CatalogoValidator.validar("", "", "", "", "", "", "", emptyList()).keys)
    @Test fun minimoNegativoOExcedido() {
        for (m in listOf("-1", "1000001", "1.5", "2147483648")) assertTrue("minimo" in CatalogoValidator.validar("DEMO-01", "7801234567890", "Producto demo", "Despensa", "ud", "A-01", m, listOf("SUC-01")))
    }
}

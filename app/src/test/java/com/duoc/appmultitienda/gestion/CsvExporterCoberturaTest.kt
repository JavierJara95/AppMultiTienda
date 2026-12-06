package com.duoc.appmultitienda.gestion

import com.duoc.appmultitienda.core.model.*
import com.duoc.appmultitienda.gestion.export.CsvExporter
import com.duoc.appmultitienda.gestion.export.FiltrosReporte
import com.duoc.appmultitienda.gestion.model.CsvExportador
import com.duoc.appmultitienda.gestion.model.FilaReporte
import org.junit.Assert.*
import org.junit.Test

/** Pruebas del exportador real (sin mocks): formatos, filtros y seguridad de celdas. */
class CsvExporterCoberturaTest {
    private val tienda = Sucursal("SUC-01", "Casa central", "Alameda", true, "enc", "", true)
    private val otra = Sucursal("SUC-02", "Bodega", "Norte", true, "enc", "", true)
    private val articulo = Producto("SKU-1", "7801234567890", "Café \"Premium\"", "Café", "ud", "B1")
    private val existencia = Existencia(tienda.id, articulo, 1, 3, 2L)
    private val otroStock = Existencia(otra.id, articulo.copy(sku = "SKU-2"), 0, 2, 1L)
    private val entrada = Movimiento("M1", tienda.id, articulo.sku, "ENTRADA", 2, 1, 3, "=1+2", "COMPRA", "op", "2026-04-20T12:00:00Z", "")
    private val salida = Movimiento("M2", otra.id, "SKU-2", "SALIDA", 1, 2, 1, "Venta", "REF", "op", "2026-04-21T12:00:00Z", "")
    private val anterior = Movimiento("M3", tienda.id, articulo.sku, "ENTRADA", 2, 0, 2, "Antes", "", "op", "2026-01-01T12:00:00Z", "")
    private val malFecha = Movimiento("M4", tienda.id, articulo.sku, "ENTRADA", 2, 0, 2, "Sin fecha", "", "op", "fecha-invalida", "")
    private val conteo = Conteo("C1", tienda.id, articulo.sku, 5, 3, "Revisión", "op", "2026-04-20T12:00:00Z", "PENDIENTE", 2L, "", "", "", "")
    private val otroConteo = conteo.copy(id = "C2", tiendaId = otra.id, instanteUtc = "2026-01-01T12:00:00Z")
    private val snap = Snapshot(
        sucursales = listOf(tienda, otra),
        existencias = listOf(existencia, otroStock),
        movimientos = listOf(entrada, salida, anterior, malFecha),
        conteos = listOf(conteo, otroConteo),
        actualizadoUtc = "2026-04-21T10:00:00Z",
    )
    private fun filtro(tipo: String = "Movimientos") = FiltrosReporte(
        tipo = tipo, tiendaId = "SUC-01", desde = "2026-04-20", hasta = "2026-04-21"
    )

    @Test fun movimientosFiltraSucursalPeriodoYTipo() {
        assertEquals(listOf(entrada), CsvExporter.movimientos(snap, filtro()))
        assertTrue(CsvExporter.movimientos(snap, filtro().copy(movimiento = "SALIDA")).isEmpty())
        assertEquals(2, CsvExporter.movimientos(snap, filtro().copy(tiendaId = "TODAS")).size)
    }

    @Test fun entradasConFechaInvalidaNoGeneranFilas() {
        val result = CsvExporter.movimientos(snap, filtro().copy(desde = "2026-05-01", hasta = "2026-05-31"))
        assertTrue(result.isEmpty())
    }

    @Test fun conteosFiltraSucursalYFecha() {
        assertEquals(listOf(conteo), CsvExporter.conteos(snap, filtro("Diferencias")))
        assertTrue(CsvExporter.conteos(snap, filtro("Diferencias").copy(desde = "2026-06-01", hasta = "2026-06-30")).isEmpty())
    }

    @Test fun stockFiltraSucursalYSinFiltroDevuelveTodas() {
        assertEquals(listOf(existencia), CsvExporter.stock(snap, filtro("Stock")))
        assertEquals(2, CsvExporter.stock(snap, filtro("Stock").copy(tiendaId = "TODAS")).size)
    }

    @Test fun generarMovimientosIncluyeCabeceraBomYProtegeFormulas() {
        val d = CsvExporter.generar(snap, filtro())
        assertEquals(1, d.registros)
        assertEquals("Movimientos", d.tipo)
        assertEquals("Casa central", d.ubicacion)
        assertTrue(d.nombre.endsWith(".csv"))
        assertTrue(d.contenido.startsWith("\uFEFF"))
        assertTrue(d.contenido.contains("\"'=1+2\""))
        assertTrue(d.contenido.contains("\"saldo_final\""))
        assertTrue(d.contenido.endsWith("\r\n"))
    }

    @Test fun generarDiferenciasIncluyeCantidadNegativaYEncabezado() {
        val d = CsvExporter.generar(snap, filtro("Diferencias"))
        assertEquals(1, d.registros)
        assertTrue(d.contenido.contains("\"diferencia\""))
        assertTrue(d.contenido.contains("\"-2\""))
        assertTrue(d.contenido.contains("\"C1\""))
    }

    @Test fun generarStockIncluyeEstadosDeStockYEscapaComillas() {
        val d = CsvExporter.generar(snap, filtro("Stock").copy(tiendaId = "TODAS"))
        assertEquals(2, d.registros)
        assertEquals("Todas las sucursales", d.ubicacion)
        assertTrue(d.contenido.contains("\"Stock bajo\""))
        assertTrue(d.contenido.contains("\"Quiebre\""))
        assertTrue(d.contenido.contains("Café \"\"Premium\"\""))
    }

    @Test fun periodoInvertidoSeRechazaAntesDeExportar() {
        try {
            CsvExporter.generar(snap, filtro().copy(desde = "2026-04-22", hasta = "2026-04-20"))
            fail("La exportación debe rechazar fechas invertidas")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("Periodo"))
        }
    }

    @Test fun sinMovimientosMantieneCabeceraConCeroRegistros() {
        val d = CsvExporter.generar(Snapshot(), filtro())
        assertEquals(0, d.registros)
        assertTrue(d.contenido.contains("\"saldo_final\""))
    }

    @Test fun exportadorDeGerenciaEscapaComillasYAgregaCabecera() {
        val csv = CsvExportador.generar(listOf(FilaReporte("M1", "SUC-01", "Producto \"Especial\"", "ENTRADA", 5, "2026-04-20T00:00:00Z")))
        assertTrue(csv.startsWith("\uFEFFid,sucursal,producto"))
        assertTrue(csv.contains("\"Producto \"\"Especial\"\"\""))
        assertTrue(csv.endsWith("\r\n"))
        assertEquals("\uFEFFid,sucursal,producto,tipo,cantidad,fecha_utc\r\n", CsvExportador.generar(emptyList()))
    }
}

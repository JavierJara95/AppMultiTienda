package cl.multitienda.reportes;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class ReportesTest {
    final ObjectMapper mapper = new ObjectMapper();
    @Test void exigeRolYPrivilegio() throws Exception {
        assertTrue(ReportesController.permitido(mapper.readTree("{\"rol\":\"GERENCIA\",\"permisos\":[\"reportes\"]}")));
        assertFalse(ReportesController.permitido(mapper.readTree("{\"rol\":\"GERENCIA\",\"permisos\":[]}")));
        assertFalse(ReportesController.permitido(mapper.readTree("{\"rol\":\"OPERADOR\",\"permisos\":[\"reportes\"]}")));
    }
    @Test void filtraYMapeaNombreDelProducto() throws Exception {
        var datos = mapper.readTree("""
            {"sucursales":[{"id":"SUC-01"},{"id":"SUC-02"}],
             "existencias":[{"tiendaId":"SUC-01","producto":{"sku":"A","nombre":"Arroz"}}],
             "movimientos":[{"id":"M1","tiendaId":"SUC-01","sku":"A","tipo":"ENTRADA","cantidad":2},
                            {"id":"M2","tiendaId":"SUC-02","sku":"B","cantidad":4}]}
            """);
        var reporte = ReportesController.construir(datos,"SUC-01");
        assertEquals(1,reporte.filas().size()); assertEquals("Arroz",reporte.filas().get(0).producto());
        assertEquals(2,ReportesController.construir(datos,null).filas().size());
        assertThrows(ResponseStatusException.class, () -> ReportesController.construir(datos,"SUC-99"));
    }
    @Test void rechazaRespuestaIncompleta() throws Exception {
        assertThrows(ResponseStatusException.class, () -> ReportesController.construir(mapper.readTree("{}"),null));
    }
}

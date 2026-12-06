package cl.multitienda.reportes;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@RestController
@RequestMapping("/api/reportes")
@SecurityRequirement(name = "bearer")
public class ReportesController {
    private final RestClient inventario;
    private final JdbcTemplate db;
    public ReportesController(RestClient inventario, JdbcTemplate db) { this.inventario = inventario; this.db = db; }
    public record Solicitud(String sucursalId) {}
    public record Sucursal(String id, String nombre, String direccion, boolean activa) {}
    public record Fila(String id, String sucursalId, String producto, String tipo, int cantidad, String fechaUtc) {}
    public record Reporte(List<Sucursal> sucursales, List<Fila> filas) {}

    private JsonNode consultar(String ruta, String autorizacion) {
        try {
            var resultado = inventario.get().uri(ruta).header("Authorization", autorizacion).retrieve().body(JsonNode.class);
            if (resultado == null || !resultado.isObject()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Respuesta inválida de inventario");
            return resultado;
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 401 || e.getStatusCode().value() == 403)
                throw new ResponseStatusException(e.getStatusCode(), "Sesión o permiso inválido");
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Inventario rechazó la consulta");
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Inventario no disponible");
        }
    }
    static boolean permitido(JsonNode cuenta) {
        if (!Set.of("ADMIN", "GERENCIA").contains(cuenta.path("rol").asText())) return false;
        for (JsonNode p : cuenta.path("permisos")) if (p.asText().equals("reportes")) return true;
        return false;
    }
    static Reporte construir(JsonNode snapshot, String sucursal) {
        var sucursales = new ArrayList<Sucursal>();
        var nombres = new HashMap<String,String>();
        var filas = new ArrayList<Fila>();
        if (!snapshot.path("sucursales").isArray() || !snapshot.path("existencias").isArray() || !snapshot.path("movimientos").isArray())
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Inventario incompleto");
        for (JsonNode s : snapshot.path("sucursales"))
            sucursales.add(new Sucursal(s.path("id").asText(), s.path("nombre").asText(), s.path("direccion").asText(), s.path("activa").asBoolean()));
        if (sucursal != null && sucursales.stream().noneMatch(s -> s.id().equals(sucursal)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sucursal inexistente");
        for (JsonNode e : snapshot.path("existencias")) {
            var p = e.path("producto");
            nombres.put(e.path("tiendaId").asText() + ":" + p.path("sku").asText(), p.path("nombre").asText());
        }
        for (JsonNode m : snapshot.path("movimientos")) {
            String tienda = m.path("tiendaId").asText(), sku = m.path("sku").asText();
            if (sucursal == null || sucursal.equals(tienda)) filas.add(new Fila(m.path("id").asText(), tienda,
                nombres.getOrDefault(tienda + ":" + sku, sku), m.path("tipo").asText(), m.path("cantidad").asInt(), m.path("instanteUtc").asText()));
        }
        return new Reporte(sucursales, filas);
    }
    @PostMapping("/consultas")
    public Reporte consultarReporte(@RequestHeader(value = "Authorization", required = false) String autorizacion,
                                    @RequestBody Solicitud solicitud) {
        if (autorizacion == null || !autorizacion.matches("Bearer [A-Za-z0-9_-]{43}"))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        String sucursal = solicitud == null ? null : solicitud.sucursalId();
        if (sucursal != null && !sucursal.matches("[A-Za-z0-9-]{1,40}")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var cuenta = consultar("/api/sesion", autorizacion);
        if (!permitido(cuenta)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var reporte = construir(consultar("/api/inventario", autorizacion), sucursal);
        // La base propia registra la consulta; no duplica el inventario ni almacena tokens.
        db.update("insert into consultas_reportes(actor,sucursal,registros) values(?,?,?)", cuenta.path("id").asText(), sucursal, reporte.filas().size());
        return reporte;
    }
}

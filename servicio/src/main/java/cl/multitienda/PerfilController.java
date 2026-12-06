package cl.multitienda;

import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/mi-cuenta/perfil")
public class PerfilController {
    private final JdbcTemplate db;
    public PerfilController(JdbcTemplate db) { this.db = db; }
    public record Perfil(String nombreVisible, String correo) {}

    @GetMapping
    public Perfil leer(Principal actor) {
        return db.query("select nombre, nombre_visible, correo from cuentas where nombre=? and activa=true",
            (rs, i) -> {
                String visible = rs.getString("nombre_visible");
                return new Perfil(visible == null || visible.isBlank() ? rs.getString("nombre") : visible,
                    rs.getString("correo"));
            }, actor.getName())
            .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @PutMapping
    public Perfil actualizar(Principal actor, @RequestBody Perfil datos) {
        if (datos == null || datos.nombreVisible() == null || datos.correo() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Completa los campos");
        String nombre = datos.nombreVisible().trim();
        String correo = datos.correo().trim();
        if (nombre.length() < 2 || nombre.length() > 80 || correo.length() > 120 ||
            !correo.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Perfil inválido");
        if (db.update("update cuentas set nombre_visible=?, correo=? where nombre=? and activa=true",
            nombre, correo, actor.getName()) != 1)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return new Perfil(nombre, correo);
    }
}

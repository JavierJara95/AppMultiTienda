package cl.multitienda;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Recuperación asistida: el administrador verifica la identidad fuera de la app y entrega un código de un solo uso. */
@RestController
public class RecuperacionController {
    private final JdbcTemplate db;
    private final SecureRandom random = new SecureRandom();
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    public RecuperacionController(JdbcTemplate db) { this.db = db; }
    public record Codigo(String codigo, int minutos) {}
    public record Solicitud(String usuario, String codigo, String nueva) {}
    private String hash(String nombre) {
        return db.query("select hash from cuentas where nombre=? and activa=true for update",
            (rs,i) -> rs.getString(1), nombre).stream().findFirst().orElse(null);
    }
    private String huella(String codigo, String hash) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest((codigo + ":" + hash).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private ResponseStatusException invalido() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Código inválido o vencido");
    }
    @PostMapping("/api/usuarios/{nombre}/recuperacion")
    @Transactional
    public Codigo emitir(Principal actor, @PathVariable String nombre) {
        var admins = db.query("select rol,permisos from cuentas where nombre=? and activa=true", (rs,i) ->
            rs.getString(1).equals("ADMIN") && Arrays.asList(rs.getString(2).split(",")).contains("usuarios"), actor.getName());
        if (admins.isEmpty() || !admins.get(0)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        String hash = hash(nombre);
        if (hash == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        byte[] bytes = new byte[32]; random.nextBytes(bytes);
        String codigo = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("delete from recuperaciones where nombre=?", nombre);
        db.update("insert into recuperaciones(nombre,huella,vence) values(?,?,?)", nombre,
            huella(codigo, hash), OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(30));
        return new Codigo(codigo, 30);
    }
    @PostMapping("/api/recuperacion/confirmar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void confirmar(@RequestBody Solicitud s) {
        if (s == null || s.usuario() == null || s.codigo() == null || s.nueva() == null ||
            !s.codigo().matches("[A-Za-z0-9_-]{43}") || s.nueva().isBlank() || s.nueva().length() < 8 ||
            s.nueva().getBytes(StandardCharsets.UTF_8).length > 72) throw invalido();
        String nombre = s.usuario().trim().toLowerCase(Locale.ROOT);
        String hash = hash(nombre);
        if (hash == null) throw invalido();
        int consumido = db.update("delete from recuperaciones where nombre=? and huella=? and vence>CURRENT_TIMESTAMP",
            nombre, huella(s.codigo(), hash));
        if (consumido != 1) throw invalido();
        db.update("update cuentas set hash=? where nombre=?", encoder.encode(s.nueva()), nombre);
        db.update("delete from sesiones where nombre=?", nombre);
    }
}

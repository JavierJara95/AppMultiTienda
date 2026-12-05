package cl.multitienda;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Tokens {
    private final JdbcTemplate db;
    private final SecureRandom aleatorio = new SecureRandom();
    public Tokens(JdbcTemplate db) { this.db = db; }

    private String huella(String token) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Transactional
    public String emitir(String nombre) {
        byte[] bytes = new byte[32];
        aleatorio.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("delete from sesiones where vence <= CURRENT_TIMESTAMP");
        int creadas = db.update("""
            insert into sesiones(huella,nombre,vence)
            select ?,nombre,? from cuentas where nombre=? and activa=true
            """, huella(token), OffsetDateTime.now(ZoneOffset.UTC).plusHours(8), nombre);
        if (creadas != 1) throw new org.springframework.security.authentication.BadCredentialsException("Cuenta inactiva");
        return token;
    }

    public Optional<Authentication> validar(String token) {
        if (token.length() != 43) return Optional.empty();
        return db.query("""
            select c.nombre,c.permisos from sesiones s join cuentas c on c.nombre=s.nombre
            where s.huella=? and s.vence>CURRENT_TIMESTAMP and c.activa=true
            """, (rs, fila) -> (Authentication) UsernamePasswordAuthenticationToken.authenticated(
                rs.getString("nombre"), null, Arrays.stream(rs.getString("permisos").split(","))
                    .map(SimpleGrantedAuthority::new).toList()), huella(token)).stream().findFirst();
    }

    public void revocar(String token) { db.update("delete from sesiones where huella=?", huella(token)); }
}

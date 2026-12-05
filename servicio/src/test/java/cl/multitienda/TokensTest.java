package cl.multitienda;

import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.junit.jupiter.api.Assertions.*;

class TokensTest {
    JdbcTemplate db;
    Tokens tokens;
    @BeforeEach void preparar() {
        db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1"));
        db.execute("create table cuentas(nombre varchar primary key, permisos varchar, activa boolean)");
        db.execute("create table sesiones(huella char(64) primary key, nombre varchar, vence timestamp with time zone)");
        db.update("insert into cuentas values('ana','conteo',true)");
        tokens = new Tokens(db);
    }
    @Test void emiteValidaYRevoca() {
        String token = tokens.emitir("ana");
        assertEquals("ana", tokens.validar(token).orElseThrow().getName());
        assertNotEquals(token, db.queryForObject("select huella from sesiones",String.class));
        tokens.revocar(token);
        assertTrue(tokens.validar(token).isEmpty());
    }
    @Test void aplicaPermisosActualesYDesactivacion() {
        String token = tokens.emitir("ana");
        db.update("update cuentas set permisos='movimiento'");
        assertEquals("movimiento",tokens.validar(token).orElseThrow().getAuthorities().iterator().next().getAuthority());
        db.update("update cuentas set activa=false");
        assertTrue(tokens.validar(token).isEmpty());
    }
    @Test void rechazaVencidoODesconocido() {
        String token = tokens.emitir("ana");
        db.update("update sesiones set vence=CURRENT_TIMESTAMP");
        assertTrue(tokens.validar(token).isEmpty());
        assertTrue(tokens.validar("x".repeat(43)).isEmpty());
    }
}

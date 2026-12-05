package cl.multitienda;

import java.util.Set;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class AdministracionTest {
    UsuariosApp app;
    JdbcTemplate db;
    @BeforeEach void crearBase() {
        db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1"));
        db.execute("create table cuentas(nombre varchar primary key, hash varchar, rol varchar, permisos varchar, activa boolean default true not null)");
        db.execute("create table sesiones(nombre varchar)");
        app = new UsuariosApp(db);
        app.guardar(new UsuariosApp.Alta("admin","ClavePrueba1","ADMIN",Set.of("usuarios")));
    }
    @Test void adminRestableceClaveYRevocaSesiones() {
        app.guardar(new UsuariosApp.Alta("operador","ClaveInicial1","OPERADOR",Set.of("conteo")));
        // La contraseña no se almacena como texto plano y todas las sesiones se invalidan.
        db.update("insert into sesiones(nombre) values(?)", "operador");
        db.update("insert into sesiones(nombre) values(?)", "admin");
        app.restablecerClave(() -> "admin", "operador", new UsuariosApp.RestablecerClave("ClaveActualizada2"));
        var hash = app.login().loadUserByUsername("operador").getPassword();
        var encoder = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
        assertTrue(encoder.matches("ClaveActualizada2", hash.substring("{bcrypt}".length())));
        assertFalse(encoder.matches("ClaveInicial1", hash.substring("{bcrypt}".length())));
        assertEquals(0, db.queryForObject("select count(*) from sesiones where nombre='operador'", Integer.class));
        assertEquals(1, db.queryForObject("select count(*) from sesiones where nombre='admin'", Integer.class));
    }

    @Test void usuarioNoAdminNoPuedeCambiarClavesAjenas() {
        app.guardar(new UsuariosApp.Alta("operador","ClaveInicial1","OPERADOR",Set.of("conteo")));
        assertEquals(403, assertThrows(ResponseStatusException.class,
            () -> app.restablecerClave(() -> "operador", "admin",
                new UsuariosApp.RestablecerClave("NuevaClave123"))).getStatusCode().value());
    }

    @Test void noAceptaContrasenaCortaEnRestablecimiento() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> app.restablecerClave(() -> "admin", "admin",
                new UsuariosApp.RestablecerClave("corta"))).getStatusCode().value());
    }

    @Test void protegeUltimoAdministrador() {
        assertEquals(409, assertThrows(ResponseStatusException.class, () -> app.eliminar(() -> "admin","admin")).getStatusCode().value());
        assertThrows(ResponseStatusException.class, () -> app.modificar(() -> "admin","admin",new UsuariosApp.Acceso("OPERADOR",Set.of("conteo"),true)));
    }
    @Test void desactivaReactivaYElimina() {
        app.guardar(new UsuariosApp.Alta("prueba","ClavePrueba1","OPERADOR",Set.of("conteo")));
        app.modificar(() -> "admin","prueba",new UsuariosApp.Acceso("OPERADOR",Set.of("movimiento"),false));
        assertFalse(app.login().loadUserByUsername("prueba").isEnabled());
        app.modificar(() -> "admin","prueba",new UsuariosApp.Acceso("OPERADOR",Set.of("movimiento"),true));
        assertTrue(app.login().loadUserByUsername("prueba").isEnabled());
        app.eliminar(() -> "admin","prueba");
        assertEquals(1, app.listar().size());
    }
}

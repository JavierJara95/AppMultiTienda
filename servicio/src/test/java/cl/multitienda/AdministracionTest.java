package cl.multitienda;

import java.util.Set;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class AdministracionTest {
    UsuariosApp app;
    @BeforeEach void crearBase() {
        var db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:" + java.util.UUID.randomUUID() + ";DB_CLOSE_DELAY=-1"));
        db.execute("create table cuentas(nombre varchar primary key, hash varchar, rol varchar, permisos varchar, activa boolean default true not null)");
        db.execute("create table sesiones(nombre varchar)");
        app = new UsuariosApp(db);
        app.guardar(new UsuariosApp.Alta("admin","ClavePrueba1","ADMIN",Set.of("usuarios")));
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

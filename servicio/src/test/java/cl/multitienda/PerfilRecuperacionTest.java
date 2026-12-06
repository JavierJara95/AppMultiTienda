package cl.multitienda;

import java.util.Set;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

class PerfilRecuperacionTest {
    JdbcTemplate db;
    UsuariosApp app;
    PerfilController perfil;
    RecuperacionController recuperacion;
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    @BeforeEach void preparar() {
        db = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:"+java.util.UUID.randomUUID()+";DB_CLOSE_DELAY=-1"));
        db.execute("create table cuentas(nombre varchar primary key, hash varchar, rol varchar, permisos varchar, activa boolean default true, nombre_visible varchar default '', correo varchar default '')");
        db.execute("create table sesiones(nombre varchar)");
        db.execute("create table recuperaciones(nombre varchar primary key, huella char(64), vence timestamp with time zone)");
        app = new UsuariosApp(db); perfil = new PerfilController(db); recuperacion = new RecuperacionController(db);
        app.guardar(new UsuariosApp.Alta("admin","ClaveDemo123","ADMIN",Set.of("usuarios")));
        app.guardar(new UsuariosApp.Alta("ana","ClaveDemo123","OPERADOR",Set.of("conteo")));
    }
    String hash() { return db.queryForObject("select hash from cuentas where nombre='ana'", String.class); }
    @Test void perfilSeGuardaSoloEnCuentaPropia() {
        perfil.actualizar(() -> "ana", new PerfilController.Perfil("Ana Demo", "ana@example.com"));
        assertEquals("Ana Demo", perfil.leer(() -> "ana").nombreVisible());
        assertEquals("admin", perfil.leer(() -> "admin").nombreVisible());
        assertEquals("Ana Demo", app.sesion(() -> "ana").nombre());
        assertEquals("OPERADOR", app.sesion(() -> "ana").rol());
    }
    @Test void todosLosRolesPuedenEditarSuPropioPerfil() {
        for (var rol : Permisos.POR_ROL.entrySet()) {
            String usuario = "prueba_" + rol.getKey().toLowerCase(java.util.Locale.ROOT);
            app.guardar(new UsuariosApp.Alta(usuario, "ClaveDemo123", rol.getKey(), Set.copyOf(rol.getValue())));
            assertEquals(usuario, perfil.leer(() -> usuario).nombreVisible());
            var datos = new PerfilController.Perfil("Nombre " + rol.getKey(), usuario + "@example.com");
            assertEquals(datos, perfil.actualizar(() -> usuario, datos));
            assertEquals(datos, perfil.leer(() -> usuario));
            assertEquals(rol.getKey(), app.sesion(() -> usuario).rol());
            assertEquals(Set.copyOf(rol.getValue()), app.sesion(() -> usuario).permisos());
        }
    }
    @Test void cuentaInactivaNoPuedeLeerNiEditarPerfil() {
        db.update("update cuentas set activa=false where nombre='ana'");
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> perfil.leer(() -> "ana")).getStatusCode().value());
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> perfil.actualizar(() -> "ana", new PerfilController.Perfil("Ana Demo", "ana@example.com"))).getStatusCode().value());
    }
    @Test void perfilInvalidoEsRechazado() {
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> perfil.actualizar(() -> "ana", new PerfilController.Perfil("", "mal"))).getStatusCode().value());
    }
    @Test void recuperacionCambiaClaveRevocaSesionesYNoReutilizaCodigo() {
        var codigo = recuperacion.emitir(() -> "admin", "ana").codigo();
        db.update("insert into sesiones(nombre) values('ana')");
        var solicitud = new RecuperacionController.Solicitud("ana",codigo,"NuevaDemo123");
        recuperacion.confirmar(solicitud);
        assertTrue(encoder.matches("NuevaDemo123", hash())); assertFalse(encoder.matches("ClaveDemo123", hash()));
        assertEquals(0, db.queryForObject("select count(*) from sesiones", Integer.class));
        assertThrows(ResponseStatusException.class, () -> recuperacion.confirmar(solicitud));
    }
    @Test void recuperacionVencidaNoCambiaClave() {
        var codigo = recuperacion.emitir(() -> "admin", "ana").codigo();
        db.update("update recuperaciones set vence=?", java.time.OffsetDateTime.now().minusMinutes(1));
        assertThrows(ResponseStatusException.class, () -> recuperacion.confirmar(new RecuperacionController.Solicitud("ana",codigo,"NuevaDemo123")));
        assertTrue(encoder.matches("ClaveDemo123", hash()));
    }
    @Test void operadorNoPuedeEmitirCodigo() {
        assertEquals(403, assertThrows(ResponseStatusException.class, () -> recuperacion.emitir(() -> "ana", "admin")).getStatusCode().value());
    }
    @Test void cambioPropioRevocaSesionesYActualizaCredencial() {
        db.update("insert into sesiones(nombre) values('ana')");
        app.cambiarMiClave(() -> "ana", new UsuariosApp.CambioClave("ClaveDemo123", "NuevaDemo123"));
        assertTrue(encoder.matches("NuevaDemo123",hash())); assertFalse(encoder.matches("ClaveDemo123",hash()));
        assertEquals(0, db.queryForObject("select count(*) from sesiones",Integer.class));
    }
    @Test void claveActualIncorrectaNoCambiaHash() {
        var antes = hash();
        assertThrows(ResponseStatusException.class, () -> app.cambiarMiClave(() -> "ana", new UsuariosApp.CambioClave("Incorrecta", "NuevaDemo123")));
        assertEquals(antes, hash());
    }
}

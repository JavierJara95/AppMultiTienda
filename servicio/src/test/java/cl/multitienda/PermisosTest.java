package cl.multitienda;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Set;

class PermisosTest {
    @Test void operadorPuedeRecibirSoloConteo() {
        assertTrue(Permisos.validos("OPERADOR",Set.of("conteo")));
    }
    @Test void operadorNoPuedeCrearUsuarios() {
        assertFalse(Permisos.validos("OPERADOR",Set.of("usuarios")));
    }
    @Test void rechazaCuentaSinPrivilegios() {
        assertFalse(Permisos.validos("ADMIN",Set.of()));
    }
    @Test void rechazaRolDesconocido() {
        assertFalse(Permisos.validos("CLIENTE",Set.of("reportes")));
    }
}

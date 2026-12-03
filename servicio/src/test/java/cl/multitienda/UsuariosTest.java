package cl.multitienda;

import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class UsuariosTest {
    final JdbcTemplate db = mock(JdbcTemplate.class);
    final UsuariosApp app = new UsuariosApp(db);
    final UsuariosApp.Alta alta = new UsuariosApp.Alta("camila","Prueba-123","OPERADOR",Set.of("conteo"));

    @Test void guardaCuentaConHash() {
        app.guardar(alta);
        verify(db).update(anyString(),eq("camila"),argThat((String hash) -> hash.startsWith("$2")),eq("OPERADOR"),eq("conteo"));
    }
    @Test void duplicadoDevuelveConflicto() {
        when(db.update(anyString(),eq("camila"),anyString(),eq("OPERADOR"),eq("conteo")))
            .thenThrow(new DuplicateKeyException("duplicado"));
        assertEquals(409,assertThrows(ResponseStatusException.class,()->app.guardar(alta)).getStatusCode().value());
    }
}

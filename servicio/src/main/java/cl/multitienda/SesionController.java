package cl.multitienda;

import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/sesion/token")
public class SesionController {
    private final Tokens tokens;
    public SesionController(Tokens tokens) { this.tokens = tokens; }

    record Respuesta(String token) {}

    @PostMapping
    Respuesta entrar(Principal cuenta, @RequestHeader("Authorization") String cabecera) {
        if (!cabecera.regionMatches(true, 0, "Basic ", 0, 6))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return new Respuesta(tokens.emitir(cuenta.getName()));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void salir(@RequestHeader("Authorization") String cabecera) {
        if (!cabecera.regionMatches(true, 0, "Bearer ", 0, 7))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        tokens.revocar(cabecera.substring(7));
    }
}

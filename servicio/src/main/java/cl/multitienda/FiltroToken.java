package cl.multitienda;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

final class FiltroToken extends OncePerRequestFilter {
    private final Tokens tokens;
    FiltroToken(Tokens tokens) { this.tokens = tokens; }

    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain cadena)
            throws ServletException, IOException {
        String cabecera = req.getHeader("Authorization");
        if (cabecera != null && cabecera.regionMatches(true, 0, "Bearer ", 0, 7)) {
            var usuario = tokens.validar(cabecera.substring(7));
            if (usuario.isEmpty()) {
                res.setHeader("WWW-Authenticate", "Bearer");
                res.sendError(401);
                return;
            }
            var contexto = SecurityContextHolder.createEmptyContext();
            contexto.setAuthentication(usuario.get());
            SecurityContextHolder.setContext(contexto);
        }
        cadena.doFilter(req, res);
    }
}

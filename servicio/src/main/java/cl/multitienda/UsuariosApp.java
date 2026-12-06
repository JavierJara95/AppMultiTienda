package cl.multitienda;

import java.security.Principal;
import java.util.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
@RestController
public class UsuariosApp {
    private final JdbcTemplate db;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    public UsuariosApp(JdbcTemplate db) { this.db = db; }
    public static void main(String[] args) { SpringApplication.run(UsuariosApp.class,args); }

    record Alta(String nombre,String clave,String rol,Set<String> permisos) {}
    record Cuenta(String id,String nombre,String rol,List<String> tiendas,Set<String> permisos) {}

    @Bean SecurityFilterChain seguridad(HttpSecurity http, Tokens tokens) throws Exception {
        return http.csrf(c -> c.disable()).sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .addFilterBefore(new FiltroToken(tokens), org.springframework.security.web.authentication.www.BasicAuthenticationFilter.class)
            .authorizeHttpRequests(a -> a
            .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
            .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/mi-cuenta/perfil").authenticated()
            .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/mi-cuenta/perfil").authenticated()
            .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/recuperacion/confirmar").permitAll()
            .requestMatchers("/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**").permitAll()
            .requestMatchers("/api/usuarios/**").hasAuthority("usuarios")
            .anyRequest().authenticated()).httpBasic(b -> {}).build();
    }
    @Bean UserDetailsService login() {
        return nombre -> db.query("select * from cuentas where nombre=?", (rs,i) ->
            User.withUsername(rs.getString("nombre")).password("{bcrypt}"+rs.getString("hash"))
            .disabled(!rs.getBoolean("activa")).authorities(rs.getString("permisos").split(",")).build(), nombre).stream()
            .findFirst().orElseThrow(() -> new UsernameNotFoundException("Cuenta desconocida"));
    }
    @Bean ApplicationRunner inicializar() {
        return args -> {
            if(db.queryForObject("select count(*) from cuentas",Integer.class)==0)
                guardar(new Alta("admin",System.getenv("ADMIN_PASSWORD"),"ADMIN",Set.copyOf(Permisos.POR_ROL.get("ADMIN"))));
        };
    }
    @GetMapping("/api/sesion") Cuenta sesion(Principal p) {
        return db.queryForObject("select * from cuentas where nombre=?", (rs,i) -> {
            String rol=rs.getString("rol");
            var tiendas=List.of("SUC-01","SUC-02","SUC-03");
            if(rol.equals("OPERADOR") || rol.equals("ENCARGADO")) tiendas=List.of("SUC-01");
            String visible = rs.getString("nombre_visible");
            return new Cuenta(p.getName(), visible == null || visible.isBlank() ? p.getName() : visible, rol, tiendas, Set.of(rs.getString("permisos").split(",")));
        },p.getName());
    }
    /** Cambio autenticado de clave: no permite alterar cuentas ajenas ni roles. */
    record CambioClave(String actual, String nueva) {}

    @PutMapping("/api/mi-cuenta/clave")
    @org.springframework.transaction.annotation.Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cambiarMiClave(Principal actor, @RequestBody CambioClave solicitud) {
        if (solicitud == null || solicitud.actual() == null || solicitud.nueva() == null ||
            solicitud.nueva().isBlank() || solicitud.actual().equals(solicitud.nueva()) || solicitud.nueva().length() < 8 ||
            solicitud.nueva().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La nueva clave requiere al menos 8 caracteres (máximo 72 bytes)");

        String hash = db.query("select hash from cuentas where nombre=? and activa=true for update",
            (rs, fila) -> rs.getString("hash"), actor.getName()).stream().findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (!encoder.matches(solicitud.actual(), hash))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Contraseña actual incorrecta");
        db.update("update cuentas set hash=? where nombre=?", encoder.encode(solicitud.nueva()), actor.getName());
        // La próxima solicitud requiere iniciar sesión con la contraseña nueva.
        db.update("delete from sesiones where nombre=?", actor.getName());
    }

    /** Restablecimiento administrativo: verifica el rol real en BD y revoca todas las sesiones. */
    record RestablecerClave(String nueva) {}

    @PutMapping("/api/usuarios/{nombre}/clave")
    @org.springframework.transaction.annotation.Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restablecerClave(Principal actor, @PathVariable String nombre,
                                  @RequestBody RestablecerClave solicitud) {
        if (solicitud == null || solicitud.nueva() == null || solicitud.nueva().isBlank() ||
            solicitud.nueva().length() < 8 ||
            solicitud.nueva().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "La nueva contraseña debe tener entre 8 caracteres y 72 bytes");
        // La capa HTTP exige además la autoridad 'usuarios'.
        verificarCambio(actor.getName(), nombre, true);
        int actualizadas = db.update("update cuentas set hash=? where nombre=?",
            encoder.encode(solicitud.nueva()), nombre);
        if (actualizadas != 1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        db.update("delete from sesiones where nombre=?", nombre);
    }

    @GetMapping("/api/usuarios/roles") Map<String,List<String>> roles() { return Permisos.POR_ROL; }
    @PostMapping("/api/usuarios") @ResponseStatus(HttpStatus.CREATED)
    void guardar(@RequestBody Alta a) {
        if(a.nombre()==null || !a.nombre().matches("[a-z0-9._-]{3,40}") || a.clave()==null ||
           a.clave().length()<8 || a.clave().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72 ||
           !Permisos.validos(a.rol(),a.permisos()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Datos inválidos");
        try { db.update("insert into cuentas(nombre,hash,rol,permisos) values(?,?,?,?)",
            a.nombre(),encoder.encode(a.clave()),a.rol(),String.join(",",a.permisos())); }
        catch(DuplicateKeyException e) { throw new ResponseStatusException(HttpStatus.CONFLICT,"Usuario existente"); }
    }

    record Acceso(String rol, Set<String> permisos, boolean activa) {}
    record Resumen(String nombre, String rol, Set<String> permisos, boolean activa) {
        boolean administra() {
            return activa && rol.equals("ADMIN") && permisos.contains("usuarios");
        }
    }

    private List<Resumen> cuentas(boolean bloquear) {
        return db.query("select nombre, rol, permisos, activa from cuentas order by nombre" +
                (bloquear ? " for update" : ""), (rs,i) ->
                new Resumen(rs.getString("nombre"), rs.getString("rol"),
                    Set.of(rs.getString("permisos").split(",")), rs.getBoolean("activa")));
    }

    @GetMapping("/api/usuarios")
    List<Resumen> listar() { return cuentas(false); }

    private void verificarCambio(String actor, String nombre, boolean conservaGestion) {
        var filas = cuentas(true);
        if (filas.stream().noneMatch(c -> c.nombre().equals(actor) && c.administra()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var anterior = filas.stream().filter(c -> c.nombre().equals(nombre)).findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (anterior.administra() && !conservaGestion && filas.stream().filter(Resumen::administra).count() == 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Debe quedar un administrador activo");
    }

    @PutMapping("/api/usuarios/{nombre}")
    @org.springframework.transaction.annotation.Transactional
    public void modificar(Principal actor, @PathVariable String nombre, @RequestBody Acceso acceso) {
        if (!Permisos.validos(acceso.rol(), acceso.permisos()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        verificarCambio(actor.getName(), nombre, acceso.activa() && acceso.rol().equals("ADMIN")
            && acceso.permisos().contains("usuarios"));
        if (!acceso.activa()) db.update("delete from sesiones where nombre=?", nombre);
        db.update("update cuentas set rol=?, permisos=?, activa=? where nombre=?", acceso.rol(),
            String.join(",", acceso.permisos()), acceso.activa(), nombre);
    }

    @DeleteMapping("/api/usuarios/{nombre}")
    @org.springframework.transaction.annotation.Transactional
    public void eliminar(Principal actor, @PathVariable String nombre) {
        verificarCambio(actor.getName(), nombre, false);
        db.update("delete from cuentas where nombre=?", nombre);
    }
}

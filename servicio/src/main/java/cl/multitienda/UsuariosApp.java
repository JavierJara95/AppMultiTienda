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

    @Bean SecurityFilterChain seguridad(HttpSecurity http) throws Exception {
        return http.csrf(c -> c.disable()).sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a.requestMatchers("/api/usuarios/**").hasAuthority("usuarios")
            .anyRequest().authenticated()).httpBasic(b -> {}).build();
    }
    @Bean UserDetailsService login() {
        return nombre -> db.query("select * from cuentas where nombre=?", (rs,i) ->
            User.withUsername(rs.getString("nombre")).password("{bcrypt}"+rs.getString("hash"))
            .authorities(rs.getString("permisos").split(",")).build(), nombre).stream()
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
            return new Cuenta(p.getName(),p.getName(),rol,tiendas,Set.of(rs.getString("permisos").split(",")));
        },p.getName());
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
}

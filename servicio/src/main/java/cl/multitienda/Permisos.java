package cl.multitienda;
import java.util.*;
public final class Permisos {
    public static final Map<String,List<String>> POR_ROL = Map.of(
        "ADMIN", List.of("usuarios","catalogo","sucursales","reportes"),
        "OPERADOR", List.of("movimiento","conteo"),
        "ENCARGADO", List.of("movimiento","conteo","resolver","reposicion"),
        "GERENCIA", List.of("reportes"));
    public static boolean validos(String rol, Set<String> permisos) {
        return rol != null && POR_ROL.containsKey(rol) && permisos != null && !permisos.isEmpty()
            && POR_ROL.get(rol).containsAll(permisos);
    }
}

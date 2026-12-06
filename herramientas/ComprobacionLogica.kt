import com.duoc.appmultitienda.core.validation.*
import com.duoc.appmultitienda.core.navigation.Rutas
import com.duoc.appmultitienda.gestion.validation.GestionValidator
import com.duoc.appmultitienda.operador.validation.OperadorValidator

fun main() {
    var n = 0
    fun prueba(nombre: String, ok: Boolean) { check(ok) { nombre }; n++; println("OK $nombre") }
    prueba("perfil válido", CuentaValidator.perfil("Ana Demo", "ana@example.com").isEmpty())
    prueba("perfil inválido", CuentaValidator.perfil("", "correo").keys == setOf("nombre", "correo"))
    prueba("clave corta y confirmación", CuentaValidator.clave("123", "321").keys == setOf("nueva", "confirmar"))
    prueba("límite UTF-8", "nueva" in CuentaValidator.clave("ñ".repeat(37), "ñ".repeat(37)))
    prueba("no reutiliza clave", "nueva" in CuentaValidator.cambio("Anterior123", "Anterior123", "Anterior123"))
    prueba("recuperación válida", CuentaValidator.recuperacion("ana", "a".repeat(43), "Nueva1234", "Nueva1234").isEmpty())
    prueba("recuperación inválida", CuentaValidator.recuperacion("?", "abc", "Nueva1234", "Nueva1234").keys == setOf("usuario", "codigo"))
    prueba("producto válido", CatalogoValidator.validar("DEMO-01", "7801234567890", "Producto demo", "Despensa", "ud", "A-01", "0", listOf("SUC-01")).isEmpty())
    prueba("producto inválido", CatalogoValidator.validar("", "", "", "", "", "", "", emptyList()).size == 8)
    prueba("stock mínimo negativo", "minimo" in CatalogoValidator.validar("DEMO-01", "7801234567890", "Producto demo", "Despensa", "ud", "A-01", "-1", listOf("SUC-01")))
    prueba("entrada de stock", OperadorValidator.movimiento("2", "ENTRADA", 1) == null)
    prueba("salida superior al saldo", OperadorValidator.movimiento("2", "SALIDA", 1) != null)
    prueba("desborde stock", OperadorValidator.movimiento("1", "ENTRADA", Int.MAX_VALUE) != null)
    prueba("código válido", OperadorValidator.codigo("7801234567890") == null)
    prueba("login vacío", GestionValidator.login("", "").keys == setOf("usuario", "clave"))
    prueba("fecha inválida", GestionValidator.fechas("2026-02-31", "2026-03-01") != null)
    prueba("admin catálogo", Rutas.permiteAccion("ADMIN", setOf("catalogo"), "catalogo"))
    prueba("operador sin acceso a catálogo", !Rutas.permiteAccion("OPERADOR", setOf("catalogo"), "catalogo"))
    prueba("encargado resuelve", Rutas.permiteAccion("ENCARGADO", setOf("resolver"), "resolver"))
    prueba("operador sin permiso de revisión", !Rutas.permiteAccion("OPERADOR", setOf("conteo"), "revision"))
    println("$n comprobaciones de lógica pura superadas (no sustituye JUnit ni Android).")
}

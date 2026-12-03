package com.duoc.appmultitienda
import com.duoc.appmultitienda.core.model.Usuario

internal suspend fun autenticarPrueba(usuario: String, clave: String): Usuario {
        val cuenta = when (usuario.trim().lowercase()) {
            "op.alameda" -> Usuario("OPR-017", "Operador", "OPERADOR", listOf("SUC-01"))
            "enc.alameda" -> Usuario("ENC-004", "Encargado", "ENCARGADO", listOf("SUC-01"))
            "gerencia" -> Usuario("GER-001", "Gerencia", "GERENCIA", listOf("SUC-01", "SUC-02", "SUC-03"))
            "admin" -> Usuario("ADM-001", "Admin", "ADMIN", listOf("SUC-01", "SUC-02", "SUC-03"))
            else -> null
        }
        if (clave != "demo123" || cuenta == null) error("Credencial de prueba inválida")
    return cuenta.copy(permisos=setOf("catalogo","conteo","movimiento","resolver","reposicion","sucursales","reportes"))
}

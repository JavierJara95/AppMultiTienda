package com.duoc.appmultitienda.core.validation

object CuentaValidator {
    fun perfil(nombre: String, correo: String): Map<String, String> = buildMap {
        if (nombre.trim().length !in 2..80) put("nombre", "Escribe entre 2 y 80 caracteres.")
        if (correo.trim().length > 120 || !correo.trim().matches(Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")))
            put("correo", "Escribe un correo válido (máximo 120 caracteres).")
    }
    fun clave(nueva: String, confirmar: String): Map<String, String> = buildMap {
        if (nueva.isBlank() || nueva.length < 8 || nueva.toByteArray(Charsets.UTF_8).size > 72)
            put("nueva", "Usa al menos 8 caracteres y máximo 72 bytes.")
        if (nueva != confirmar) put("confirmar", "Las contraseñas no coinciden.")
    }
    fun cambio(actual: String, nueva: String, confirmar: String): Map<String, String> = buildMap {
        putAll(clave(nueva, confirmar))
        if (actual.isBlank()) put("actual", "Ingresa tu contraseña actual.")
        else if (actual == nueva) put("nueva", "Usa una contraseña diferente de la actual.")
    }
    fun recuperacion(usuario: String, codigo: String, nueva: String, confirmar: String): Map<String, String> = buildMap {
        putAll(clave(nueva, confirmar))
        if (!usuario.trim().lowercase().matches(Regex("[a-z0-9._-]{3,40}"))) put("usuario", "Usuario inválido.")
        if (!codigo.trim().matches(Regex("[A-Za-z0-9_-]{43}"))) put("codigo", "Ingresa el código completo que te entregó el administrador.")
    }
}

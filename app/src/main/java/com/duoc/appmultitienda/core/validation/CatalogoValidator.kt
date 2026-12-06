package com.duoc.appmultitienda.core.validation

object CatalogoValidator {
    fun validar(sku: String, barras: String, nombre: String, categoria: String, unidad: String,
                ubicacion: String, minimo: String, sucursales: List<String>): Map<String, String> = buildMap {
        if (!sku.trim().uppercase().matches(Regex("[A-Z0-9][A-Z0-9-]{2,19}"))) put("sku", "Usa 3 a 20 letras, números o guiones.")
        if (!barras.trim().matches(Regex("[0-9]{8,14}"))) put("barras", "Usa entre 8 y 14 dígitos.")
        if (nombre.trim().length !in 3..100) put("nombre", "Usa entre 3 y 100 caracteres.")
        if (categoria.trim().length !in 2..50) put("categoria", "Usa entre 2 y 50 caracteres.")
        if (unidad.trim().length !in 1..20) put("unidad", "Usa entre 1 y 20 caracteres.")
        if (ubicacion.trim().length !in 2..80) put("ubicacion", "Usa entre 2 y 80 caracteres.")
        if (minimo.toIntOrNull()?.let { it in 0..1_000_000 } != true) put("minimo", "Ingresa un entero entre 0 y 1.000.000.")
        if (sucursales.isEmpty()) put("sucursales", "Selecciona al menos una sucursal.")
    }
}

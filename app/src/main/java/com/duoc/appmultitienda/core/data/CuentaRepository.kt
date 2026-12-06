package com.duoc.appmultitienda.core.data

interface CuentaRepository {
    suspend fun leer(): PerfilDatos
    suspend fun guardar(datos: PerfilDatos): PerfilDatos
    suspend fun recuperar(datos: SolicitudRecuperacion)
    suspend fun cambiar(actual: String, nueva: String)
}

object CuentaRepositoryRemoto : CuentaRepository {
    override suspend fun leer() = CuentasRemotas.perfil()
    override suspend fun guardar(datos: PerfilDatos) = CuentasRemotas.actualizarPerfil(datos)
    override suspend fun recuperar(datos: SolicitudRecuperacion) = CuentasRemotas.recuperar(datos)
    override suspend fun cambiar(actual: String, nueva: String) = CuentasRemotas.cambiarMiClave(actual, nueva)
}

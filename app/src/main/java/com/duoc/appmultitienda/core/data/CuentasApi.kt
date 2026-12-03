package com.duoc.appmultitienda.core.data

import com.duoc.appmultitienda.BuildConfig
import com.duoc.appmultitienda.core.model.*
import okhttp3.Credentials
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

data class Alta(val nombre: String, val clave: String, val rol: String, val permisos: Set<String>)
interface CuentasApi {
    @GET("api/sesion") suspend fun sesion(@Header("Authorization") acceso: String): Usuario
    @GET("api/usuarios/roles") suspend fun roles(@Header("Authorization") acceso: String): Map<String,List<String>>
    @POST("api/usuarios") suspend fun crear(@Header("Authorization") acceso: String, @Body alta: Alta)
}
object CuentasRemotas {
    private val api by lazy { Retrofit.Builder().baseUrl(BuildConfig.API_URL)
        .addConverterFactory(GsonConverterFactory.create()).build().create(CuentasApi::class.java) }
    private var acceso = ""
    suspend fun entrar(nombre: String, clave: String): Usuario {
        val credencial = Credentials.basic(nombre.trim().lowercase(), clave, Charsets.UTF_8)
        return api.sesion(credencial).also { acceso = credencial }
    }
    fun salir() { acceso = "" }
    suspend fun roles() = api.roles(acceso)
    suspend fun crear(alta: Alta) = api.crear(acceso, alta)
}

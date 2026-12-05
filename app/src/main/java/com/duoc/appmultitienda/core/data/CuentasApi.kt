package com.duoc.appmultitienda.core.data

import com.duoc.appmultitienda.BuildConfig
import com.duoc.appmultitienda.core.model.*
import okhttp3.Credentials
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

data class Alta(val nombre: String, val clave: String, val rol: String, val permisos: Set<String>)
data class CuentaResumen(val nombre: String, val rol: String, val permisos: Set<String>, val activa: Boolean)
data class TokenRespuesta(val token: String)
data class CambioClaveRequest(val actual: String, val nueva: String)
interface CuentasApi {
    @PUT("api/mi-cuenta/clave") suspend fun cambiarClave(@Header("Authorization") acceso: String, @Body datos: CambioClaveRequest)
    @POST("api/sesion/token") suspend fun emitir(@Header("Authorization") credenciales: String): TokenRespuesta
    @DELETE("api/sesion/token") suspend fun revocar(@Header("Authorization") acceso: String)
    @GET("api/usuarios") suspend fun listar(@Header("Authorization") acceso: String): List<CuentaResumen>
    @PUT("api/usuarios/{nombre}") suspend fun editar(@Header("Authorization") acceso: String, @Path("nombre") nombre: String, @Body cuenta: CuentaResumen)
    @DELETE("api/usuarios/{nombre}") suspend fun eliminar(@Header("Authorization") acceso: String, @Path("nombre") nombre: String)
    @GET("api/sesion") suspend fun sesion(@Header("Authorization") acceso: String): Usuario
    @GET("api/usuarios/roles") suspend fun roles(@Header("Authorization") acceso: String): Map<String,List<String>>
    @POST("api/usuarios") suspend fun crear(@Header("Authorization") acceso: String, @Body alta: Alta)
}
object CuentasRemotas {
    private val api by lazy { Retrofit.Builder().baseUrl(BuildConfig.API_URL)
        .addConverterFactory(GsonConverterFactory.create()).build().create(CuentasApi::class.java) }
    @Volatile private var acceso = ""
    val inventario: InventarioApi by lazy {
        val cliente = okhttp3.OkHttpClient.Builder().addInterceptor { cadena ->
            cadena.proceed(cadena.request().newBuilder().header("Authorization", acceso).build())
        }.build()
        Retrofit.Builder().baseUrl(BuildConfig.API_URL).client(cliente)
            .addConverterFactory(GsonConverterFactory.create()).build().create(InventarioApi::class.java)
    }
    suspend fun entrar(nombre: String, clave: String): String {
        val credencial = Credentials.basic(nombre.trim().lowercase(), clave, Charsets.UTF_8)
        return api.emitir(credencial).token.also { usar(it) }
    }
    fun usar(token: String) { acceso = "Bearer $token" }
    suspend fun revocar() = api.revocar(acceso)
    suspend fun listar() = api.listar(acceso)
    suspend fun editar(cuenta: CuentaResumen) = api.editar(acceso, cuenta.nombre, cuenta)
    suspend fun eliminar(nombre: String) = api.eliminar(acceso, nombre)
    suspend fun vigente() = api.sesion(acceso)
    fun salir() { acceso = "" }
    suspend fun roles() = api.roles(acceso)
    suspend fun crear(alta: Alta) = api.crear(acceso, alta)
    suspend fun cambiarMiClave(actual: String, nueva: String) = api.cambiarClave(acceso, CambioClaveRequest(actual, nueva))
}

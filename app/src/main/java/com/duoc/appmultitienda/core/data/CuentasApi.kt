package com.duoc.appmultitienda.core.data

import com.duoc.appmultitienda.BuildConfig
import com.duoc.appmultitienda.core.model.*
import okhttp3.Credentials
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

data class Alta(val nombre: String, val clave: String, val rol: String, val permisos: Set<String>)
data class CuentaResumen(val nombre: String, val rol: String, val permisos: Set<String>, val activa: Boolean)
data class TokenRespuesta(val token: String)
data class CambioClaveRequest(val actual: String, val nueva: String)
/** El administrador no necesita conocer la contraseña anterior del usuario. */
data class RestablecerClaveRequest(val nueva: String)
data class PerfilDatos(val nombreVisible: String = "", val correo: String = "")
data class CodigoRecuperacion(val codigo: String, val minutos: Int)
data class SolicitudRecuperacion(val usuario: String, val codigo: String, val nueva: String)
interface CuentasApi {
    @GET("api/mi-cuenta/perfil") suspend fun perfil(@Header("Authorization") acceso: String): PerfilDatos
    @PUT("api/mi-cuenta/perfil") suspend fun actualizarPerfil(@Header("Authorization") acceso: String, @Body datos: PerfilDatos): PerfilDatos
    @POST("api/usuarios/{nombre}/recuperacion") suspend fun emitirRecuperacion(@Header("Authorization") acceso: String, @Path("nombre") nombre: String): CodigoRecuperacion
    @POST("api/recuperacion/confirmar") suspend fun recuperar(@Body datos: SolicitudRecuperacion)

    @PUT("api/mi-cuenta/clave") suspend fun cambiarClave(@Header("Authorization") acceso: String, @Body datos: CambioClaveRequest)
    @PUT("api/usuarios/{nombre}/clave") suspend fun restablecerClave(
        @Header("Authorization") acceso: String,
        @Path("nombre") nombre: String,
        @Body datos: RestablecerClaveRequest
    )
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
    // Render gratuito puede tardar más que el timeout predeterminado al reactivarse.
    // Se utiliza un cliente común para autenticación, inventario y demás operaciones.
    private val clienteHttp: okhttp3.OkHttpClient by lazy {
        okhttp3.OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(100, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .build()
    }
    private val api by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_URL)
            .client(clienteHttp)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(CuentasApi::class.java)
    }
    private val reportesApi by lazy {
        Retrofit.Builder().baseUrl(BuildConfig.REPORTES_URL).client(clienteHttp)
            .addConverterFactory(GsonConverterFactory.create()).build()
            .create(com.duoc.appmultitienda.gestion.repository.ReportesApi::class.java)
    }
    @Volatile private var acceso = ""
    suspend fun consultarReportes(datos: com.duoc.appmultitienda.gestion.repository.SolicitudReporte) = reportesApi.consultar(acceso, datos)
    val inventario: InventarioApi by lazy {
        val cliente = clienteHttp.newBuilder().addInterceptor { cadena ->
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
    suspend fun perfil() = api.perfil(acceso)
    suspend fun actualizarPerfil(datos: PerfilDatos) = api.actualizarPerfil(acceso, datos)
    suspend fun emitirRecuperacion(nombre: String) = api.emitirRecuperacion(acceso, nombre)
    suspend fun recuperar(datos: SolicitudRecuperacion) = api.recuperar(datos)
    suspend fun cambiarMiClave(actual: String, nueva: String) = api.cambiarClave(acceso, CambioClaveRequest(actual, nueva))
    suspend fun restablecerClave(nombre: String, nueva: String) =
        api.restablecerClave(acceso, nombre, RestablecerClaveRequest(nueva))
}

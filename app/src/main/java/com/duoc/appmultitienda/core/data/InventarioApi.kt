package com.duoc.appmultitienda.core.data

import retrofit2.http.*
import com.duoc.appmultitienda.core.model.*

data class Resultado<T>(val valor: T, val snapshot: Snapshot)
data class PreferenciaRemota(val valor: String)

interface InventarioApi {
    @GET("api/inventario") suspend fun leer(): Snapshot
    @GET("api/inventario/preferencias") suspend fun preferencias(): Map<String,String>
    @PUT("api/inventario/preferencias/{clave}") suspend fun preferencia(@Path("clave") clave:String,@Body valor:PreferenciaRemota)
    @DELETE("api/inventario/preferencias/{clave}") suspend fun borrar(@Path("clave") clave:String)
    @POST("api/inventario/movimientos") suspend fun movimiento(@Body request: MovimientoRequest): Resultado<Movimiento>
    @POST("api/inventario/conteos") suspend fun contar(@Body request: ConteoRequest): Resultado<Conteo>
    @POST("api/inventario/conteos/{id}/decision") suspend fun resolver(@Path("id") id: String, @Body request: ResolverRequest): Resultado<Resolucion>
    @POST("api/inventario/reposiciones") suspend fun reponer(@Body request: ReposicionRequest): Resultado<Reposicion>
    @POST("api/inventario/sucursales/{id}") suspend fun cambiarSucursal(@Path("id") id: String, @Body request: EstadoTiendaRequest): Resultado<Sucursal>
    @POST("api/inventario/catalogo") suspend fun guardarProducto(@Body request: CatalogoProductoRequest, @Query("esNuevo") esNuevo: Boolean): Resultado<Producto>
    @POST("api/inventario/catalogo/{sku}/activo") suspend fun cambiarEstadoProducto(@Path("sku") sku: String, @Query("activo") activo: Boolean): Resultado<Producto>
}

package com.duoc.appmultitienda.core.data

import android.content.Context
import android.util.Log
import com.duoc.appmultitienda.core.model.*
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException

/** Las dependencias se inyectan para probar la lógica sin llamar a Render ni abrir Room real. */
class InventarioRemoto internal constructor(
    private val tokens: TokenRoomStore,
    private val api: InventarioApi,
    private val dispositivo: android.content.SharedPreferences,
) : InventarioGateway {
    /** Constructor normal de producción: se conserva la misma integración existente. */
    constructor(context: Context) : this(
        TokenRoomStore(context),
        CuentasRemotas.inventario,
        context.applicationContext.getSharedPreferences("acceso", Context.MODE_PRIVATE),
    )
    private val estado = MutableStateFlow(Datos())
    override val datos = estado.asStateFlow()
    private val mutex = Mutex()
    private val ajustes = mutableMapOf<String,String>()
    // El nombre recordado es una preferencia del dispositivo previa al inicio de sesión.

    private suspend fun <T> llamada(esCambio: Boolean = false, peticion: suspend () -> T): T =
        try { peticion() }
        catch (e: IOException) {
            // No mostrar tokens ni contraseñas. La causa técnica queda disponible en Logcat.
            Log.w("MultiTiendaRed", "Error al comunicarse con el backend remoto", e)
            val mensaje = when (e) {
                is java.net.UnknownHostException ->
                    "No se encuentra el servidor. Comprueba Internet y la URL de Render."
                is java.net.SocketTimeoutException ->
                    "El servidor tardó demasiado en responder. Comprueba si Render está iniciándose."
                is java.net.ConnectException ->
                    "No se pudo establecer conexión con el servidor. Revisa su estado en Render."
                is javax.net.ssl.SSLException ->
                    "No se pudo establecer una conexión HTTPS segura con el servidor."
                else -> "Sin conexión al servicio. Revisa Internet y el estado de Render."
            }
            throw FalloDatos(mensaje, "RED", incierto = esCambio)
        }
        catch (e: HttpException) {
            val detalle = runCatching { Gson().fromJson(e.response()?.errorBody()?.string(), ApiError::class.java) }.getOrNull()
            val mensaje = detalle?.mensaje ?: when(e.code()) {
                401 -> "Credenciales incorrectas o sesión finalizada."
                403 -> "No cuentas con permisos para realizar esto"
                else -> "El servicio respondió con error ${e.code()}."
            }
            throw FalloDatos(mensaje, detalle?.code ?: "SERVICIO", e.code(), detalle?.vigente)
        }

    override val preferencias = object : Preferencias {
        override suspend fun leer(clave: String): String? =
            if (clave == "usuario-recordado") dispositivo.getString(clave,null) else ajustes[clave]

        override suspend fun escribir(clave: String, valor: String) {
            if (clave == "usuario-recordado") dispositivo.edit().putString(clave,valor).apply()
            else {
                llamada { api.preferencia(clave,PreferenciaRemota(valor)) }
                ajustes[clave] = valor
            }
        }
        override suspend fun borrar(clave: String) {
            if (clave == "usuario-recordado") dispositivo.edit().remove(clave).apply()
            else { llamada { api.borrar(clave) }; ajustes.remove(clave) }
        }
    }

    private suspend fun datosCuenta(): Datos {
        val cuenta = llamada { CuentasRemotas.vigente() }
        val inventario = llamada { api.leer() }
        ajustes.clear()
        ajustes.putAll(llamada { api.preferencias() })
        val elegida = ajustes["tienda:${cuenta.id}"]?.takeIf { id ->
            inventario.sucursales.any { it.id == id && it.activa && it.permitida }
        }
        return Datos(usuario = cuenta, snapshot = inventario, tiendaId = elegida)
    }

    private fun limpiarMemoria() {
        CuentasRemotas.salir()
        ajustes.clear()
        estado.value = Datos()
    }

    override suspend fun restaurar() = mutex.withLock {
        val token = tokens.leer() ?: return@withLock
        CuentasRemotas.usar(token)
        try {
            estado.value = datosCuenta()
        } catch (e: FalloDatos) {
            limpiarMemoria()
            if (e.status == 401) tokens.borrar()
            throw e
        }
    }

    override suspend fun login(usuario: String, clave: String, recordar: Boolean) = mutex.withLock {
        try {
            val token = llamada { CuentasRemotas.entrar(usuario, clave) }
            val datosNuevos = datosCuenta()
            if (recordar) tokens.guardar(token) else tokens.borrar()
            estado.value = datosNuevos
        } catch (e: Exception) {
            limpiarMemoria()
            throw e
        }
    }

    override suspend fun logout() = mutex.withLock {
        try {
            tokens.borrar()
        } finally {
            try {
                CuentasRemotas.revocar()
            } catch (_: IOException) {
                // Sin red, la copia remota caduca en su plazo original.
            } catch (_: HttpException) {
                // La sesión puede haber caducado antes del cierre.
            } finally {
                limpiarMemoria()
            }
        }
    }
    override suspend fun refrescar() = mutex.withLock {
        if (estado.value.usuario != null) estado.value = estado.value.copy(snapshot=llamada { api.leer() })
    }
    override suspend fun seleccionar(id: String) = mutex.withLock {
        val u = estado.value.usuario ?: throw FalloDatos("Inicia sesión.","SESION")
        if (estado.value.activas.none { it.id == id }) throw FalloDatos("Sucursal no disponible.","TIENDA")
        preferencias.escribir("tienda:${u.id}",id)
        estado.value = estado.value.copy(tiendaId=id)
    }
    override suspend fun buscar(codigo: String): Existencia = mutex.withLock {
        val d = estado.value
        return@withLock d.existenciasTienda.firstOrNull { it.producto.inactivo != true &&
            (it.producto.sku.equals(codigo.trim(), true) || it.producto.codigoBarras == codigo.trim()) }
            ?: throw FalloDatos("Producto no encontrado en la sucursal.","PRODUCTO")
    }
    private suspend fun <T> cambio(peticion: suspend () -> Resultado<T>): T = mutex.withLock {
        val respuesta = llamada(true, peticion)
        estado.value = estado.value.copy(snapshot=respuesta.snapshot)
        respuesta.valor
    }
    override suspend fun movimiento(request: MovimientoRequest) = cambio { api.movimiento(request) }
    override suspend fun contar(request: ConteoRequest) = cambio { api.contar(request) }
    override suspend fun resolver(id: String, request: ResolverRequest) = cambio { api.resolver(id, request) }
    override suspend fun reponer(request: ReposicionRequest) = cambio { api.reponer(request) }
    override suspend fun cambiarSucursal(id: String, request: EstadoTiendaRequest) = cambio { api.cambiarSucursal(id, request) }
    override suspend fun guardarProducto(request: CatalogoProductoRequest, esNuevo: Boolean) = cambio { api.guardarProducto(request, esNuevo) }
    override suspend fun cambiarEstadoProducto(sku: String, activo: Boolean) = cambio { api.cambiarEstadoProducto(sku, activo) }
}

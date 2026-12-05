package cl.multitienda.inventario

data class Usuario(val id: String, val nombre: String, val rol: String, val tiendas: List<String>, val permisos: Set<String> = emptySet())

data class Sucursal(
    val id: String,
    val nombre: String,
    val direccion: String,
    val activa: Boolean,
    val encargadoId: String,
    val actualizadaUtc: String,
    val permitida: Boolean,
)

data class Producto(
    val sku: String,
    val codigoBarras: String,
    val nombre: String,
    val categoria: String,
    val unidad: String,
    val ubicacion: String,
    /** null o false = disponible; true = desactivado (compatible con JSON de Room anterior). */
    val inactivo: Boolean? = null,
)

/** Alta/edición administrativa. Los saldos se modifican únicamente mediante movimientos o ajustes aprobados. */
data class CatalogoProductoRequest(
    val sku: String,
    val codigoBarras: String,
    val nombre: String,
    val categoria: String,
    val unidad: String,
    val ubicacion: String,
    val minimo: Int,
    val sucursalesIds: List<String>,
)

data class Existencia(
    val tiendaId: String,
    val producto: Producto,
    val cantidad: Int,
    val minimo: Int,
    val version: Long,
)

data class Movimiento(
    val id: String,
    val tiendaId: String,
    val sku: String,
    val tipo: String,
    val cantidad: Int,
    val previo: Int,
    val nuevoSaldo: Int,
    val motivo: String,
    val referencia: String,
    val actorId: String,
    val instanteUtc: String,
    val conteoId: String,
)

data class Conteo(
    val id: String,
    val tiendaId: String,
    val sku: String,
    val esperado: Int,
    val contado: Int,
    val observacion: String,
    val actorId: String,
    val instanteUtc: String,
    val estado: String,
    val version: Long,
    val motivoResolucion: String,
    val resolutorId: String,
    val resueltoUtc: String,
    val decisionId: String,
) {
    val diferencia: Int
        get() = contado - esperado
}

data class Reposicion(
    val id: String,
    val tiendaId: String,
    val sku: String,
    val cantidad: Int,
    val motivo: String,
    val destinoId: String,
    val actorId: String,
    val instanteUtc: String,
    val estado: String,
)

data class Evento(
    val id: String,
    val tiendaId: String,
    val sku: String,
    val tipo: String,
    val titulo: String,
    val cantidad: Int,
    val previo: Int,
    val nuevoSaldo: Int,
    val motivo: String,
    val referencia: String,
    val actorId: String,
    val instanteUtc: String,
    val resultado: String,
)

data class Snapshot(
    val sucursales: List<Sucursal> = emptyList(),
    val existencias: List<Existencia> = emptyList(),
    val movimientos: List<Movimiento> = emptyList(),
    val conteos: List<Conteo> = emptyList(),
    val reposiciones: List<Reposicion> = emptyList(),
    val eventos: List<Evento> = emptyList(),
    val actualizadoUtc: String = "",
)

data class MovimientoRequest(
    val tiendaId: String,
    val sku: String,
    val tipo: String,
    val cantidad: Int,
    val motivo: String,
    val referencia: String,
    val version: Long,
    val idempotencyKey: String,
)

data class ConteoRequest(
    val tiendaId: String,
    val sku: String,
    val contado: Int,
    val observacion: String,
    val version: Long,
    val idempotencyKey: String,
)

data class ResolverRequest(
    val aprobar: Boolean,
    val motivo: String,
    val version: Long,
    val idempotencyKey: String,
)

data class ReposicionRequest(
    val tiendaId: String,
    val sku: String,
    val cantidad: Int,
    val motivo: String,
    val destinoId: String,
    val idempotencyKey: String,
)

data class EstadoTiendaRequest(val activa: Boolean, val idempotencyKey: String)

data class Resolucion(val conteo: Conteo, val existencia: Existencia, val evento: Evento)

data class ApiError(val code: String, val mensaje: String, val vigente: Existencia?)

data class Resultado<T>(val valor: T, val snapshot: Snapshot)
class FalloDatos(message: String, val codigo: String, val vigente: Existencia? = null) : RuntimeException(message)

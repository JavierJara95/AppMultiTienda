package cl.multitienda.inventario

import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.web.bind.annotation.*
import org.springframework.http.ResponseEntity
import java.security.Principal

@RestController
@RequestMapping("/api/inventario")
class InventarioController(private val db: JdbcTemplate, private val mapper: ObjectMapper,
                          private val transacciones: TransactionTemplate) {
    private fun usuario(nombre: String): Usuario = db.queryForObject(
        "select rol, permisos from cuentas where nombre=? and activa=true",
        { rs, _ ->
            val rol = rs.getString("rol")
            val tiendas = if (rol in setOf("OPERADOR","ENCARGADO")) listOf("SUC-01") else listOf("SUC-01","SUC-02","SUC-03")
            Usuario(nombre, nombre, rol, tiendas, rs.getString("permisos").split(",").toSet())
        }, nombre)!!

    private fun operaciones(actor: Principal): Operaciones {
        val sql = "select contenido from inventario_estado where id=1 for update"
        val json = db.queryForObject(sql, String::class.java)
        val estado = json?.let { mapper.readValue(it, Snapshot::class.java) } ?: CatalogoInicial.semilla().also {
            // El llamador bloquea la fila en la primera lectura y en cada escritura.
            db.update("update inventario_estado set contenido=? where id=1",mapper.writeValueAsString(it))
        }
        return Operaciones(usuario(actor.name), estado, db, mapper)
    }

    private fun <T> ejecutar(actor: Principal, accion: (Operaciones) -> T): Resultado<T> =
        transacciones.execute {
            val op = operaciones(actor)
            val valor = accion(op)
            db.update("update inventario_estado set contenido=?, modificado=true where id=1", mapper.writeValueAsString(op.estado))
            Resultado(valor, op.visible(op.estado, op.usuario))
        }!!

    @GetMapping
    fun leer(actor: Principal): Snapshot = transacciones.execute {
        operaciones(actor).run { visible(estado, usuario) }
    }!!

    data class Preferencia(val valor: String)
    @GetMapping("/preferencias")
    fun preferencias(actor: Principal): Map<String,String> =
        db.query("select clave,valor from inventario_preferencias where actor=?", { rs, _ ->
            rs.getString("clave") to rs.getString("valor")
        }, actor.name).toMap()

    @PutMapping("/preferencias/{clave}")
    fun preferencia(actor: Principal, @PathVariable("clave") clave: String, @RequestBody pref: Preferencia) {
        if (clave.length > 250 || pref.valor.length > 100000) throw FalloDatos("Preferencia demasiado larga.", "VALIDACION")
        db.update("""insert into inventario_preferencias(actor,clave,valor) values(?,?,?)
          on conflict(actor,clave) do update set valor=excluded.valor""",actor.name,clave,pref.valor)
    }

    @DeleteMapping("/preferencias/{clave}")
    fun borrar(actor: Principal, @PathVariable("clave") clave: String) {
        db.update("delete from inventario_preferencias where actor=? and clave=?",actor.name,clave)
    }

    @ExceptionHandler(FalloDatos::class)
    fun fallo(e: FalloDatos): ResponseEntity<ApiError> {
        val status = when(e.codigo) { "ROL" -> 403; "STOCK_CAMBIO","DUPLICADO" -> 409; else -> 400 }
        return ResponseEntity.status(status).body(ApiError(e.codigo,e.message ?: "Datos inválidos.",e.vigente))
    }

    @PostMapping("/movimientos")
    fun movimiento(actor: Principal, @RequestBody request: MovimientoRequest) =
        ejecutar(actor) { it.movimiento(request) }

    @PostMapping("/conteos")
    fun contar(actor: Principal, @RequestBody request: ConteoRequest) =
        ejecutar(actor) { it.contar(request) }

    @PostMapping("/conteos/{id}/decision")
    fun resolver(actor: Principal, @PathVariable("id") id: String, @RequestBody request: ResolverRequest) =
        ejecutar(actor) { it.resolver(id, request) }

    @PostMapping("/reposiciones")
    fun reponer(actor: Principal, @RequestBody request: ReposicionRequest) =
        ejecutar(actor) { it.reponer(request) }

    @PostMapping("/sucursales/{id}")
    fun cambiarSucursal(actor: Principal, @PathVariable("id") id: String, @RequestBody request: EstadoTiendaRequest) =
        ejecutar(actor) { it.cambiarSucursal(id, request) }

    @PostMapping("/catalogo")
    fun guardarProducto(actor: Principal, @RequestBody request: CatalogoProductoRequest, @RequestParam("esNuevo") esNuevo: Boolean) =
        ejecutar(actor) { it.guardarProducto(request, esNuevo) }

    @PostMapping("/catalogo/{sku}/activo")
    fun cambiarEstadoProducto(actor: Principal, @PathVariable("sku") sku: String, @RequestParam("activo") activo: Boolean) =
        ejecutar(actor) { it.cambiarEstadoProducto(sku, activo) }
}

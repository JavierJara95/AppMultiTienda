package cl.multitienda.inventario

import java.time.Instant
import java.util.UUID
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.jdbc.core.JdbcTemplate

/** Una instancia por operación dentro de la transacción que bloquea el inventario. */
class Operaciones(val usuario: Usuario, var estado: Snapshot, val db: JdbcTemplate, val mapper: ObjectMapper) {
    private fun publicar(s: Snapshot) { estado = s.copy(actualizadoUtc = ahora()) }

    private fun idempotente(llave: String, firma: String, tipo: Class<*>): Any? {
        if (llave.isBlank() || llave.length > 100) fallo("Identificador inválido.", "VALIDACION")
        val filas = db.queryForList("select firma, resultado from inventario_recibos where actor=? and llave=?", usuario.id, llave)
        val fila = filas.firstOrNull() ?: return null
        if (fila["firma"] != tipo.simpleName + ":" + firma) fallo("Identificador reutilizado.", "DUPLICADO")
        return mapper.readValue(fila["resultado"] as String, tipo)
    }

    private fun recordar(llave: String, firma: String, valor: Any) {
        db.update("insert into inventario_recibos(actor,llave,firma,resultado) values(?,?,?,?)",
            usuario.id, llave, valor.javaClass.simpleName + ":" + firma, mapper.writeValueAsString(valor))
    }
    private fun ahora() = Instant.now().toString()
    private fun fallo(mensaje: String, codigo: String = "VALIDACION", vigente: Existencia? = null): Nothing =
        throw FalloDatos(mensaje, codigo, vigente = vigente)
    private fun actual(): Usuario = usuario
    private fun exige(vararg roles: String): Usuario = actual().also {
        if (it.rol !in roles) fallo("Tu perfil no tiene permiso para esta operación.", "ROL")
    }
    private fun checkMotivo(texto: String) {
        if (texto.trim().length !in 5..200) fallo("Escribe entre 5 y 200 caracteres.", "MOTIVO")
    }
    private fun checkTienda(snapshot: Snapshot, id: String) {
        val tienda = snapshot.sucursales.firstOrNull { it.id == id && it.activa && it.permitida }
        if (tienda == null) fallo("La ubicación debe estar activa y asignada a tu cuenta.", "TIENDA")
    }
    private fun checkVersion(e: Existencia, version: Long) {
        if (e.version != version) fallo("El saldo cambió. Actualiza y revisa de nuevo.", "STOCK_CAMBIO", e)
    }
    private fun buscarExistencia(s: Snapshot, id: String, sku: String): Existencia =
        s.existencias.firstOrNull { it.tiendaId == id && it.producto.sku == sku }
            ?: fallo("Producto no encontrado en la ubicación.", "PRODUCTO")

    fun visible(s: Snapshot, usuario: Usuario?): Snapshot {
        if (usuario == null || usuario.rol in setOf("ADMIN", "GERENCIA")) return s
        val asignadas = usuario.tiendas.toSet()
        return s.copy(
            sucursales = s.sucursales.map { it.copy(permitida = it.id in asignadas) },
            existencias = s.existencias.filter { it.tiendaId in asignadas },
            movimientos = s.movimientos.filter { it.tiendaId in asignadas },
            conteos = s.conteos.filter { it.tiendaId in asignadas },
            reposiciones = s.reposiciones.filter { it.tiendaId in asignadas },
            eventos = s.eventos.filter { it.tiendaId in asignadas }
        )
    }

    fun movimiento(request: MovimientoRequest): Movimiento {
        val u = exige("OPERADOR", "ENCARGADO")
        if ("movimiento" !in u.permisos) fallo("Privilegio no asignado.", "ROL")
        val firma = mapper.writeValueAsString(request.copy(idempotencyKey = ""))
        (idempotente(request.idempotencyKey, firma, Movimiento::class.java) as Movimiento?)?.let { return it }
        val s = estado; checkTienda(visible(s, u), request.tiendaId)
        checkMotivo(request.motivo)
        val e = buscarExistencia(s, request.tiendaId, request.sku);if (e.producto.inactivo == true) fallo("Producto desactivado.", "PRODUCTO");checkVersion(e, request.version)
        if (request.tipo !in setOf("ENTRADA", "SALIDA") || request.cantidad <= 0) fallo("Cantidad inválida.", "CANTIDAD")
        val diferencia = if (request.tipo == "ENTRADA") request.cantidad else -request.cantidad
        val total = e.cantidad.toLong() + diferencia
        if (total !in 0..Int.MAX_VALUE.toLong()) fallo("Saldo insuficiente o fuera de rango.", "SALDO", e)
        val nuevo = e.copy(cantidad = total.toInt(), version = e.version + 1)
        val m = Movimiento("MOV-" + UUID.randomUUID().toString().take(8), e.tiendaId, e.producto.sku, request.tipo, diferencia,
            e.cantidad, nuevo.cantidad, request.motivo.trim(), request.referencia.trim(), u.id, ahora(), "")
        val evento = Evento(m.id, m.tiendaId, m.sku, m.tipo, if (diferencia > 0) "Entrada" else "Salida", diferencia,
            e.cantidad, nuevo.cantidad, m.motivo, m.referencia, u.id, m.instanteUtc, "CONFIRMADO")
        publicar(s.copy(existencias = s.existencias.map { if (it.tiendaId == e.tiendaId && it.producto.sku == e.producto.sku) nuevo else it },
            movimientos = listOf(m) + s.movimientos, eventos = listOf(evento) + s.eventos))
        recordar(request.idempotencyKey, firma, m)
        return m
    }

    fun contar(request: ConteoRequest): Conteo {
        val u = exige("OPERADOR", "ENCARGADO")
        if ("conteo" !in u.permisos) fallo("Privilegio no asignado.", "ROL")
        val firma = mapper.writeValueAsString(request.copy(idempotencyKey = ""))
        (idempotente(request.idempotencyKey, firma, Conteo::class.java) as Conteo?)?.let { return it }
        val s = estado; checkTienda(visible(s, u), request.tiendaId)
        val e = buscarExistencia(s, request.tiendaId, request.sku);if (e.producto.inactivo == true) fallo("Producto desactivado.", "PRODUCTO");checkVersion(e, request.version)
        if (request.contado < 0) fallo("El conteo no puede ser negativo.", "CANTIDAD")
        val estado = if (request.contado == e.cantidad) "CONCILIADO" else "PENDIENTE"
        val c = Conteo("CNT-" + UUID.randomUUID().toString().take(8), e.tiendaId, e.producto.sku, e.cantidad,
            request.contado, request.observacion.trim(), u.id, ahora(), estado, e.version, "", "", "", "")
        val evento = Evento(c.id,c.tiendaId,c.sku,"CONTEO","Conteo físico",c.diferencia,e.cantidad,e.cantidad,
            c.observacion,c.id,u.id,c.instanteUtc,estado)
        publicar(s.copy(conteos = listOf(c) + s.conteos, eventos = listOf(evento) + s.eventos))
        recordar(request.idempotencyKey, firma, c)
        return c
    }

    fun resolver(id: String, request: ResolverRequest): Resolucion {
        val u = exige("ENCARGADO")
        if ("resolver" !in u.permisos) fallo("Privilegio no asignado.", "ROL")
        val firma = id + ":" + mapper.writeValueAsString(request.copy(idempotencyKey = ""))
        (idempotente(request.idempotencyKey, firma, Resolucion::class.java) as Resolucion?)?.let { return it }
        val s = estado
        val c = s.conteos.firstOrNull { it.id == id } ?: fallo("Conteo inexistente.", "CONTEO")
        if (c.estado != "PENDIENTE") fallo("El conteo ya fue resuelto.", "RESUELTO")
        if (c.tiendaId !in u.tiendas) fallo("Encargado no asignado a esta sucursal.", "ENCARGADO")
        checkTienda(visible(s, u), c.tiendaId);checkMotivo(request.motivo)
        val e = buscarExistencia(s, c.tiendaId, c.sku)
        if (request.aprobar) checkVersion(e, request.version)
        val nuevo = if (request.aprobar) e.copy(cantidad = c.contado, version = e.version + 1) else e
        val decision = (if (request.aprobar) "AJ-" else "DEC-") + UUID.randomUUID().toString().take(8)
        val fecha = ahora()
        val actualizado = c.copy(estado = if (request.aprobar) "APROBADO" else "RECHAZADO",
            motivoResolucion = request.motivo.trim(), resolutorId = u.id, resueltoUtc = fecha, decisionId = decision)
        val evento = Evento(decision, c.tiendaId, c.sku, if (request.aprobar) "AJUSTE" else "RECHAZO",
            if (request.aprobar) "Ajuste aprobado" else "Conteo rechazado", if (request.aprobar) c.contado - e.cantidad else 0,
            e.cantidad, nuevo.cantidad, request.motivo.trim(), c.id, u.id, fecha, actualizado.estado)
        val mov = if (request.aprobar) listOf(Movimiento(decision, c.tiendaId, c.sku, "AJUSTE", nuevo.cantidad - e.cantidad,
            e.cantidad, nuevo.cantidad, request.motivo.trim(), c.id, u.id, fecha, c.id)) else emptyList()
        publicar(s.copy(conteos = s.conteos.map { if (it.id == id) actualizado else it },
            existencias = s.existencias.map { if (it.tiendaId == e.tiendaId && it.producto.sku == e.producto.sku) nuevo else it },
            movimientos = mov + s.movimientos, eventos = listOf(evento) + s.eventos))
        return Resolucion(actualizado, nuevo, evento).also { recordar(request.idempotencyKey, firma, it) }
    }

    fun reponer(request: ReposicionRequest): Reposicion {
        val u = exige("ENCARGADO")
        if ("reposicion" !in u.permisos) fallo("Privilegio no asignado.", "ROL")
        val firma = mapper.writeValueAsString(request.copy(idempotencyKey = ""))
        (idempotente(request.idempotencyKey, firma, Reposicion::class.java) as Reposicion?)?.let { return it }
        val s = estado;checkTienda(visible(s,u),request.tiendaId)
        if (request.cantidad < 1 || request.destinoId == request.tiendaId) fallo("Cantidad o destino incorrectos.","REPOSICION")
        checkMotivo(request.motivo)
        val e = buscarExistencia(s,request.tiendaId,request.sku)
        if (s.sucursales.none { it.id == request.destinoId && it.activa }) fallo("El destino no está activo.","DESTINO")
        val r = Reposicion("REP-" + UUID.randomUUID().toString().take(8),request.tiendaId,request.sku,request.cantidad,
            request.motivo.trim(),request.destinoId,u.id,ahora(),"PENDIENTE")
        val evento = Evento(r.id,r.tiendaId,r.sku,"REPOSICION","Solicitud de reposición",r.cantidad,e.cantidad,e.cantidad,
            r.motivo,r.destinoId,u.id,r.instanteUtc,r.estado)
        publicar(s.copy(reposiciones = listOf(r) + s.reposiciones, eventos = listOf(evento) + s.eventos))
        recordar(request.idempotencyKey,firma,r)
        return r
    }

    fun cambiarSucursal(id: String, request: EstadoTiendaRequest): Sucursal {
        val u = exige("ADMIN")
        if ("sucursales" !in u.permisos) fallo("Privilegio no asignado.", "ROL")
        val firma = id + ":" + request.activa
        (idempotente(request.idempotencyKey, firma, Sucursal::class.java) as Sucursal?)?.let { return it }
        val s = estado;val previo = s.sucursales.firstOrNull { it.id == id } ?: fallo("Sucursal inexistente.","TIENDA")
        val actualizado = previo.copy(activa = request.activa, actualizadaUtc = ahora())
        val evento = Evento("SUC-EV-" + UUID.randomUUID().toString().take(8),id,"","SUCURSAL",
            if (request.activa) "Sucursal habilitada" else "Sucursal deshabilitada",0,0,0,
            "Cambio de disponibilidad",previo.nombre,u.id,ahora(),if(request.activa)"ACTIVA" else "INACTIVA")
        publicar(s.copy(sucursales = s.sucursales.map { if(it.id == id) actualizado else it }, eventos = listOf(evento) + s.eventos))
        recordar(request.idempotencyKey,firma,actualizado)
        return actualizado
    }

    /** Nuevo catálogo editable, persistido en PostgreSQL. */
    fun guardarProducto(request: CatalogoProductoRequest, esNuevo: Boolean): Producto {
        val u = exige("ADMIN")
        if ("catalogo" !in u.permisos) fallo("Privilegio no asignado.", "ROL")
        val sku = request.sku.trim().uppercase()
        val barras = request.codigoBarras.trim()
        val nombre = request.nombre.trim()
        val categoria = request.categoria.trim()
        val unidad = request.unidad.trim()
        val ubicacion = request.ubicacion.trim()
        val tiendas = request.sucursalesIds.distinct()
        if (!Regex("[A-Z0-9][A-Z0-9-]{2,19}").matches(sku)) fallo("Código interno: 3 a 20 letras, números o guiones.", "PRODUCTO")
        if (!Regex("[0-9]{8,14}").matches(barras)) fallo("Código de barras: entre 8 y 14 dígitos.", "PRODUCTO")
        if (nombre.length !in 3..100 || categoria.length !in 2..50 || unidad.length !in 1..20 || ubicacion.length !in 2..80)
            fallo("Revisa nombre (3-100), categoría (2-50), unidad (1-20) y ubicación (2-80).", "PRODUCTO")
        if (request.minimo !in 0..1_000_000) fallo("Stock mínimo fuera de rango.", "PRODUCTO")
        if (tiendas.isEmpty()) fallo("Selecciona al menos una sucursal.", "PRODUCTO")
        val s = estado
        if (tiendas.any { id -> s.sucursales.none { it.id == id } }) fallo("Sucursal inválida.", "TIENDA")
        val anteriores = s.existencias.filter { it.producto.sku == sku }
        if (esNuevo && anteriores.isNotEmpty()) fallo("El código interno ya existe.", "DUPLICADO")
        if (!esNuevo && anteriores.isEmpty()) fallo("El producto ya no existe.", "PRODUCTO")
        if (s.existencias.any { it.producto.codigoBarras == barras && it.producto.sku != sku })
            fallo("El código de barras ya pertenece a otro producto.", "DUPLICADO")
        val prevIds = anteriores.map { it.tiendaId }.toSet()
        // No eliminar relaciones: podrían referenciar saldos, movimientos o conteos históricos.
        if (!tiendas.containsAll(prevIds)) fallo("No se puede quitar una sucursal ya vinculada; se conserva la trazabilidad.", "HISTORIAL")
        val previo = anteriores.firstOrNull()?.producto
        val producto = Producto(sku, barras, nombre, categoria, unidad, ubicacion, previo?.inactivo)
        val actualizados = s.existencias.map { e ->
            if (e.producto.sku == sku) e.copy(producto = producto, minimo = request.minimo, version = e.version + 1)
            else e
        }.toMutableList()
        for (id in tiendas) if (id !in prevIds) actualizados.add(Existencia(id, producto, 0, request.minimo, 0))
        val evento = Evento("PRD-" + UUID.randomUUID().toString().take(8), tiendas.first(), sku,
            "PRODUCTO", if (esNuevo) "Producto registrado" else "Ficha de producto actualizada", 0, 0, 0,
            if (esNuevo) "Alta de catálogo" else "Cambio de datos y mínimo", nombre, u.id, ahora(), "CONFIRMADO")
        publicar(s.copy(existencias = actualizados, eventos = listOf(evento) + s.eventos))
        return producto
    }

    fun cambiarEstadoProducto(sku: String, activo: Boolean): Producto {
        val u = exige("ADMIN")
        if ("catalogo" !in u.permisos) fallo("Privilegio no asignado.", "ROL")
        val s = estado
        val existentes = s.existencias.filter { it.producto.sku == sku }
        if (existentes.isEmpty()) fallo("Producto no encontrado.", "PRODUCTO")
        val producto = existentes.first().producto
        if (producto.inactivo != true && activo || producto.inactivo == true && !activo)
            return producto
        if (!activo && s.conteos.any { it.sku == sku && it.estado == "PENDIENTE" })
            fallo("Hay conteos pendientes de aprobación para este producto.", "CONTEO")
        val nuevo = producto.copy(inactivo = if (activo) null else true)
        val evento = Evento("PRD-" + UUID.randomUUID().toString().take(8), existentes.first().tiendaId,
            sku, "PRODUCTO", if (activo) "Producto reactivado" else "Producto desactivado", 0, 0, 0,
            "Cambio de estado de catálogo", producto.nombre, u.id, ahora(), if (activo) "ACTIVO" else "INACTIVO")
        publicar(s.copy(existencias = s.existencias.map {
            if (it.producto.sku == sku) it.copy(producto = nuevo, version = it.version + 1) else it
        }, eventos = listOf(evento) + s.eventos))
        return nuevo
    }

}

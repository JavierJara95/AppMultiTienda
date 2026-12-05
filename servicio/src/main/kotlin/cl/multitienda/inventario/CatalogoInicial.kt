package cl.multitienda.inventario

import java.time.Instant

object CatalogoInicial {
    private fun ahora() = Instant.now().toString()
    private fun ean(prefix: String): String {
        val suma = prefix.mapIndexed { i, c -> (c - '0') * (if (i % 2 == 0) 1 else 3) }.sum()
        return prefix + ((10 - suma % 10) % 10)
    }
    /** Productos y secuencia de operaciones inspirados en el catálogo original v1.0.1. */
    fun semilla(): Snapshot {
        val productos = mutableListOf(
            Producto("CAF-001","7501234500018","Café molido 500 g","Despensa","ud","Pasillo 2 · A-03"),
            Producto("ARR-002","7501234500025","Arroz largo 1 kg","Despensa","ud","Pasillo 1 · A-01"),
            Producto("ACE-003","7501234500032","Aceite vegetal 1 L","Despensa","ud","Pasillo 1 · A-02"),
            Producto("LEC-004","7501234500049","Leche entera 1 L","Lácteos","ud","Pasillo 3 · B-01"),
            Producto("GAL-005","7501234500056","Galletas de avena 200 g","Despensa","ud","Pasillo 2 · A-04"),
            Producto("HAR-006","7501234500063","Harina 1 kg","Despensa","ud","Pasillo 1 · A-04")
        )
        val nombres = listOf("Azúcar 1 kg","Sal fina 1 kg","Fideos 400 g","Salsa de pimentón 200 g","Lentejas 1 kg",
            "Garbanzos 1 kg","Té negro 20 bolsas","Mermelada 250 g","Atún 170 g","Agua 1,5 L","Jugo 1 L","Avena 500 g",
            "Chocolate 100 g","Jabón 90 g","Detergente 1 L","Papel higiénico 4 rollos","Servilletas 100 unidades","Toallas de papel",
            "Esponjas 3 unidades","Lavalozas 750 ml","Shampoo 400 ml","Pasta dental 90 g","Cepillo dental","Bolsas de basura 10 unidades",
            "Yogur natural 1 L","Mantequilla 250 g","Queso 250 g","Maíz en conserva","Arvejas 300 g","Aceitunas 200 g",
            "Puré de papas 125 g","Cereal 300 g","Frutos secos 200 g","Galletas de agua 200 g","Vinagre 500 ml","Bicarbonato 100 g")
        for (i in nombres.indices) {
            val n = i + 7
            productos += Producto("PRD-%03d".format(n),ean("78000000%04d".format(n)),nombres[i],
                if (i in 13..23) "Hogar" else "Despensa", "ud", "Pasillo ${i % 4 + 1} · B-%02d".format(i + 1))
        }
        val ta = intArrayOf(48,16,0,36,6,22); val tn = intArrayOf(24,40,18,36,14,30)
        val min = intArrayOf(12,24,8,10,10,10)
        var totalA = 0;var totalN = 0
        val existencias = mutableListOf<Existencia>()
        productos.forEachIndexed { i,p ->
            var a = if(i < 6) ta[i] else 19
            var n = if(i < 6) tn[i] else if(i < 8) 0 else if(i < 12) i - 6 else 35
            if(i == 41) { a = 830 - totalA;n = 1312 - totalN }
            totalA += a;totalN += n
            val m = if(i < 6) min[i] else 5
            existencias += Existencia("SUC-01",p,a,m,0)
            existencias += Existencia("SUC-02",p,n,m,0)
            existencias += Existencia("SUC-03",p,0,m,0)
        }
        val sucursales = listOf(
            Sucursal("SUC-01","Tienda Alameda","Av. Alameda 120",true,"ENC-004",ahora(),true),
            Sucursal("SUC-02","Bodega Norte","Parque Industrial 45",true,"ENC-006",ahora(),true),
            Sucursal("SUC-03","Tienda Mirador","Calle Mirador 86",false,"ENC-008",ahora(),true))
        val iniciales = listOf(
            Conteo("CNT-1048","SUC-01","CAF-001",48,44,"Faltan 4 unidades en estantería.","OPR-017",ahora(),"PENDIENTE",0,"","","",""),
            Conteo("CNT-1049","SUC-01","LEC-004",36,38,"Recuento físico de prueba.","OPR-019",ahora(),"PENDIENTE",0,"","","",""),
            Conteo("CNT-1050","SUC-02","ARR-002",40,39,"Verificar caja de prueba.","OPR-019",ahora(),"PENDIENTE",0,"","","",""),
            Conteo("CNT-1051","SUC-02","CAF-001",24,26,"Recuento de prueba en bodega.","OPR-019",ahora(),"PENDIENTE",0,"","","", ""))
        val eventos = iniciales.map { c -> Evento(c.id,c.tiendaId,c.sku,"CONTEO","Conteo físico",c.diferencia,c.esperado,c.esperado,
            c.observacion,c.id,c.actorId,c.instanteUtc,"PENDIENTE") }
        return Snapshot(sucursales,existencias,emptyList(),iniciales,emptyList(),eventos,ahora())
    }
}

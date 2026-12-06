package com.duoc.appmultitienda.core.data

import android.content.SharedPreferences
import android.util.Log
import com.duoc.appmultitienda.core.model.*
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import okhttp3.ResponseBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Cobertura REAL del repositorio remoto: no se llama a Render ni se almacena un token real. */
class InventarioRemotoCoberturaTest {
    private val tokens = mockk<TokenRoomStore>(relaxed = true)
    private val api = mockk<InventarioApi>(relaxed = true)
    private val prefs = mockk<SharedPreferences>(relaxed = true)
    private val editor = mockk<SharedPreferences.Editor>(relaxed = true)
    private val usuario = Usuario("enc", "Encargado", "ENCARGADO", listOf("S1", "S2"))
    private val s1 = Sucursal("S1", "Principal", "Centro", true, "enc", "", true)
    private val s2 = Sucursal("S2", "Cerrada", "Sur", false, "enc", "", true)
    private val producto = Producto("ABC1", "7890123456789", "Café", "Alimentos", "ud", "A1")
    private val existencia = Existencia("S1", producto, 5, 2, 1L)
    private val snapshot = Snapshot(sucursales = listOf(s1, s2), existencias = listOf(existencia))

    @Before fun configurar() {
        mockkObject(CuentasRemotas)
        mockkStatic(Log::class)
        every { Log.w(any(), any(), any<Throwable>()) } returns 0
        every { CuentasRemotas.usar(any()) } just Runs
        every { CuentasRemotas.salir() } just Runs
        coEvery { CuentasRemotas.entrar(any(), any()) } returns "jwt-ficticio"
        coEvery { CuentasRemotas.vigente() } returns usuario
        coEvery { CuentasRemotas.revocar() } just Runs
        coEvery { tokens.leer() } returns null
        coEvery { tokens.guardar(any()) } just Runs
        coEvery { tokens.borrar() } just Runs
        coEvery { api.leer() } returns snapshot
        coEvery { api.preferencias() } returns emptyMap()
        coEvery { api.preferencia(any(), any()) } just Runs
        coEvery { api.borrar(any()) } just Runs
        every { prefs.edit() } returns editor
        every { editor.putString(any(), any()) } returns editor
        every { editor.remove(any()) } returns editor
        every { editor.apply() } just Runs
        every { prefs.getString(any(), any()) } returns null
    }
    @After fun limpiar() { unmockkStatic(Log::class); unmockkObject(CuentasRemotas) }

    private fun repo() = InventarioRemoto(tokens, api, prefs)
    private suspend fun autenticado(repo: InventarioRemoto) { repo.login("enc", "clave", false) }
    private suspend fun fallo(block: suspend () -> Unit): FalloDatos {
        try { block() } catch(e: FalloDatos) { return e }
        throw AssertionError("Se esperaba un FalloDatos")
    }
    private fun http(codigo: Int, cuerpo: String = "") = HttpException(
        Response.error<Any>(codigo, ResponseBody.create(null, cuerpo))
    )

    @Test fun loginPersistenteRecuerdaTokenYSeleccionaSucursalPermitida() = runTest {
        coEvery { api.preferencias() } returns mapOf("tienda:enc" to "S1")
        val repo = repo()
        repo.login(" enc ", "clave", true)
        assertEquals("S1", repo.datos.value.tiendaId)
        assertEquals(usuario, repo.datos.value.usuario)
        coVerify { CuentasRemotas.entrar(" enc ", "clave") }
        coVerify { tokens.guardar("jwt-ficticio") }
        coVerify(exactly = 0) { tokens.borrar() }
    }

    @Test fun loginSinRecordarBorraTokenAnterior() = runTest {
        val repo = repo()
        autenticado(repo)
        coVerify { tokens.borrar() }
        coVerify(exactly = 0) { tokens.guardar(any()) }
        assertEquals(1, repo.datos.value.activas.size)
    }

    @Test fun loginFallidoLimpiaDatosYRechazaSesion() = runTest {
        val repo = repo(); autenticado(repo)
        coEvery { CuentasRemotas.entrar(any(), any()) } throws IllegalStateException("sin acceso")
        try { repo.login("enc", "mala", true); fail("Debió fallar") }
        catch(e: IllegalStateException) { assertEquals("sin acceso", e.message) }
        assertNull(repo.datos.value.usuario)
        verify { CuentasRemotas.salir() }
    }

    @Test fun noRestauraCuandoNoExisteToken() = runTest {
        val repo = repo(); repo.restaurar()
        coVerify(exactly = 0) { CuentasRemotas.vigente() }
        assertNull(repo.datos.value.usuario)
    }

    @Test fun restauraTokenValidoConSucursalPermitida() = runTest {
        coEvery { tokens.leer() } returns "jwt-anterior"
        coEvery { api.preferencias() } returns mapOf("tienda:enc" to "S1")
        val repo = repo(); repo.restaurar()
        verify { CuentasRemotas.usar("jwt-anterior") }
        assertEquals("S1", repo.datos.value.tiendaId)
    }

    @Test fun noSeleccionaSucursalRevocadaEnSesion() = runTest {
        coEvery { tokens.leer() } returns "jwt"
        coEvery { api.preferencias() } returns mapOf("tienda:enc" to "S2")
        val repo = repo(); repo.restaurar()
        assertNull(repo.datos.value.tiendaId)
    }

    @Test fun sesionRevocadaBorraTokenRoom() = runTest {
        coEvery { tokens.leer() } returns "jwt"
        coEvery { CuentasRemotas.vigente() } throws http(401)
        val repo = repo(); val error = fallo { repo.restaurar() }
        assertEquals(401, error.status)
        assertNull(repo.datos.value.usuario)
        coVerify { tokens.borrar() }
    }

    @Test fun permisosDenegadosNoBorranTokenLocal() = runTest {
        coEvery { tokens.leer() } returns "jwt"
        coEvery { CuentasRemotas.vigente() } throws http(403)
        val repo = repo(); val error = fallo { repo.restaurar() }
        assertEquals(403, error.status)
        coVerify(exactly = 0) { tokens.borrar() }
    }

    @Test fun logoutInvalidaTokenYLimpiaEstado() = runTest {
        val repo = repo(); autenticado(repo); repo.logout()
        assertNull(repo.datos.value.usuario)
        coVerify(atLeast = 2) { tokens.borrar() }
        coVerify(exactly = 1) { CuentasRemotas.revocar() }
    }

    @Test fun logoutSinConexionIgualmenteLimpiaSesionLocal() = runTest {
        coEvery { CuentasRemotas.revocar() } throws IOException("sin Internet")
        val repo = repo(); autenticado(repo); repo.logout()
        assertNull(repo.datos.value.usuario)
        coVerify(atLeast = 2) { tokens.borrar() }
    }

    @Test fun refrescarConSesionActualizaExistencias() = runTest {
        val repo = repo(); autenticado(repo)
        val nuevo = snapshot.copy(existencias = listOf(existencia.copy(cantidad = 13)))
        coEvery { api.leer() } returns nuevo
        repo.refrescar()
        assertEquals(13, repo.datos.value.snapshot.existencias.single().cantidad)
    }

    @Test fun refrescarSinSesionNoHaceLlamadas() = runTest {
        val repo = repo(); repo.refrescar()
        coVerify(exactly = 0) { api.leer() }
    }

    @Test fun seleccionarSucursalValidaGuardaPreferenciaRemota() = runTest {
        val repo = repo(); autenticado(repo)
        repo.seleccionar("S1")
        assertEquals("S1", repo.datos.value.tiendaId)
        coVerify { api.preferencia("tienda:enc", match { it.valor == "S1" }) }
    }

    @Test fun rechazaSeleccionSinSesion() = runTest {
        val repo = repo(); val e = fallo { repo.seleccionar("S1") }
        assertEquals("SESION", e.codigo)
    }

    @Test fun rechazaSeleccionDeSucursalNoDisponible() = runTest {
        val repo = repo(); autenticado(repo)
        val e = fallo { repo.seleccionar("S2") }
        assertEquals("TIENDA", e.codigo)
    }

    @Test fun encuentraProductoPorSkuIgnorandoMayusculas() = runTest {
        val repo = repo(); autenticado(repo); repo.seleccionar("S1")
        assertEquals(existencia, repo.buscar(" abc1 "))
    }

    @Test fun encuentraProductoPorCodigoDeBarras() = runTest {
        val repo = repo(); autenticado(repo); repo.seleccionar("S1")
        assertEquals(existencia, repo.buscar("7890123456789"))
    }

    @Test fun rechazaProductosInactivosYDesconocidos() = runTest {
        val repo = repo(); autenticado(repo); repo.seleccionar("S1")
        val e = fallo { repo.buscar("ZZZ") }; assertEquals("PRODUCTO", e.codigo)
        coEvery { api.leer() } returns snapshot.copy(existencias = listOf(existencia.copy(producto = producto.copy(inactivo = true))))
        repo.refrescar()
        val e2 = fallo { repo.buscar("ABC1") }; assertEquals("PRODUCTO", e2.codigo)
    }

    @Test fun preferenciasLocalesYRemotasSeAlmacenanPorSuClave() = runTest {
        val repo = repo()
        repo.preferencias.escribir("usuario-recordado", "enc")
        verify { editor.putString("usuario-recordado", "enc") }
        every { prefs.getString("usuario-recordado", null) } returns "enc"
        assertEquals("enc", repo.preferencias.leer("usuario-recordado"))
        repo.preferencias.escribir("filtro", "activo")
        assertEquals("activo", repo.preferencias.leer("filtro"))
        coVerify { api.preferencia("filtro", match { it.valor == "activo" }) }
        repo.preferencias.borrar("filtro")
        assertNull(repo.preferencias.leer("filtro"))
        coVerify { api.borrar("filtro") }
        repo.preferencias.borrar("usuario-recordado")
        verify { editor.remove("usuario-recordado") }
    }

    @Test fun errorHttpRetornaMensajeDelServidorYEstado() = runTest {
        val repo = repo(); autenticado(repo)
        coEvery { api.leer() } throws http(409, """{"code":"CONFLICTO","mensaje":"Version antigua"}""")
        val e = fallo { repo.refrescar() }
        assertEquals("CONFLICTO", e.codigo)
        assertEquals(409, e.status)
        assertEquals("Version antigua", e.message)
    }

    @Test fun errorHttpUsaMensajesDeEstadoCuandoNoHayDetalle() = runTest {
        val repo = repo(); autenticado(repo)
        for(codigo in listOf(401,403,500)) {
            coEvery { api.leer() } throws http(codigo)
            val e = fallo { repo.refrescar() }
            assertEquals(codigo, e.status)
            assertEquals("SERVICIO", e.codigo)
        }
    }

    @Test fun fallasDeRedPresentanMensajesSegunLaCausa() = runTest {
        val repo = repo(); autenticado(repo)
        val causas = listOf(
            UnknownHostException("dns") to "No se encuentra el servidor",
            SocketTimeoutException("timeout") to "tardó demasiado",
            ConnectException("socket") to "No se pudo establecer conexión",
            SSLException("ssl") to "HTTPS",
            IOException("red") to "Sin conexión al servicio",
        )
        for((causa, contenido) in causas) {
            coEvery { api.leer() } throws causa
            val e = fallo { repo.refrescar() }
            assertEquals("RED", e.codigo)
            assertTrue("No encontró mensaje: $contenido", e.message.orEmpty().contains(contenido))
            assertFalse(e.incierto)
        }
    }

    @Test fun unaEscrituraDeInventarioConFalloDeRedQuedaIncierta() = runTest {
        val repo = repo(); autenticado(repo)
        val solicitud = MovimientoRequest("S1","ABC1","ENTRADA",2,"Abastecimiento","R1",1L,"op-unica")
        coEvery { api.movimiento(any()) } throws IOException("sin respuesta")
        val e = fallo { repo.movimiento(solicitud) }
        assertTrue(e.incierto)
        assertEquals("RED", e.codigo)
    }

    @Test fun losCambiosActualizanSnapshotYDevuelvenRecibos() = runTest {
        val repo = repo(); autenticado(repo)
        val nuevo = snapshot.copy(actualizadoUtc = "2026-12-06T00:00:00Z")
        val movimiento = Movimiento("m1","S1","ABC1","ENTRADA",2,5,7,"in","ref","enc","2026-12-06T00:00:00Z","")
        val conteo = Conteo("c1","S1","ABC1",5,4,"obs","enc","2026-12-06T00:00:00Z","PENDIENTE",1L,"","","","")
        val resolucion = Resolucion(conteo, existencia, Evento("e1","S1","ABC1","AJUSTE","Ajuste",-1,5,4,"obs","ref","enc","2026-12-06T00:00:00Z","ok"))
        val reposicion = Reposicion("r1","S1","ABC1",2,"pedido","S2","enc","2026-12-06T00:00:00Z","PENDIENTE")
        val solicitud = MovimientoRequest("S1","ABC1","ENTRADA",2,"Abastecimiento","R1",1L,"op-unica")
        val conteoReq = ConteoRequest("S1","ABC1",4,"observar",1L,"c-unico")
        val resolverReq = ResolverRequest(true,"corregir",1L,"r-unico")
        val reponerReq = ReposicionRequest("S1","ABC1",2,"pedido","S2","p-unico")
        val estadoReq = EstadoTiendaRequest(false,"e-unico")
        val productoReq = CatalogoProductoRequest("ABC1","7890123456789","Café","Alimentos","ud","A1",2,listOf("S1"))
        coEvery { api.movimiento(solicitud) } returns Resultado(movimiento,nuevo)
        coEvery { api.contar(conteoReq) } returns Resultado(conteo,nuevo)
        coEvery { api.resolver("c1",resolverReq) } returns Resultado(resolucion,nuevo)
        coEvery { api.reponer(reponerReq) } returns Resultado(reposicion,nuevo)
        coEvery { api.cambiarSucursal("S1",estadoReq) } returns Resultado(s1.copy(activa=false),nuevo)
        coEvery { api.guardarProducto(productoReq, true) } returns Resultado(producto,nuevo)
        coEvery { api.cambiarEstadoProducto("ABC1", true) } returns Resultado(producto,nuevo)
        assertEquals(movimiento,repo.movimiento(solicitud))
        assertEquals(conteo,repo.contar(conteoReq))
        assertEquals(resolucion,repo.resolver("c1",resolverReq))
        assertEquals(reposicion,repo.reponer(reponerReq))
        assertEquals(false,repo.cambiarSucursal("S1",estadoReq).activa)
        assertEquals(producto,repo.guardarProducto(productoReq,true))
        assertEquals(producto,repo.cambiarEstadoProducto("ABC1",true))
        assertEquals(nuevo,repo.datos.value.snapshot)
    }
}

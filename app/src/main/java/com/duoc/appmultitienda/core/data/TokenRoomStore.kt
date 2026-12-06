package com.duoc.appmultitienda.core.data

import android.content.Context
import com.duoc.appmultitienda.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException

/**
 * Almacenamiento LOCAL principal del token: Room + Android Keystore.
 * La primera lectura puede copiar un token antiguo de DataStore a Room sin
 * descifrarlo ni cambiar la clave, gracias al formato AES-GCM compatible.
 *
 * Solo guarda el token; usuarios, roles, productos y movimientos continuan
 * en el unico backend de Spring Boot conectado a PostgreSQL en Render.
 */
class TokenRoomStore(
    context: Context,
    private val base: SesionRoomDatabase = SesionRoomDatabase.obtener(context),
    private val importarLegado: Boolean = true,
    private val servidor: String = BuildConfig.API_URL,
) {
    private val dao = base.sesionDao()
    private val cifrado = CifradoTokenSesion()
    private val legado = if (importarLegado) TokenDataStoreLegado(context) else null
    private val mutex = Mutex()

    /** Conserva el token solo cuando el usuario marca "Mantener sesion". */
    suspend fun guardar(token: String) = mutex.withLock {
        withContext(Dispatchers.IO) {
            val contenido = cifrado.cifrar(token, servidor)
            dao.guardar(SesionEntity(servidor, contenido))
            limpiarLegadoSiEsPosible()
        }
    }

    suspend fun leer(): String? = mutex.withLock {
        withContext(Dispatchers.IO) {
            // Si existe una fila vacia, fue un cierre de sesion: NO reimportar.
            val fila = dao.leer(servidor)
            val contenido = if (fila != null) {
                fila.tokenCifrado
            } else {
                // Migracion automatica de una instalacion DataStore a Room.
                val anterior = legado?.leerCifrado(servidor)
                dao.guardar(SesionEntity(servidor, anterior))
                if (anterior != null) limpiarLegadoSiEsPosible()
                anterior
            }
            if (contenido == null) return@withContext null
            try {
                cifrado.descifrar(contenido, servidor)
            } catch (_: GeneralSecurityException) {
                // Token o clave invalidos: no intentar restaurar una sesion corrupta.
                dao.guardar(SesionEntity(servidor, null))
                limpiarLegadoSiEsPosible()
                null
            } catch (_: IllegalArgumentException) {
                dao.guardar(SesionEntity(servidor, null))
                limpiarLegadoSiEsPosible()
                null
            }
        }
    }

    /** Tombstone: deja un registro sin token para impedir que reaparezca la sesion legada. */
    suspend fun borrar() = mutex.withLock {
        withContext(Dispatchers.IO) {
            dao.guardar(SesionEntity(servidor, null))
            limpiarLegadoSiEsPosible()
        }
    }

    private suspend fun limpiarLegadoSiEsPosible() {
        try {
            legado?.borrar(servidor)
        } catch (_: IOException) {
            // La fila Room tiene prioridad: una copia legada nunca se reimportara.
        }
    }
}

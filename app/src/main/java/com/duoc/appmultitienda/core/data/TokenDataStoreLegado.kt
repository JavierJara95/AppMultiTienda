package com.duoc.appmultitienda.core.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

/**
 * SOLO compatibilidad de actualizacion: lee el token cifrado por la version antigua.
 * Nunca almacena tokens nuevos. Tras importarlo a Room, intenta borrar la copia.
 * La dependencia DataStore se conserva temporalmente para no cerrar sesiones
 * existentes durante una actualizacion de la aplicacion.
 */
private val Context.sesionLegada by preferencesDataStore(name = "sesion")

internal class TokenDataStoreLegado(context: Context) {
    private val store = context.applicationContext.sesionLegada

    suspend fun leerCifrado(servidor: String): String? =
        store.data.first()[stringPreferencesKey("token:" + servidor)]

    suspend fun borrar(servidor: String) {
        val campo = stringPreferencesKey("token:" + servidor)
        store.edit { it.remove(campo) }
    }
}

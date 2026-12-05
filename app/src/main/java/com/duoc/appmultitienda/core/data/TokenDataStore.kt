package com.duoc.appmultitienda.core.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.duoc.appmultitienda.BuildConfig
import kotlinx.coroutines.flow.first
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.sesiones by preferencesDataStore(name = "sesion")

class TokenDataStore(context: Context) {
    private val store = context.applicationContext.sesiones
    private val campo = stringPreferencesKey("token:" + BuildConfig.API_URL)

    private fun clave(): SecretKey {
        val alias = "multitienda.sesion.v1"
        val almacen = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (almacen.getKey(alias, null) as? SecretKey)?.let { return it }
        val parametros = KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(parametros) }.generateKey()
    }

    suspend fun guardar(token: String) {
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
        cifrador.init(Cipher.ENCRYPT_MODE, clave())
        cifrador.updateAAD(BuildConfig.API_URL.toByteArray())
        val cifrado = cifrador.doFinal(token.toByteArray())
        val valor = Base64.encodeToString(cifrador.iv + cifrado, Base64.NO_WRAP)
        store.edit { it[campo] = valor }
    }

    suspend fun leer(): String? {
        val valor = store.data.first()[campo] ?: return null
        return try {
            val bytes = Base64.decode(valor, Base64.NO_WRAP)
            require(bytes.size >= 28)
            val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
            cifrador.init(Cipher.DECRYPT_MODE, clave(), GCMParameterSpec(128, bytes, 0, 12))
            cifrador.updateAAD(BuildConfig.API_URL.toByteArray())
            String(cifrador.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            borrar()
            null
        } catch (_: IllegalArgumentException) {
            borrar()
            null
        }
    }

    suspend fun borrar() { store.edit { it.remove(campo) } }
}

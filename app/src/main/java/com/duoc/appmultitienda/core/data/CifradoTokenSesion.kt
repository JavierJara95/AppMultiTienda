package com.duoc.appmultitienda.core.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-GCM con clave NO exportable del Android Keystore.
 * Conserva exactamente el alias, formato y AAD de la version previa con DataStore:
 * los tokens cifrados anteriormente pueden recuperarse tras la actualizacion.
 */
internal class CifradoTokenSesion {
    private fun clave(): SecretKey {
        val alias = "multitienda.sesion.v1"
        val almacen = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (almacen.getKey(alias, null) as? SecretKey)?.let { return it }
        val parametros = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore",
        ).apply { init(parametros) }.generateKey()
    }

    fun cifrar(token: String, servidor: String): String {
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
        cifrador.init(Cipher.ENCRYPT_MODE, clave())
        cifrador.updateAAD(servidor.toByteArray(Charsets.UTF_8))
        val contenido = cifrador.doFinal(token.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cifrador.iv + contenido, Base64.NO_WRAP)
    }

    fun descifrar(valor: String, servidor: String): String {
        val bytes = Base64.decode(valor, Base64.NO_WRAP)
        require(bytes.size >= 28) { "Token cifrado incompleto" } // IV(12) + GCM tag(16)
        val cifrador = Cipher.getInstance("AES/GCM/NoPadding")
        cifrador.init(Cipher.DECRYPT_MODE, clave(), GCMParameterSpec(128, bytes, 0, 12))
        cifrador.updateAAD(servidor.toByteArray(Charsets.UTF_8))
        return String(cifrador.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }
}

package com.duoc.appmultitienda

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import com.duoc.appmultitienda.BuildConfig

/** Solo sobre una base dedicada y credenciales entregadas al runner. */
internal fun clavePrueba(): String {
    val args = InstrumentationRegistry.getArguments()
    assumeTrue("Configura una base de pruebas y habilita la prueba remota",
        args.getString("backendPruebas") == BuildConfig.API_URL && !BuildConfig.API_URL.contains("appmultitienda.onrender.com"))
    return requireNotNull(args.getString("clavePrueba"))
}

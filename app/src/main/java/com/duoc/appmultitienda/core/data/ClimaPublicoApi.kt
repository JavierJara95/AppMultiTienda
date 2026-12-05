package com.duoc.appmultitienda.core.data

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

/** API pública independiente del backend MultiTienda y de PostgreSQL/Render. */
interface ClimaPublicoApi {
    @GET("v1/forecast")
    suspend fun actual(
        @Query("latitude") latitude: Double = -33.45,
        @Query("longitude") longitude: Double = -70.65,
        @Query("current") current: String = "temperature_2m,relative_humidity_2m",
        @Query("timezone") timezone: String = "America/Santiago"
    ): PronosticoPublico
}

data class PronosticoPublico(val current: ValoresActuales?)
data class ValoresActuales(
    val temperature_2m: Double?,
    val relative_humidity_2m: Int?
)

object ClimaPublico {
    private val api: ClimaPublicoApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.open-meteo.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ClimaPublicoApi::class.java)
    }

    suspend fun consultar(): PronosticoPublico = api.actual()
}

package com.duoc.appmultitienda.core.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.duoc.appmultitienda.core.data.ClimaPublico
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException

/**
 * IE 3.1.3: consumo de una API REST pública con Retrofit (Open-Meteo).
 * Ejemplo académico: datos de Santiago, independientes del inventario y de Render.
 */
@Composable
fun ClimaExternoCard() {
    var version by remember { mutableIntStateOf(0) }
    var temperatura by remember { mutableStateOf<String?>(null) }
    var humedad by remember { mutableStateOf<String?>(null) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var cargando by remember { mutableStateOf(true) }

    LaunchedEffect(version) {
        cargando = true
        mensaje = null
        try {
            val actual = ClimaPublico.consultar().current
            temperatura = actual?.temperature_2m?.let { "$it °C" }
            humedad = actual?.relative_humidity_2m?.let { "$it %" }
            if (temperatura == null) mensaje = "Sin datos meteorológicos disponibles."
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            mensaje = "Sin conexión con el servicio meteorológico."
        } catch (_: HttpException) {
            mensaje = "El servicio meteorológico no respondió correctamente."
        } finally {
            cargando = false
        }
    }

    Tarjeta {
        Text("API pública · Clima en Santiago", style = MaterialTheme.typography.titleMedium)
        Text("Open-Meteo, independiente del servidor MultiTienda.", style = MaterialTheme.typography.bodySmall)
        if (cargando) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            temperatura?.let { Linea("Temperatura", it) }
            humedad?.let { Linea("Humedad relativa", it) }
            mensaje?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        TextButton(onClick = { version++ }, enabled = !cargando) { Text("Actualizar clima") }
    }
}

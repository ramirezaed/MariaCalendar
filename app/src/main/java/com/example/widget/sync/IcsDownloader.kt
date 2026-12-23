package com.example.widget.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Descarga el texto de un `.ics` remoto. Se inyecta para poder sustituirlo en pruebas. */
fun interface IcsFetcher {
    suspend fun fetch(url: String): String
}

/** Descargador HTTP sencillo con timeouts, redirecciones y límite de tamaño. */
class HttpIcsDownloader(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 25_000,
    private val maxBytes: Int = 10 * 1024 * 1024,
) : IcsFetcher {

    override suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty(
                "Accept",
                "text/calendar, text/plain;q=0.9, application/octet-stream;q=0.8, */*;q=0.5",
            )
            setRequestProperty("User-Agent", "CalendarioWidget/1.0 (Android)")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IOException("El servidor respondió HTTP $code.")
            }
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) {
                        throw IOException("El archivo .ics supera el tamaño máximo permitido.")
                    }
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            String(bytes, Charsets.UTF_8)
        } catch (error: IOException) {
            throw error
        } catch (error: Exception) {
            throw IOException(error.message ?: "No se pudo descargar el calendario.", error)
        } finally {
            connection.disconnect()
        }
    }
}

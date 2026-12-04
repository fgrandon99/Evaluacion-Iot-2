package com.example.iot2.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class Esp32WifiClient {

    fun normalizeHost(rawHost: String): String {
        return rawHost.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .trimEnd('/')
    }

    suspend fun fetchStatus(host: String): Result<Esp32Status> {
        return executeGet(host, "status")
    }

    suspend fun sendCommand(host: String, endpoint: String): Result<Esp32Status> {
        return executeGet(host, endpoint.trimStart('/'))
    }

    private suspend fun executeGet(rawHost: String, path: String): Result<Esp32Status> =
        withContext(Dispatchers.IO) {
            val host = normalizeHost(rawHost)
            if (host.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Ingresa la IP del ESP32 o luzinteligente.local")
                )
            }

            var connection: HttpURLConnection? = null
            return@withContext try {
                val url = URL("http://$host/$path")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3500
                    readTimeout = 3500
                    useCaches = false
                }

                val responseCode = connection.responseCode
                val body = if (responseCode in 200..299) {
                    connection.inputStream.bufferedReader().use { it.readText() }
                } else {
                    val err = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    return@withContext Result.failure(
                        IOException("ESP32 respondió HTTP $responseCode ${err.take(80)}".trim())
                    )
                }

                val status = Esp32Protocol.parseJson(body) ?: Esp32Protocol.parseLine(body)
                if (status != null) {
                    Result.success(status)
                } else {
                    Result.failure(IOException("Respuesta inesperada del ESP32: ${body.take(80)}"))
                }
            } catch (e: Exception) {
                Result.failure(
                    IOException(
                        "No se pudo conectar por Wi-Fi a http://$host/$path. Verifica que el celular y el ESP32 estén en la misma red Wi-Fi.",
                        e
                    )
                )
            } finally {
                connection?.disconnect()
            }
        }
}

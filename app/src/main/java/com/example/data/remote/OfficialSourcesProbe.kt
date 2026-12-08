package com.example.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class SourceProbeResult(
    val portalId: String,
    val url: String,
    val reachable: Boolean,
    val httpCode: Int?,
    val latencyMs: Long,
    val detail: String
)

data class CongressOpenDataItem(
    val id: String,
    val title: String,
    val kind: String,
    val rawSummary: String
)

data class CongressProbeResponse(
    val endpointUrl: String,
    val success: Boolean,
    val httpCode: Int?,
    val latencyMs: Long,
    val items: List<CongressOpenDataItem>,
    val errorDetail: String? = null
)

object OfficialSourcesProbe {

    suspend fun probePortalUrl(portalId: String, rawUrl: String): SourceProbeResult =
        withContext(Dispatchers.IO) {
            val started = System.currentTimeMillis()
            var conn: HttpURLConnection? = null
            try {
                val url = URL(rawUrl)
                if (url.protocol !in listOf("https", "http")) {
                    return@withContext SourceProbeResult(
                        portalId = portalId,
                        url = rawUrl,
                        reachable = false,
                        httpCode = null,
                        latencyMs = 0L,
                        detail = "Esquema no permitido: solo HTTP/HTTPS."
                    )
                }
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "CorporateGold-Paraguay-SourceVerifier/1.0")
                }
                val code = conn.responseCode
                val latency = System.currentTimeMillis() - started
                val ok = code in 200..399
                SourceProbeResult(
                    portalId = portalId,
                    url = rawUrl,
                    reachable = ok,
                    httpCode = code,
                    latencyMs = latency,
                    detail = if (ok) {
                        "HTTP $code disponible (${latency} ms) · Requiere cotejo de contenido antes de marcar verificado."
                    } else {
                        "Respuesta HTTP $code (${latency} ms) · Verificar disponibilidad o cambio de ruta."
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latency = System.currentTimeMillis() - started
                SourceProbeResult(
                    portalId = portalId,
                    url = rawUrl,
                    reachable = false,
                    httpCode = null,
                    latencyMs = latency,
                    detail = "No disponible (${e::class.simpleName}: ${e.localizedMessage ?: "sin respuesta"})."
                )
            } finally {
                conn?.disconnect()
            }
        }

    /**
     * Prueba real de conectividad contra la API documentada del Congreso Nacional (CC BY 4.0):
     * https://datos.congreso.gov.py/opendata/api/data/ley o proyecto
     * Nunca inventa resultados si la API no responde o devuelve error.
     */
    suspend fun probeCongressOpenData(endpointSuffix: String): CongressProbeResponse =
        withContext(Dispatchers.IO) {
            val cleanSuffix = endpointSuffix.trimStart('/')
            val endpoint = "https://datos.congreso.gov.py/opendata/api/data/$cleanSuffix"
            val started = System.currentTimeMillis()
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 9000
                    readTimeout = 9000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "CorporateGold-Paraguay-OpenDataProbe/1.0")
                }
                val code = conn.responseCode
                val latency = System.currentTimeMillis() - started
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()

                if (code !in 200..299) {
                    return@withContext CongressProbeResponse(
                        endpointUrl = endpoint,
                        success = false,
                        httpCode = code,
                        latencyMs = latency,
                        items = emptyList(),
                        errorDetail = "La API devolvió HTTP $code. Verificar disponibilidad y esquema vigente."
                    )
                }

                val parsedItems = parseCongressJson(body, kind = if (cleanSuffix.startsWith("proyecto")) "Proyecto de Ley (no promulgado)" else "Registro Legislativo")
                CongressProbeResponse(
                    endpointUrl = endpoint,
                    success = true,
                    httpCode = code,
                    latencyMs = latency,
                    items = parsedItems,
                    errorDetail = if (parsedItems.isEmpty()) "Respuesta HTTP $code sin registros reconocibles en el cuerpo JSON." else null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val latency = System.currentTimeMillis() - started
                CongressProbeResponse(
                    endpointUrl = endpoint,
                    success = false,
                    httpCode = null,
                    latencyMs = latency,
                    items = emptyList(),
                    errorDetail = "Sin conexión con datos.congreso.gov.py (${e::class.simpleName}: ${e.localizedMessage ?: "error de red"})."
                )
            } finally {
                conn?.disconnect()
            }
        }

    private fun parseCongressJson(body: String, kind: String): List<CongressOpenDataItem> {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return emptyList()
        return try {
            val array = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    obj.optJSONArray("data")
                        ?: obj.optJSONArray("items")
                        ?: obj.optJSONArray("results")
                        ?: JSONArray().apply { put(obj) }
                }
                else -> JSONArray()
            }
            (0 until minOf(array.length(), 8)).mapNotNull { idx ->
                val item = array.optJSONObject(idx) ?: return@mapNotNull null
                val id = item.optString("id").ifBlank {
                    item.optString("idLey").ifBlank { item.optString("idProyecto", "reg_$idx") }
                }
                val title = item.optString("titulo").ifBlank {
                    item.optString("denominacion").ifBlank {
                        item.optString("numeroLey").ifBlank {
                            item.optString("nombre", "Registro $id")
                        }
                    }
                }
                CongressOpenDataItem(
                    id = id,
                    title = title.take(180),
                    kind = kind,
                    rawSummary = item.toString().take(320)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

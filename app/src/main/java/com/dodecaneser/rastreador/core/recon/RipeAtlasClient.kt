package com.dodecaneser.rastreador.core.recon

import com.dodecaneser.rastreador.core.model.GeoPoint
import com.dodecaneser.rastreador.core.model.Landmark
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

/**
 * RIPE Atlas API v2 Client (HTTPS) for live global ping multilateration landmarks.
 * Supports:
 * - Authenticated one-off ping measurements when a RIPE Atlas API key is supplied.
 * - Read-only public measurement lookup fallback when no API key is configured.
 */
class RipeAtlasClient(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
) {

    companion object {
        private const val BASE_URL = "https://atlas.ripe.net/api/v2"
        private const val FIBER_SPEED_KM_PER_MS = 200.0
        private const val USER_AGENT = "Rastreador-Android/2.0"
    }

    fun fetchLandmarks(
        targetIp: String,
        apiKey: String = "",
        probeCount: Int = 6,
        timeoutMs: Int = 4000
    ): List<Landmark> {
        return try {
            if (apiKey.isNotBlank()) {
                runOneOffMeasurement(targetIp, apiKey, probeCount.coerceIn(2, 15), timeoutMs)
            } else {
                fetchPublicMeasurements(targetIp, timeoutMs)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun runOneOffMeasurement(
        targetIp: String,
        apiKey: String,
        probeCount: Int,
        timeoutMs: Int
    ): List<Landmark> {
        val payload = """
            {
              "definitions": [{
                "type": "ping",
                "af": 4,
                "target": "$targetIp",
                "description": "Rastreador Android Multilateration",
                "packets": 3,
                "is_oneoff": true
              }],
              "probes": [{
                "requested": $probeCount,
                "type": "area",
                "value": "WW"
              }]
            }
        """.trimIndent()

        var conn: HttpURLConnection? = null
        val measurementId = try {
            conn = (URL("$BASE_URL/measurements/").openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Key $apiKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = json.parseToJsonElement(body).jsonObject
            val ids = root["measurements"]?.jsonArray
            ids?.firstOrNull()?.jsonPrimitive?.intOrNull ?: return emptyList()
        } finally {
            conn?.disconnect()
        }

        // Poll briefly for results
        repeat(4) {
            Thread.sleep(2000)
            val landmarks = fetchMeasurementResultsAsLandmarks(measurementId, timeoutMs)
            if (landmarks.isNotEmpty()) return landmarks
        }
        return emptyList()
    }

    private fun fetchPublicMeasurements(targetIp: String, timeoutMs: Int): List<Landmark> {
        val searchObj = httpGetJson(
            "$BASE_URL/measurements/?target=$targetIp&type=ping&status=4&page_size=2",
            timeoutMs
        ) as? JsonObject ?: return emptyList()

        val results = searchObj["results"] as? JsonArray ?: return emptyList()
        val firstId = (results.firstOrNull() as? JsonObject)
            ?.get("id")?.jsonPrimitive?.intOrNull ?: return emptyList()

        return fetchMeasurementResultsAsLandmarks(firstId, timeoutMs)
    }

    private fun fetchMeasurementResultsAsLandmarks(measurementId: Int, timeoutMs: Int): List<Landmark> {
        val items = httpGetJson(
            "$BASE_URL/measurements/$measurementId/results/",
            timeoutMs
        ) as? JsonArray ?: return emptyList()

        val landmarks = mutableListOf<Landmark>()
        for (elem in items.take(8)) {
            val obj = elem as? JsonObject ?: continue
            val prbId = obj["prb_id"]?.jsonPrimitive?.intOrNull ?: continue
            val minRtt = obj["min"]?.jsonPrimitive?.doubleOrNull
                ?.takeIf { it > 0.0 }
                ?: obj["avg"]?.jsonPrimitive?.doubleOrNull?.takeIf { it > 0.0 }
                ?: continue

            val probeObj = httpGetJson("$BASE_URL/probes/$prbId/", timeoutMs) as? JsonObject ?: continue
            val geom = probeObj["geometry"] as? JsonObject ?: continue
            val coords = geom["coordinates"] as? JsonArray ?: continue
            if (coords.size < 2) continue
            val lon = coords[0].jsonPrimitive.doubleOrNull ?: continue
            val lat = coords[1].jsonPrimitive.doubleOrNull ?: continue
            val cc = probeObj["country_code"]?.jsonPrimitive?.content.orEmpty()

            landmarks.add(
                Landmark(
                    id = "RIPE-PRB-$prbId",
                    name = "RIPE Sonda #$prbId ($cc)",
                    city = cc,
                    country = cc,
                    location = GeoPoint(lat, lon),
                    minRttMs = minRtt,
                    maxRadiusKm = (minRtt / 2.0) * FIBER_SPEED_KM_PER_MS
                )
            )
        }
        return landmarks
    }

    private fun httpGetJson(urlStr: String, timeoutMs: Int): kotlinx.serialization.json.JsonElement? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode == 200) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                json.parseToJsonElement(text)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}

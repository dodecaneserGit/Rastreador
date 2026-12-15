package com.dodecaneser.rastreador.core.recon

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class GeoSourceObservation(
    val source: String,
    val weight: Double,
    val lat: Double,
    val lon: Double,
    val country: String = "",
    val countryCode: String = "",
    val region: String = "",
    val city: String = "",
    val zip: String = "",
    val asn: Int = 0,
    val asOrg: String = "",
    val isp: String = "",
    val isCloud: Boolean = false,
    val isProxy: Boolean = false,
    val isAnycast: Boolean = false
)

data class LiveGeoBundle(
    val observations: List<GeoSourceObservation>,
    val hostname: String
)

/**
 * Parallel 4-Source Live GeoIP + Reverse DNS Client:
 * - ip-api.com (w=1.0)
 * - ipwho.is (w=1.0, HTTPS, nested connection.{asn,org,isp})
 * - ipinfo.io (w=1.1, HTTPS, loc/city/region/country/postal/org/anycast)
 * - RIPEstat maxmind-geo-lite (w=0.9, HTTPS)
 *
 * Includes graceful degradation (e.g. HTTP 429 or single-source outage never fails the query)
 * and a thread-safe TTL cache to avoid redundant API calls across recon + multilateration.
 */
class MultiSourceGeoIpClient(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
) {

    private data class CacheEntry(val bundle: LiveGeoBundle, val expiresAtMs: Long)

    companion object {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L // 10 minutes
        private const val SOURCE_TIMEOUT_MS = 3500
        private const val USER_AGENT = "Rastreador-Android/2.0"

        private val cache = ConcurrentHashMap<String, CacheEntry>()
        private val inFlight = ConcurrentHashMap<String, java.util.concurrent.CompletableFuture<LiveGeoBundle>>()
        @Volatile private var ipApiCooldownUntilMs: Long = 0L
        private val executor = Executors.newCachedThreadPool { runnable ->
            Thread(runnable, "rastreador-geo-pool").apply { isDaemon = true }
        }
    }

    fun fetchAll(ip: String, timeoutSec: Int = 5): LiveGeoBundle {
        val now = System.currentTimeMillis()
        cache[ip]?.let { entry ->
            if (entry.expiresAtMs > now && entry.bundle.observations.isNotEmpty()) {
                return entry.bundle
            }
        }

        val totalWaitMs = (timeoutSec * 1000L).coerceIn(800L, 4500L)
        val perCallTimeoutMs = (totalWaitMs - 150L).toInt().coerceIn(600, SOURCE_TIMEOUT_MS)

        // Single-flight deduplication for concurrent requests targeting the same IP
        val created = java.util.concurrent.CompletableFuture<LiveGeoBundle>()
        val existing = inFlight.putIfAbsent(ip, created)
        if (existing != null) {
            return try {
                existing.get(totalWaitMs, TimeUnit.MILLISECONDS)
            } catch (_: Exception) {
                LiveGeoBundle(emptyList(), "")
            }
        }

        return try {
            val fIpInfo = executor.submit(Callable { queryIpInfo(ip, perCallTimeoutMs) })
            val fIpWho = executor.submit(Callable { queryIpWhoIs(ip, perCallTimeoutMs) })
            val fIpApi = executor.submit(Callable { queryIpApi(ip, perCallTimeoutMs) })
            val fRipeStat = executor.submit(Callable { queryRipeStat(ip, perCallTimeoutMs) })
            val fPtr = executor.submit(Callable { resolveReverseDns(ip) })

            val deadline = System.currentTimeMillis() + totalWaitMs
            fun <T> awaitSafe(future: java.util.concurrent.Future<T>): T? {
                val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(30L)
                return try {
                    future.get(remaining, TimeUnit.MILLISECONDS)
                } catch (_: Exception) {
                    future.cancel(true)
                    null
                }
            }

            val observations = mutableListOf<GeoSourceObservation>()
            awaitSafe(fIpInfo)?.let { observations.add(it) }
            awaitSafe(fIpWho)?.let { observations.add(it) }
            awaitSafe(fIpApi)?.let { observations.add(it) }
            awaitSafe(fRipeStat)?.let { observations.add(it) }

            // Fallback to geojs.io (HTTPS) when fewer than 3 primary sources responded
            if (observations.size < 3) {
                val remainingMs = (deadline - System.currentTimeMillis()).toInt().coerceIn(800, 2500)
                queryGeoJs(ip, remainingMs)?.let { observations.add(it) }
            }

            val hostname = awaitSafe(fPtr).orEmpty()

            val bundle = LiveGeoBundle(observations = observations, hostname = hostname)
            if (observations.isNotEmpty()) {
                cache[ip] = CacheEntry(bundle, System.currentTimeMillis() + CACHE_TTL_MS)
            }
            created.complete(bundle)
            bundle
        } finally {
            inFlight.remove(ip, created)
        }
    }

    private fun httpGetJson(urlStr: String, timeoutMs: Int): JsonObject? {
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
                json.parseToJsonElement(text) as? JsonObject
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun queryIpApi(ip: String, timeoutMs: Int): GeoSourceObservation? {
        if (System.currentTimeMillis() < ipApiCooldownUntilMs) return null
        var conn: HttpURLConnection? = null
        val root = try {
            conn = (URL("http://ip-api.com/json/$ip?fields=status,country,countryCode,regionName,city,zip,lat,lon,isp,org,as,hosting,proxy").openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode == 429) {
                ipApiCooldownUntilMs = System.currentTimeMillis() + 60_000L
                return null
            }
            if (conn.responseCode == 200) {
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                json.parseToJsonElement(text) as? JsonObject
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        } ?: return null

        if (root["status"]?.jsonPrimitive?.content != "success") return null
        val lat = root["lat"]?.jsonPrimitive?.doubleOrNull ?: return null
        val lon = root["lon"]?.jsonPrimitive?.doubleOrNull ?: return null
        if (lat == 0.0 && lon == 0.0) return null

        val asString = root["as"]?.jsonPrimitive?.content.orEmpty()
        val parsedAsn = asString.split(" ").firstOrNull()?.removePrefix("AS")?.toIntOrNull() ?: 0
        val isp = root["isp"]?.jsonPrimitive?.content.orEmpty()
        val org = root["org"]?.jsonPrimitive?.content.orEmpty()

        return GeoSourceObservation(
            source = "ip-api.com",
            weight = 1.0,
            lat = lat,
            lon = lon,
            country = root["country"]?.jsonPrimitive?.content.orEmpty(),
            countryCode = root["countryCode"]?.jsonPrimitive?.content.orEmpty(),
            region = root["regionName"]?.jsonPrimitive?.content.orEmpty(),
            city = root["city"]?.jsonPrimitive?.content.orEmpty(),
            zip = root["zip"]?.jsonPrimitive?.content.orEmpty(),
            asn = parsedAsn,
            asOrg = org.ifBlank { isp },
            isp = isp,
            isCloud = root["hosting"]?.jsonPrimitive?.booleanOrNull ?: false,
            isProxy = root["proxy"]?.jsonPrimitive?.booleanOrNull ?: false
        )
    }

    private fun queryIpWhoIs(ip: String, timeoutMs: Int): GeoSourceObservation? {
        val root = httpGetJson("https://ipwho.is/$ip", timeoutMs) ?: return null
        if (root["success"]?.jsonPrimitive?.booleanOrNull != true) return null

        val lat = root["latitude"]?.jsonPrimitive?.doubleOrNull ?: return null
        val lon = root["longitude"]?.jsonPrimitive?.doubleOrNull ?: return null
        if (lat == 0.0 && lon == 0.0) return null

        // Properly parse nested connection.{asn,org,isp}
        val connObj = root["connection"] as? JsonObject
        val asn = connObj?.get("asn")?.jsonPrimitive?.intOrNull ?: 0
        val org = connObj?.get("org")?.jsonPrimitive?.content.orEmpty()
        val isp = connObj?.get("isp")?.jsonPrimitive?.content.orEmpty()

        return GeoSourceObservation(
            source = "ipwho.is",
            weight = 1.0,
            lat = lat,
            lon = lon,
            country = root["country"]?.jsonPrimitive?.content.orEmpty(),
            countryCode = root["country_code"]?.jsonPrimitive?.content.orEmpty(),
            region = root["region"]?.jsonPrimitive?.content.orEmpty(),
            city = root["city"]?.jsonPrimitive?.content.orEmpty(),
            zip = root["postal"]?.jsonPrimitive?.content.orEmpty(),
            asn = asn,
            asOrg = org.ifBlank { isp },
            isp = isp
        )
    }

    private fun queryIpInfo(ip: String, timeoutMs: Int): GeoSourceObservation? {
        val root = httpGetJson("https://ipinfo.io/$ip/json", timeoutMs) ?: return null
        if (root["bogon"]?.jsonPrimitive?.booleanOrNull == true) return null

        val loc = root["loc"]?.jsonPrimitive?.content.orEmpty()
        val parts = loc.split(",")
        if (parts.size != 2) return null
        val lat = parts[0].trim().toDoubleOrNull() ?: return null
        val lon = parts[1].trim().toDoubleOrNull() ?: return null
        if (lat == 0.0 && lon == 0.0) return null

        val orgField = root["org"]?.jsonPrimitive?.content.orEmpty()
        var asn = 0
        var asOrg = orgField
        if (orgField.startsWith("AS")) {
            val spaceIdx = orgField.indexOf(' ')
            if (spaceIdx > 2) {
                asn = orgField.substring(2, spaceIdx).toIntOrNull() ?: 0
                asOrg = orgField.substring(spaceIdx + 1).trim()
            } else {
                asn = orgField.removePrefix("AS").toIntOrNull() ?: 0
            }
        }

        val countryCode = root["country"]?.jsonPrimitive?.content.orEmpty()

        return GeoSourceObservation(
            source = "ipinfo.io",
            weight = 1.1,
            lat = lat,
            lon = lon,
            country = countryCode,
            countryCode = countryCode,
            region = root["region"]?.jsonPrimitive?.content.orEmpty(),
            city = root["city"]?.jsonPrimitive?.content.orEmpty(),
            zip = root["postal"]?.jsonPrimitive?.content.orEmpty(),
            asn = asn,
            asOrg = asOrg,
            isp = asOrg,
            isAnycast = root["anycast"]?.jsonPrimitive?.booleanOrNull ?: false
        )
    }

    private fun queryRipeStat(ip: String, timeoutMs: Int): GeoSourceObservation? {
        val root = httpGetJson(
            "https://stat.ripe.net/data/maxmind-geo-lite/data.json?resource=$ip",
            timeoutMs
        ) ?: return null

        val data = root["data"] as? JsonObject ?: return null
        val located = data["located_resources"] as? JsonArray ?: return null
        if (located.isEmpty()) return null
        val firstRes = located[0] as? JsonObject ?: return null
        val locations = firstRes["locations"] as? JsonArray ?: return null
        if (locations.isEmpty()) return null

        val locObj = locations[0] as? JsonObject ?: return null
        val lat = locObj["latitude"]?.jsonPrimitive?.doubleOrNull ?: return null
        val lon = locObj["longitude"]?.jsonPrimitive?.doubleOrNull ?: return null
        if (lat == 0.0 && lon == 0.0) return null

        val countryCode = locObj["country"]?.jsonPrimitive?.content.orEmpty()
        val city = locObj["city"]?.jsonPrimitive?.content.orEmpty()

        return GeoSourceObservation(
            source = "RIPEstat",
            weight = 0.9,
            lat = lat,
            lon = lon,
            country = countryCode,
            countryCode = countryCode,
            city = city
        )
    }

    private fun queryGeoJs(ip: String, timeoutMs: Int): GeoSourceObservation? {
        val root = httpGetJson("https://get.geojs.io/v1/ip/geo/$ip.json", timeoutMs) ?: return null
        val lat = root["latitude"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: return null
        val lon = root["longitude"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: return null
        if (lat == 0.0 && lon == 0.0) return null

        val asn = root["asn"]?.jsonPrimitive?.intOrNull ?: 0
        val org = root["organization_name"]?.jsonPrimitive?.content
            ?: root["organization"]?.jsonPrimitive?.content.orEmpty()

        return GeoSourceObservation(
            source = "geojs.io",
            weight = 0.85,
            lat = lat,
            lon = lon,
            country = root["country"]?.jsonPrimitive?.content.orEmpty(),
            countryCode = root["country_code"]?.jsonPrimitive?.content.orEmpty(),
            region = root["region"]?.jsonPrimitive?.content.orEmpty(),
            city = root["city"]?.jsonPrimitive?.content.orEmpty(),
            asn = asn,
            asOrg = org,
            isp = org
        )
    }

    private fun resolveReverseDns(ip: String): String {
        return try {
            val host = InetAddress.getByName(ip).canonicalHostName
            if (host.isNotBlank() && host != ip) host.trimEnd('.') else ""
        } catch (_: Exception) {
            ""
        }
    }
}

package com.dodecaneser.rastreador.core.recon

/**
 * Parsed geographic hint extracted from PTR/rDNS hostnames:
 * - IATA airport / metro codes (fixed regex handling digit suffixes like fra02s21, mad01)
 * - Datacenter site tokens (fsn1, nbg1, hel1, rbx, gra, sbg, nyc3, ams3, fra1, lon1, sfo2/3, sgp1)
 * - Cloud region tokens (eu-west-1, eu-central-1, us-east-1, etc.)
 */
data class PtrMetroHint(
    val code: String,
    val city: String,
    val countryCode: String,
    val lat: Double,
    val lon: Double,
    val kind: String // "iata", "dc_site", "cloud_region"
)

object PtrMetroParser {

    private val IATA_REGEX = Regex(
        """(?i)(?:^|[-._])(mad|bcn|vlc|svq|bio|agp|zaz|fra|ams|lhr|lon|cdg|par|iad|sfo|sjc|lax|ord|dfw|jfk|ewr|mia|sea|atl|bos|yyz|yul|nrt|hnd|tyo|sin|syd|gru|zrh|vie|arn|hel|cph|dub|mil|mxp|lin|fco|lis|waw|prg|bru|mrs|lys|ham|muc|ber|dus|str)(?:[0-9]|[-._]|$)"""
    )

    private val DC_SITE_REGEX = Regex(
        """(?i)(?:^|[-._])(fsn1|nbg1|hel1|rbx|gra[0-9]?|sbg[0-9]?|nyc3|ams3|fra1|lon1|sfo2|sfo3|sgp1)(?:[0-9]|[-._]|$)"""
    )

    private val CLOUD_REGION_REGEX = Regex(
        """(?i)(?:^|[-._])(eu-west-1|eu-west-2|eu-west-3|eu-central-1|eu-north-1|eu-south-1|eu-south-2|us-east-1|us-east-2|us-west-1|us-west-2|ca-central-1|ap-northeast-1|ap-northeast-2|ap-southeast-1|ap-southeast-2|ap-south-1|sa-east-1)(?:[-._]|$)"""
    )

    private val IATA_COORDS: Map<String, PtrMetroHint> = mapOf(
        "MAD" to PtrMetroHint("MAD", "Madrid", "ES", 40.4168, -3.7038, "iata"),
        "BCN" to PtrMetroHint("BCN", "Barcelona", "ES", 41.3851, 2.1734, "iata"),
        "VLC" to PtrMetroHint("VLC", "Valencia", "ES", 39.4699, -0.3763, "iata"),
        "SVQ" to PtrMetroHint("SVQ", "Sevilla", "ES", 37.3891, -5.9845, "iata"),
        "BIO" to PtrMetroHint("BIO", "Bilbao", "ES", 43.2630, -2.9350, "iata"),
        "AGP" to PtrMetroHint("AGP", "Málaga", "ES", 36.7213, -4.4214, "iata"),
        "ZAZ" to PtrMetroHint("ZAZ", "Zaragoza", "ES", 41.6488, -0.8891, "iata"),
        "FRA" to PtrMetroHint("FRA", "Frankfurt", "DE", 50.1109, 8.6821, "iata"),
        "AMS" to PtrMetroHint("AMS", "Amsterdam", "NL", 52.3676, 4.9041, "iata"),
        "LHR" to PtrMetroHint("LHR", "London", "GB", 51.5074, -0.1278, "iata"),
        "LON" to PtrMetroHint("LON", "London", "GB", 51.5074, -0.1278, "iata"),
        "CDG" to PtrMetroHint("CDG", "Paris", "FR", 48.8566, 2.3522, "iata"),
        "PAR" to PtrMetroHint("PAR", "Paris", "FR", 48.8566, 2.3522, "iata"),
        "IAD" to PtrMetroHint("IAD", "Ashburn", "US", 39.0438, -77.4874, "iata"),
        "SFO" to PtrMetroHint("SFO", "San Francisco", "US", 37.7749, -122.4194, "iata"),
        "SJC" to PtrMetroHint("SJC", "San Jose", "US", 37.3382, -121.8863, "iata"),
        "LAX" to PtrMetroHint("LAX", "Los Angeles", "US", 34.0522, -118.2437, "iata"),
        "ORD" to PtrMetroHint("ORD", "Chicago", "US", 41.8781, -87.6298, "iata"),
        "DFW" to PtrMetroHint("DFW", "Dallas", "US", 32.7767, -96.7970, "iata"),
        "JFK" to PtrMetroHint("JFK", "New York", "US", 40.7128, -74.0060, "iata"),
        "EWR" to PtrMetroHint("EWR", "Newark", "US", 40.7357, -74.1724, "iata"),
        "MIA" to PtrMetroHint("MIA", "Miami", "US", 25.7617, -80.1918, "iata"),
        "SEA" to PtrMetroHint("SEA", "Seattle", "US", 47.6062, -122.3321, "iata"),
        "ATL" to PtrMetroHint("ATL", "Atlanta", "US", 33.7490, -84.3880, "iata"),
        "BOS" to PtrMetroHint("BOS", "Boston", "US", 42.3601, -71.0589, "iata"),
        "YYZ" to PtrMetroHint("YYZ", "Toronto", "CA", 43.6532, -79.3832, "iata"),
        "YUL" to PtrMetroHint("YUL", "Montreal", "CA", 45.5017, -73.5673, "iata"),
        "NRT" to PtrMetroHint("NRT", "Tokyo", "JP", 35.6762, 139.6503, "iata"),
        "HND" to PtrMetroHint("HND", "Tokyo", "JP", 35.6762, 139.6503, "iata"),
        "TYO" to PtrMetroHint("TYO", "Tokyo", "JP", 35.6762, 139.6503, "iata"),
        "SIN" to PtrMetroHint("SIN", "Singapore", "SG", 1.3521, 103.8198, "iata"),
        "SYD" to PtrMetroHint("SYD", "Sydney", "AU", -33.8688, 151.2093, "iata"),
        "GRU" to PtrMetroHint("GRU", "São Paulo", "BR", -23.5505, -46.6333, "iata"),
        "ZRH" to PtrMetroHint("ZRH", "Zurich", "CH", 47.3769, 8.5417, "iata"),
        "VIE" to PtrMetroHint("VIE", "Vienna", "AT", 48.2082, 16.3738, "iata"),
        "ARN" to PtrMetroHint("ARN", "Stockholm", "SE", 59.3293, 18.0686, "iata"),
        "HEL" to PtrMetroHint("HEL", "Helsinki", "FI", 60.1699, 24.9384, "iata"),
        "CPH" to PtrMetroHint("CPH", "Copenhagen", "DK", 55.6761, 12.5683, "iata"),
        "DUB" to PtrMetroHint("DUB", "Dublin", "IE", 53.3498, -6.2603, "iata"),
        "MIL" to PtrMetroHint("MIL", "Milan", "IT", 45.4642, 9.1900, "iata"),
        "MXP" to PtrMetroHint("MXP", "Milan", "IT", 45.4642, 9.1900, "iata"),
        "LIN" to PtrMetroHint("LIN", "Milan", "IT", 45.4642, 9.1900, "iata"),
        "FCO" to PtrMetroHint("FCO", "Rome", "IT", 41.9028, 12.4964, "iata"),
        "LIS" to PtrMetroHint("LIS", "Lisbon", "PT", 38.7223, -9.1393, "iata"),
        "WAW" to PtrMetroHint("WAW", "Warsaw", "PL", 52.2297, 21.0122, "iata"),
        "PRG" to PtrMetroHint("PRG", "Prague", "CZ", 50.0755, 14.4378, "iata"),
        "BRU" to PtrMetroHint("BRU", "Brussels", "BE", 50.8503, 4.3517, "iata"),
        "MRS" to PtrMetroHint("MRS", "Marseille", "FR", 43.2965, 5.3698, "iata"),
        "LYS" to PtrMetroHint("LYS", "Lyon", "FR", 45.7640, 4.8357, "iata"),
        "HAM" to PtrMetroHint("HAM", "Hamburg", "DE", 53.5511, 9.9937, "iata"),
        "MUC" to PtrMetroHint("MUC", "Munich", "DE", 48.1351, 11.5820, "iata"),
        "BER" to PtrMetroHint("BER", "Berlin", "DE", 52.5200, 13.4050, "iata"),
        "DUS" to PtrMetroHint("DUS", "Düsseldorf", "DE", 51.2277, 6.7735, "iata"),
        "STR" to PtrMetroHint("STR", "Stuttgart", "DE", 48.7758, 9.1829, "iata")
    )

    private val DC_SITE_COORDS: Map<String, PtrMetroHint> = mapOf(
        "FSN1" to PtrMetroHint("FSN1", "Falkenstein", "DE", 50.4789, 12.3705, "dc_site"),
        "NBG1" to PtrMetroHint("NBG1", "Nürnberg", "DE", 49.4312, 11.0264, "dc_site"),
        "HEL1" to PtrMetroHint("HEL1", "Helsinki", "FI", 60.4072, 25.0264, "dc_site"),
        "RBX" to PtrMetroHint("RBX", "Roubaix", "FR", 50.6927, 3.1778, "dc_site"),
        "GRA" to PtrMetroHint("GRA", "Gravelines", "FR", 50.9872, 2.1245, "dc_site"),
        "SBG" to PtrMetroHint("SBG", "Strasbourg", "FR", 48.5303, 7.7942, "dc_site"),
        "NYC3" to PtrMetroHint("NYC3", "New York", "US", 40.7402, -74.0022, "dc_site"),
        "AMS3" to PtrMetroHint("AMS3", "Amsterdam", "NL", 52.3906, 4.8517, "dc_site"),
        "FRA1" to PtrMetroHint("FRA1", "Frankfurt", "DE", 50.1160, 8.7300, "dc_site"),
        "LON1" to PtrMetroHint("LON1", "London", "GB", 51.5113, -0.0076, "dc_site"),
        "SFO2" to PtrMetroHint("SFO2", "San Francisco", "US", 37.7749, -122.4194, "dc_site"),
        "SFO3" to PtrMetroHint("SFO3", "San Francisco", "US", 37.7749, -122.4194, "dc_site"),
        "SGP1" to PtrMetroHint("SGP1", "Singapore", "SG", 1.2966, 103.7764, "dc_site")
    )

    private val CLOUD_REGION_COORDS: Map<String, PtrMetroHint> = mapOf(
        "EU-WEST-1" to PtrMetroHint("DUB", "Dublin", "IE", 53.3498, -6.2603, "cloud_region"),
        "EU-WEST-2" to PtrMetroHint("LON", "London", "GB", 51.5074, -0.1278, "cloud_region"),
        "EU-WEST-3" to PtrMetroHint("PAR", "Paris", "FR", 48.8566, 2.3522, "cloud_region"),
        "EU-CENTRAL-1" to PtrMetroHint("FRA", "Frankfurt", "DE", 50.1109, 8.6821, "cloud_region"),
        "EU-NORTH-1" to PtrMetroHint("ARN", "Stockholm", "SE", 59.3293, 18.0686, "cloud_region"),
        "EU-SOUTH-1" to PtrMetroHint("MIL", "Milan", "IT", 45.4642, 9.1900, "cloud_region"),
        "EU-SOUTH-2" to PtrMetroHint("ZAZ", "Zaragoza", "ES", 41.6488, -0.8891, "cloud_region"),
        "US-EAST-1" to PtrMetroHint("IAD", "Ashburn", "US", 39.0438, -77.4874, "cloud_region"),
        "US-EAST-2" to PtrMetroHint("CMH", "Columbus", "US", 39.9612, -82.9988, "cloud_region"),
        "US-WEST-1" to PtrMetroHint("SJC", "San Jose", "US", 37.3382, -121.8863, "cloud_region"),
        "US-WEST-2" to PtrMetroHint("PDX", "Boardman", "US", 45.8399, -119.7006, "cloud_region"),
        "CA-CENTRAL-1" to PtrMetroHint("YUL", "Montreal", "CA", 45.5017, -73.5673, "cloud_region"),
        "AP-NORTHEAST-1" to PtrMetroHint("NRT", "Tokyo", "JP", 35.6762, 139.6503, "cloud_region"),
        "AP-NORTHEAST-2" to PtrMetroHint("ICN", "Seoul", "KR", 37.5665, 126.9780, "cloud_region"),
        "AP-SOUTHEAST-1" to PtrMetroHint("SIN", "Singapore", "SG", 1.3521, 103.8198, "cloud_region"),
        "AP-SOUTHEAST-2" to PtrMetroHint("SYD", "Sydney", "AU", -33.8688, 151.2093, "cloud_region"),
        "AP-SOUTH-1" to PtrMetroHint("BOM", "Mumbai", "IN", 19.0760, 72.8777, "cloud_region"),
        "SA-EAST-1" to PtrMetroHint("GRU", "São Paulo", "BR", -23.5505, -46.6333, "cloud_region")
    )

    fun extractHint(hostname: String): PtrMetroHint? {
        if (hostname.isBlank()) return null

        // 1. Specific DC site token (most precise)
        DC_SITE_REGEX.find(hostname)?.groupValues?.getOrNull(1)?.uppercase()?.let { raw ->
            val key = when {
                raw.startsWith("GRA") -> "GRA"
                raw.startsWith("SBG") -> "SBG"
                else -> raw
            }
            DC_SITE_COORDS[key]?.let { return it }
        }

        // 2. Cloud region token
        CLOUD_REGION_REGEX.find(hostname)?.groupValues?.getOrNull(1)?.uppercase()?.let { key ->
            CLOUD_REGION_COORDS[key]?.let { return it }
        }

        // 3. IATA airport/metro code
        IATA_REGEX.find(hostname)?.groupValues?.getOrNull(1)?.uppercase()?.let { code ->
            IATA_COORDS[code]?.let { return it }
        }

        return null
    }
}

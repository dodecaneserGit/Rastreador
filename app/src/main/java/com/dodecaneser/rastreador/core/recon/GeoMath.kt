package com.dodecaneser.rastreador.core.recon

import kotlin.math.*

/**
 * Geodesic math, IPv4 CIDR matching, and Anycast/private-network classification utilities.
 */
object GeoMath {

    private val KNOWN_ANYCAST_CIDRS = listOf(
        "1.1.1.0/24",
        "1.0.0.0/24",
        "8.8.8.0/24",
        "8.8.4.0/24",
        "9.9.9.0/24",
        "149.112.112.0/24",
        "208.67.222.0/24",
        "208.67.220.0/24",
        // DNS Root Servers (a.root-servers.net .. m.root-servers.net)
        "198.41.0.0/24",
        "170.247.170.0/24",
        "199.9.14.0/24",
        "192.33.4.0/24",
        "199.7.91.0/24",
        "192.203.230.0/24",
        "192.5.5.0/24",
        "192.112.36.0/24",
        "198.97.190.0/24",
        "192.36.148.0/24",
        "192.58.128.0/24",
        "193.0.14.0/24",
        "199.7.83.0/24",
        "202.12.27.0/24"
    )

    val PURE_ANYCAST_ASNS: Set<Int> = setOf(
        13335, // Cloudflare
        19281, // Quad9
        54113, // Fastly
        20940  // Akamai
    )

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2.0).pow(2) +
            sin(dLon / 2.0).pow(2) * cos(rLat1) * cos(rLat2)
        val c = 2.0 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1.0 - a).coerceIn(0.0, 1.0)))
        return 6371.0 * c
    }

    fun isValidIPv4(ip: String): Boolean {
        val parts = ip.split(".")
        if (parts.size != 4) return false
        return parts.all {
            val n = it.toIntOrNull()
            n != null && n in 0..255
        }
    }

    fun ipToLong(ip: String): Long {
        val parts = ip.split(".")
        if (parts.size != 4) return 0L
        val b0 = parts[0].toLongOrNull() ?: return 0L
        val b1 = parts[1].toLongOrNull() ?: return 0L
        val b2 = parts[2].toLongOrNull() ?: return 0L
        val b3 = parts[3].toLongOrNull() ?: return 0L
        if (b0 !in 0..255 || b1 !in 0..255 || b2 !in 0..255 || b3 !in 0..255) return 0L
        return (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }

    fun cidrMatches(cidr: String, ipLong: Long): Boolean {
        val parts = cidr.split("/")
        if (parts.size != 2) return false
        val netStr = parts[0]
        val prefix = parts[1].toIntOrNull() ?: return false
        if (prefix !in 0..32) return false
        val mask = if (prefix == 0) 0L else (-1L shl (32 - prefix)) and 0xFFFFFFFFL
        val netLong = ipToLong(netStr) and mask
        return (ipLong and mask) == netLong
    }

    fun isLoopbackIPv4(ip: String): Boolean =
        ip == "127.0.0.1" || ip.startsWith("127.")

    fun isPrivateIPv4(ip: String): Boolean {
        if (ip.startsWith("10.") || ip.startsWith("192.168.")) return true
        if (ip.startsWith("172.")) {
            val second = ip.split(".").getOrNull(1)?.toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        return false
    }

    fun isKnownAnycastPrefix(ip: String): Boolean {
        val ipLong = ipToLong(ip)
        if (ipLong == 0L) return false
        return KNOWN_ANYCAST_CIDRS.any { cidrMatches(it, ipLong) }
    }
}

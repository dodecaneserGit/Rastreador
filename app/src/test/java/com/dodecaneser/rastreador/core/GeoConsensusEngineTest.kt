package com.dodecaneser.rastreador.core

import com.dodecaneser.rastreador.core.model.BridgeEnvelope
import com.dodecaneser.rastreador.core.model.TunnelResult
import com.dodecaneser.rastreador.core.recon.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class GeoConsensusEngineTest {

    private val engine = GeoConsensusEngine()
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun testMultiSourceConsensusRejectsOutlier() {
        // 3 sources agree in Madrid (~40.42, -3.70), 1 rogue source says Barcelona (~41.39, 2.17)
        val obs = listOf(
            GeoSourceObservation("ipinfo.io", 1.1, 40.4168, -3.7038, "ES", "ES", "Madrid", "Madrid", "28001", 3352, "Telefonica", "Telefonica"),
            GeoSourceObservation("ipwho.is", 1.0, 40.4200, -3.7000, "Spain", "ES", "Madrid", "Madrid", "28001", 3352, "Telefonica", "Telefonica"),
            GeoSourceObservation("ip-api.com", 1.0, 40.4150, -3.7050, "Spain", "ES", "Madrid", "Madrid", "28001", 3352, "Telefonica", "Telefonica"),
            GeoSourceObservation("RIPEstat", 0.9, 41.3851, 2.1734, "ES", "ES", "Catalonia", "Barcelona", "", 3352, "", "")
        )

        val res = engine.fuse("80.58.250.1", obs, "")
        assertEquals(3, res.sourcesAgreed)
        assertEquals(4, res.geoSources.size)
        assertEquals(3, res.geoSources.count { it.inlier })
        assertEquals(1, res.geoSources.count { !it.inlier && it.source == "RIPEstat" })
        assertTrue("Consensus should be near Madrid", GeoMath.haversineKm(res.latitude, res.longitude, 40.4168, -3.7038) < 5.0)
        assertTrue("Precision should be calibrated >= 1.5 km", res.precisionKm >= 1.5)
    }

    @Test
    fun testDispersedSourcesProduceHonestUncertainty() {
        val obs = listOf(
            GeoSourceObservation("ipinfo.io", 1.1, 40.4168, -3.7038, "ES", "ES", "Madrid", "Madrid"),
            GeoSourceObservation("ipwho.is", 1.0, 41.3851, 2.1734, "Spain", "ES", "Catalonia", "Barcelona")
        )

        val res = engine.fuse("203.0.113.5", obs, "")
        assertEquals(1, res.sourcesAgreed)
        assertEquals("LOW", res.confidence)
        assertTrue("Dispersed sources must report >= 35 km precision (got ${res.precisionKm})", res.precisionKm >= 35.0)
    }

    @Test
    fun testPtrMetroParserFixedRegex() {
        assertEquals("FRA", PtrMetroParser.extractHint("fra02s21-in-f14.1e100.net")?.code)
        assertEquals("MAD", PtrMetroParser.extractHint("mad01s10-in-f4.1e100.net")?.code)
        assertEquals("HEL1", PtrMetroParser.extractHint("static.1.1.216.95.hel1.clients.your-server.de")?.code)
        assertEquals("DUB", PtrMetroParser.extractHint("ec2-52-18-1-1.eu-west-1.compute.amazonaws.com")?.code)
    }

    @Test
    fun testFixedFacilityCoordinates() {
        val upv = FacilityCatalog.KNOWN_FACILITIES.first { it.id == "ES-UPV" }
        assertEquals(39.4811, upv.lat, 0.01)
        assertEquals(-0.3429, upv.lon, 0.01)

        val stanford = FacilityCatalog.KNOWN_FACILITIES.first { it.id == "US-STANFORD" }
        assertEquals(37.4300, stanford.lat, 0.01)
        assertEquals(-122.1733, stanford.lon, 0.01)
    }

    @Test
    fun testNoFalsePositiveFacilityMatches() {
        // "Limited" must NOT match MIT
        assertNull(FacilityCatalog.findStrictMatch(12345, "Smith Limited Corp", "Smith ISP", "host.smithlimited.com", "London"))

        // Generic Hetzner Online GmbH in Helsinki must NOT match Falkenstein
        val helMatch = FacilityCatalog.findStrictMatch(24940, "Hetzner Online GmbH", "Hetzner Online GmbH", "static.1.1.216.95.clients.your-server.de", "Helsinki")
        assertEquals("FI-HETZNER-HEL1", helMatch?.facility?.id)

        // Shared NREN AS766 in Madrid without domain/org must NOT pin to UCM
        assertNull(FacilityCatalog.findStrictMatch(766, "Entidad Publica Empresarial Red.es", "RedIRIS", "unknown.rediris.es", "Madrid"))
    }

    @Test
    fun testAnycastDetectionDoesNotFlagRegionalGoogleUnicast() {
        val googleDnsObs = listOf(
            GeoSourceObservation("ipinfo.io", 1.1, 37.422, -122.084, "US", "US", "CA", "Mountain View", "", 15169, "Google LLC", "Google LLC", isAnycast = true)
        )
        val dnsRes = engine.fuse("8.8.8.8", googleDnsObs, "dns.google")
        assertTrue(dnsRes.isAnycast)
        assertEquals("anycast_edge", dnsRes.resolutionMethod)

        val regionalGceObs = listOf(
            GeoSourceObservation("ipinfo.io", 1.1, 50.1109, 8.6821, "DE", "DE", "Hesse", "Frankfurt", "", 15169, "Google LLC", "Google LLC", isCloud = true, isAnycast = false),
            GeoSourceObservation("ipwho.is", 1.0, 50.1155, 8.6842, "Germany", "DE", "Hesse", "Frankfurt", "", 15169, "Google LLC", "Google LLC")
        )
        val gceRes = engine.fuse("35.198.100.1", regionalGceObs, "1.100.198.35.bc.googleusercontent.com")
        assertFalse("Regional GCE IP on AS15169 must NOT be flagged Anycast", gceRes.isAnycast)
        assertEquals("multi_source_consensus", gceRes.resolutionMethod)
    }

    @Test
    fun testHonestTunnelAnalysisForNormalPublicIp() {
        val driver = JvmFallbackBridgeDriver()
        val raw = driver.analyzeTunnelJson("""{"ip": "1.1.1.1", "timeout_sec": 4}""")
        val env = json.decodeFromString<BridgeEnvelope<TunnelResult>>(raw)
        assertTrue(env.success)
        val data = env.data!!
        assertFalse("Normal public IP 1.1.1.1 must not hardcode isTunnelDetected=true", data.isTunnelDetected)
        assertEquals("NONE", data.tunnelType)
        assertFalse(data.mssClampingDetected)
    }
}

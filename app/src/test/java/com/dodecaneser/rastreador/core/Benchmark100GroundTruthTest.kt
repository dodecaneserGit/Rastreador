package com.dodecaneser.rastreador.core

import com.dodecaneser.rastreador.core.model.BgpAsnResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 129-IP Ground-Truth Geolocation Benchmark & Go-CLI Parity Test for Rastreador Android.
 * Evaluates GoBridgeImpl(JvmFallbackBridgeDriver()) across 121 verified Unicast targets
 * spanning 33 countries + 8 tagged Anycast controls.
 */
class Benchmark100GroundTruthTest {

    data class GroundTruthTarget(
        val id: String,
        val name: String,
        val ip: String,
        val city: String,
        val country: String,
        val lat: Double,
        val lon: Double,
        val category: String,
        val isAnycast: Boolean
    )

    data class EvalRow(
        val target: GroundTruthTarget,
        val success: Boolean,
        val errorMsg: String = "",
        val result: BgpAsnResult? = null,
        val errorKm: Double = 0.0,
        val durationMs: Long = 0L
    )

    @Serializable
    private data class GoBaselineEntry(
        @SerialName("target") val target: GoBaselineTarget,
        @SerialName("success") val success: Boolean = false,
        @SerialName("got_lat") val gotLat: Double = 0.0,
        @SerialName("got_lon") val gotLon: Double = 0.0,
        @SerialName("got_city") val gotCity: String = "",
        @SerialName("got_anycast") val gotAnycast: Boolean = false,
        @SerialName("error_km") val errorKm: Double = 0.0
    )

    @Serializable
    private data class GoBaselineTarget(
        @SerialName("id") val id: String,
        @SerialName("ip") val ip: String,
        @SerialName("is_anycast") val isAnycast: Boolean = false
    )

    private val targets: List<GroundTruthTarget> = listOf(
        GroundTruthTarget("ES-UCM", "Universidad Complutense de Madrid", "147.96.2.159", "Madrid", "ES", 40.4491, -3.7267, "ES-Edu", false),
        GroundTruthTarget("ES-UPM", "Universidad Politecnica de Madrid", "138.100.200.6", "Madrid", "ES", 40.4468, -3.7278, "ES-Edu", false),
        GroundTruthTarget("ES-UAM", "Universidad Autonoma de Madrid", "150.244.214.237", "Madrid", "ES", 40.5453, -3.6939, "ES-Edu", false),
        GroundTruthTarget("ES-CSIC", "CSIC Madrid", "161.111.4.182", "Madrid", "ES", 40.4414, -3.6881, "ES-Edu", false),
        GroundTruthTarget("ES-UB", "Universitat de Barcelona", "161.116.110.164", "Barcelona", "ES", 41.3869, 2.1636, "ES-Edu", false),
        GroundTruthTarget("ES-UPC", "Universitat Politecnica de Catalunya", "147.83.0.1", "Barcelona", "ES", 41.3894, 2.1133, "ES-Edu", false),
        GroundTruthTarget("ES-UAB", "Universitat Autonoma de Barcelona", "158.109.121.133", "Bellaterra", "ES", 41.5008, 2.1078, "ES-Edu", false),
        GroundTruthTarget("ES-UPF", "Universitat Pompeu Fabra", "84.89.128.12", "Barcelona", "ES", 41.3892, 2.1897, "ES-Edu", false),
        GroundTruthTarget("ES-UV", "Universitat de Valencia", "147.156.200.249", "Valencia", "ES", 39.4789, -0.3422, "ES-Edu", false),
        GroundTruthTarget("ES-UPV", "Universitat Politecnica de Valencia", "158.42.248.88", "Valencia", "ES", 39.4811, -0.3408, "ES-Edu", false),
        GroundTruthTarget("ES-US", "Universidad de Sevilla", "193.147.175.38", "Sevilla", "ES", 37.3826, -5.9912, "ES-Edu", false),
        GroundTruthTarget("ES-UGR", "Universidad de Granada", "150.214.204.10", "Granada", "ES", 37.1856, -3.6008, "ES-Edu", false),
        GroundTruthTarget("ES-UMA", "Universidad de Malaga", "150.214.40.97", "Malaga", "ES", 36.7158, -4.4767, "ES-Edu", false),
        GroundTruthTarget("ES-UNIZAR", "Universidad de Zaragoza", "155.210.12.9", "Zaragoza", "ES", 41.6423, -0.8997, "ES-Edu", false),
        GroundTruthTarget("ES-EHU", "Universidad del Pais Vasco (EHU)", "158.227.0.65", "Leioa", "ES", 43.3312, -2.9686, "ES-Edu", false),
        GroundTruthTarget("ES-USC", "Universidade de Santiago de Compostela", "193.144.75.9", "Santiago de Compostela", "ES", 42.8758, -8.5542, "ES-Edu", false),
        GroundTruthTarget("ES-UNIOVI", "Universidad de Oviedo", "156.35.233.101", "Oviedo", "ES", 43.3619, -5.8475, "ES-Edu", false),
        GroundTruthTarget("ES-USAL", "Universidad de Salamanca", "212.128.131.17", "Salamanca", "ES", 40.9616, -5.6672, "ES-Edu", false),
        GroundTruthTarget("ES-UVA", "Universidad de Valladolid", "157.88.18.190", "Valladolid", "ES", 41.6528, -4.7214, "ES-Edu", false),
        GroundTruthTarget("ES-UM", "Universidad de Murcia", "155.54.1.10", "Murcia", "ES", 38.0197, -1.1708, "ES-Edu", false),
        GroundTruthTarget("ES-UA", "Universidad de Alicante", "193.145.235.30", "Alicante", "ES", 38.3847, -0.5131, "ES-Edu", false),
        GroundTruthTarget("ES-UIB", "Universitat de les Illes Balears", "130.206.33.1", "Palma", "ES", 39.6378, 2.6461, "ES-Edu", false),
        GroundTruthTarget("ES-UNICAN", "Universidad de Cantabria", "193.144.180.5", "Santander", "ES", 43.4719, -3.8006, "ES-Edu", false),
        GroundTruthTarget("ES-UNAV", "Universidad de Navarra", "159.237.3.20", "Pamplona", "ES", 42.8014, -1.6606, "ES-Edu", false),
        GroundTruthTarget("ES-UCO", "Universidad de Cordoba", "150.214.110.212", "Cordoba", "ES", 37.8844, -4.7794, "ES-Edu", false),
        GroundTruthTarget("ES-UNEX", "Universidad de Extremadura", "158.49.128.66", "Badajoz", "ES", 38.8836, -7.0075, "ES-Edu", false),
        GroundTruthTarget("ES-UDC", "Universidade da Coruna", "193.144.53.84", "A Coruna", "ES", 43.3328, -8.4106, "ES-Edu", false),
        GroundTruthTarget("ES-UVIGO", "Universidade de Vigo", "193.146.32.86", "Vigo", "ES", 42.1697, -8.6878, "ES-Edu", false),
        GroundTruthTarget("ES-UAL", "Universidad de Almeria", "193.147.117.17", "Almeria", "ES", 36.8294, -2.4044, "ES-Edu", false),
        GroundTruthTarget("ES-ESPANIX", "ESpanix Madrid IXP", "195.95.153.42", "Madrid", "ES", 40.4361, -3.6214, "ES-Infra", false),
        GroundTruthTarget("ES-ROA", "Real Instituto y Observatorio de la Armada", "150.214.94.5", "San Fernando", "ES", 36.4644, -6.2056, "ES-Infra", false),
        GroundTruthTarget("ES-IAC", "Instituto de Astrofisica de Canarias", "161.72.1.80", "La Laguna", "ES", 28.4744, -16.3081, "ES-Infra", false),
        GroundTruthTarget("ES-BSC", "Barcelona Supercomputing Center", "84.88.52.35", "Barcelona", "ES", 41.3894, 2.1161, "ES-Infra", false),
        GroundTruthTarget("ES-CIEMAT", "CIEMAT Madrid", "130.206.12.35", "Madrid", "ES", 40.4561, -3.7261, "ES-Infra", false),
        GroundTruthTarget("CH-CERN", "CERN Geneva", "137.138.16.5", "Geneva", "CH", 46.2330, 6.0557, "EU-Edu", false),
        GroundTruthTarget("CH-ETHZ", "ETH Zurich", "129.132.98.8", "Zurich", "CH", 47.3763, 8.5476, "EU-Edu", false),
        GroundTruthTarget("NL-RIPE", "RIPE NCC Amsterdam", "193.0.11.24", "Amsterdam", "NL", 52.3758, 4.9016, "EU-Infra", false),
        GroundTruthTarget("NL-TUDELFT", "TU Delft", "130.161.180.1", "Delft", "NL", 52.0020, 4.3736, "EU-Edu", false),
        GroundTruthTarget("NL-UTWENTE", "University of Twente", "130.89.149.20", "Enschede", "NL", 52.2392, 6.8564, "EU-Edu", false),
        GroundTruthTarget("GB-OXFORD", "University of Oxford", "129.67.1.190", "Oxford", "GB", 51.7548, -1.2544, "EU-Edu", false),
        GroundTruthTarget("GB-IMPERIAL", "Imperial College London", "155.198.142.80", "London", "GB", 51.4988, -0.1749, "EU-Edu", false),
        GroundTruthTarget("GB-EDINBURGH", "University of Edinburgh", "129.215.166.13", "Edinburgh", "GB", 55.9445, -3.1892, "EU-Edu", false),
        GroundTruthTarget("GB-MANCHESTER", "University of Manchester", "130.88.1.1", "Manchester", "GB", 53.4668, -2.2339, "EU-Edu", false),
        GroundTruthTarget("DE-TUM", "Technical University of Munich", "129.187.19.183", "Munich", "DE", 48.1497, 11.5679, "EU-Edu", false),
        GroundTruthTarget("DE-RWTH", "RWTH Aachen University", "134.130.4.9", "Aachen", "DE", 50.7783, 6.0604, "EU-Edu", false),
        GroundTruthTarget("DE-FAU", "FAU Erlangen-Nuremberg", "131.188.12.211", "Erlangen", "DE", 49.5983, 11.0044, "EU-Edu", false),
        GroundTruthTarget("DE-TUBERLIN", "Technical University of Berlin", "141.23.73.70", "Berlin", "DE", 52.5125, 13.3269, "EU-Edu", false),
        GroundTruthTarget("FR-SORBONNE", "Sorbonne Universite Paris", "134.157.0.129", "Paris", "FR", 48.8472, 2.3574, "EU-Edu", false),
        GroundTruthTarget("FR-INRIA", "INRIA Rocquencourt", "128.93.162.123", "Le Chesnay", "FR", 48.8364, 2.1047, "EU-Edu", false),
        GroundTruthTarget("FR-IRCAM", "IRCAM Paris", "129.102.1.40", "Paris", "FR", 48.8597, 2.3514, "EU-Edu", false),
        GroundTruthTarget("IT-POLIMI", "Politecnico di Milano", "131.175.187.72", "Milan", "IT", 45.4781, 9.2273, "EU-Edu", false),
        GroundTruthTarget("IT-UNIBO", "Universita di Bologna", "137.204.24.208", "Bologna", "IT", 44.4968, 11.3526, "EU-Edu", false),
        GroundTruthTarget("BE-KULEUVEN", "KU Leuven", "134.58.64.12", "Leuven", "BE", 50.8796, 4.7009, "EU-Edu", false),
        GroundTruthTarget("SE-KTH", "KTH Royal Institute of Technology", "130.237.72.246", "Stockholm", "SE", 59.3498, 18.0706, "EU-Edu", false),
        GroundTruthTarget("SE-SUNET", "SUNET / Lysator Linkoping", "130.236.254.253", "Linkoping", "SE", 58.3978, 15.5761, "EU-Edu", false),
        GroundTruthTarget("FI-HELSINKI", "University of Helsinki", "128.214.248.132", "Helsinki", "FI", 60.1695, 24.9499, "EU-Edu", false),
        GroundTruthTarget("AT-UNIVIE", "University of Vienna", "78.104.144.2", "Vienna", "AT", 48.2131, 16.3601, "EU-Edu", false),
        GroundTruthTarget("CZ-MUNI", "Masaryk University Brno", "147.251.4.33", "Brno", "CZ", 49.1991, 16.6054, "EU-Edu", false),
        GroundTruthTarget("PL-UW", "University of Warsaw", "193.0.94.133", "Warsaw", "PL", 52.2403, 21.0186, "EU-Edu", false),
        GroundTruthTarget("PT-UPORTO", "Universidade do Porto", "193.137.55.30", "Porto", "PT", 41.1469, -8.6158, "EU-Edu", false),
        GroundTruthTarget("PT-IST", "Instituto Superior Tecnico Lisboa", "193.136.128.1", "Lisbon", "PT", 38.7369, -9.1387, "EU-Edu", false),
        GroundTruthTarget("GR-NTUA", "National Technical University of Athens", "147.102.226.148", "Athens", "GR", 37.9781, 23.7836, "EU-Edu", false),
        GroundTruthTarget("DK-KU", "University of Copenhagen", "192.38.110.174", "Copenhagen", "DK", 55.6805, 12.5724, "EU-Edu", false),
        GroundTruthTarget("US-MIT", "MIT Cambridge", "18.0.72.3", "Cambridge", "US", 42.3601, -71.0942, "AM-Edu", false),
        GroundTruthTarget("US-HARVARD", "Harvard University", "128.103.200.35", "Cambridge", "US", 42.3770, -71.1167, "AM-Edu", false),
        GroundTruthTarget("US-STANFORD", "Stanford University", "171.64.7.115", "Stanford", "US", 37.4275, -122.1697, "AM-Edu", false),
        GroundTruthTarget("US-BERKELEY", "UC Berkeley", "128.32.136.3", "Berkeley", "US", 37.8719, -122.2585, "AM-Edu", false),
        GroundTruthTarget("US-CMU", "Carnegie Mellon University", "128.2.42.52", "Pittsburgh", "US", 40.4433, -79.9436, "AM-Edu", false),
        GroundTruthTarget("US-CORNELL", "Cornell University", "192.35.82.53", "Ithaca", "US", 42.4534, -76.4735, "AM-Edu", false),
        GroundTruthTarget("US-UMICH", "University of Michigan", "192.12.80.214", "Ann Arbor", "US", 42.2780, -83.7382, "AM-Edu", false),
        GroundTruthTarget("US-UIUC", "University of Illinois Urbana-Champaign", "130.126.2.100", "Urbana", "US", 40.1020, -88.2272, "AM-Edu", false),
        GroundTruthTarget("US-UTEXAS", "University of Texas at Austin", "128.83.185.40", "Austin", "US", 30.2849, -97.7341, "AM-Edu", false),
        GroundTruthTarget("US-GATECH", "Georgia Tech", "128.61.244.253", "Atlanta", "US", 33.7756, -84.3963, "AM-Edu", false),
        GroundTruthTarget("US-COLUMBIA", "Columbia University", "128.59.1.1", "New York", "US", 40.8075, -73.9626, "AM-Edu", false),
        GroundTruthTarget("US-UCLA", "UCLA Los Angeles", "192.35.225.7", "Los Angeles", "US", 34.0689, -118.4452, "AM-Edu", false),
        GroundTruthTarget("US-OSUOSL", "Oregon State University OSL", "140.211.166.134", "Corvallis", "US", 44.5646, -123.2620, "AM-Edu", false),
        GroundTruthTarget("US-UMD", "University of Maryland", "128.8.74.3", "College Park", "US", 38.9869, -76.9426, "AM-Edu", false),
        GroundTruthTarget("CA-UTORONTO", "University of Toronto", "128.100.100.129", "Toronto", "CA", 43.6629, -79.3957, "AM-Edu", false),
        GroundTruthTarget("CA-MCGILL", "McGill University", "132.206.44.69", "Montreal", "CA", 45.5048, -73.5772, "AM-Edu", false),
        GroundTruthTarget("CA-UBC", "University of British Columbia", "142.103.1.1", "Vancouver", "CA", 49.2606, -123.2460, "AM-Edu", false),
        GroundTruthTarget("MX-UNAM", "UNAM Mexico City", "132.248.108.221", "Mexico City", "MX", 19.3322, -99.1870, "AM-Edu", false),
        GroundTruthTarget("BR-USP", "Universidade de Sao Paulo", "200.144.235.134", "Sao Paulo", "BR", -23.5614, -46.7308, "AM-Edu", false),
        GroundTruthTarget("BR-UNICAMP", "UNICAMP Campinas", "143.106.2.2", "Campinas", "BR", -22.8184, -47.0647, "AM-Edu", false),
        GroundTruthTarget("CL-UCHILE", "Universidad de Chile", "200.89.70.3", "Santiago", "CL", -33.4443, -70.6509, "AM-Edu", false),
        GroundTruthTarget("JP-WIDE", "WIDE Project Tokyo", "203.178.139.57", "Tokyo", "JP", 35.6581, 139.7414, "AP-Infra", false),
        GroundTruthTarget("JP-JAIST", "JAIST Ishikawa", "150.65.7.130", "Nomi", "JP", 36.4444, 136.5928, "AP-Edu", false),
        GroundTruthTarget("KR-KAIST", "KAIST Daejeon", "210.117.237.2", "Daejeon", "KR", 36.3721, 127.3604, "AP-Edu", false),
        GroundTruthTarget("KR-SNU", "Seoul National University", "147.46.80.1", "Seoul", "KR", 37.4599, 126.9519, "AP-Edu", false),
        GroundTruthTarget("SG-NUS", "National University of Singapore", "137.132.123.4", "Singapore", "SG", 1.2966, 103.7764, "AP-Edu", false),
        GroundTruthTarget("HK-HKU", "University of Hong Kong", "147.8.2.3", "Hong Kong", "HK", 22.2830, 114.1371, "AP-Edu", false),
        GroundTruthTarget("TW-NTU", "National Taiwan University", "140.112.8.116", "Taipei", "TW", 25.0173, 121.5398, "AP-Edu", false),
        GroundTruthTarget("CN-TSINGHUA", "Tsinghua University", "166.111.8.30", "Beijing", "CN", 40.0000, 116.3267, "AP-Edu", false),
        GroundTruthTarget("CN-USTC", "USTC Hefei", "202.38.95.110", "Hefei", "CN", 31.8381, 117.2692, "AP-Edu", false),
        GroundTruthTarget("IN-IITB", "IIT Bombay", "103.21.125.129", "Mumbai", "IN", 19.1334, 72.9133, "AP-Edu", false),
        GroundTruthTarget("AU-UNIMELB", "University of Melbourne", "203.21.130.1", "Melbourne", "AU", -37.7983, 144.9610, "AP-Edu", false),
        GroundTruthTarget("AU-ANU", "Australian National University", "150.203.1.10", "Canberra", "AU", -35.2777, 149.1185, "AP-Edu", false),
        GroundTruthTarget("NZ-AUCKLAND", "University of Auckland", "130.216.190.29", "Auckland", "NZ", -36.8523, 174.7691, "AP-Edu", false),
        GroundTruthTarget("IL-TECHNION", "Technion Haifa", "132.68.1.9", "Haifa", "IL", 32.7775, 35.0217, "MEA-Edu", false),
        GroundTruthTarget("ZA-UCT", "University of Cape Town", "137.158.159.192", "Cape Town", "ZA", -33.9577, 18.4612, "MEA-Edu", false),
        GroundTruthTarget("ES-ULL", "Universidad de La Laguna", "193.145.100.5", "San Cristobal de La Laguna", "ES", 28.4818, -16.3198, "ES-Edu", false),
        GroundTruthTarget("ES-ULPGC", "Universidad de Las Palmas de Gran Canaria", "193.145.138.146", "Las Palmas de Gran Canaria", "ES", 28.0725, -15.4519, "ES-Edu", false),
        GroundTruthTarget("ES-UJI", "Universitat Jaume I", "150.128.98.233", "Castellon de la Plana", "ES", 39.9942, -0.0689, "ES-Edu", false),
        GroundTruthTarget("CH-EPFL", "EPFL Lausanne", "128.178.211.3", "Lausanne", "CH", 46.5191, 6.5668, "EU-Edu", false),
        GroundTruthTarget("GB-CAMBRIDGE", "University of Cambridge", "128.232.0.19", "Cambridge", "GB", 52.2053, 0.1218, "EU-Edu", false),
        GroundTruthTarget("DE-KIT", "Karlsruhe Institute of Technology", "129.13.186.65", "Karlsruhe", "DE", 49.0119, 8.4170, "EU-Edu", false),
        GroundTruthTarget("IT-GARR-BA", "Consortium GARR Mirror Bari", "90.147.160.70", "Bari", "IT", 41.1171, 16.8719, "EU-Infra", false),
        GroundTruthTarget("NO-UIO", "University of Oslo", "129.240.118.130", "Oslo", "NO", 59.9399, 10.7219, "EU-Edu", false),
        GroundTruthTarget("NL-UVA", "University of Amsterdam", "146.50.97.211", "Amsterdam", "NL", 52.3558, 4.9553, "EU-Edu", false),
        GroundTruthTarget("US-UWASH", "University of Washington", "128.208.1.193", "Seattle", "US", 47.6553, -122.3035, "AM-Edu", false),
        GroundTruthTarget("US-PRINCETON", "Princeton University", "128.112.136.67", "Princeton", "US", 40.3431, -74.6551, "AM-Edu", false),
        GroundTruthTarget("US-CALTECH", "Caltech Pasadena", "131.215.242.9", "Pasadena", "US", 34.1377, -118.1253, "AM-Edu", false),
        GroundTruthTarget("AU-APNIC", "APNIC Brisbane", "203.119.102.40", "Brisbane", "AU", -27.4792, 153.0156, "AP-Infra", false),
        GroundTruthTarget("DE-HETZNER-FSN", "Hetzner Online Falkenstein", "78.46.170.2", "Falkenstein", "DE", 50.4779, 12.3713, "EU-DC", false),
        GroundTruthTarget("DE-HETZNER-NBG", "Hetzner Online Nuremberg", "78.47.119.196", "Nuremberg", "DE", 49.4521, 11.0767, "EU-DC", false),
        GroundTruthTarget("FI-HETZNER-HEL", "Hetzner Online Helsinki", "95.217.255.81", "Helsinki", "FI", 60.1699, 24.9384, "EU-DC", false),
        GroundTruthTarget("FR-OVH-RBX", "OVHcloud Roubaix", "141.95.207.211", "Roubaix", "FR", 50.6927, 3.1778, "EU-DC", false),
        GroundTruthTarget("DE-LEASEWEB-FRA", "Leaseweb Frankfurt", "37.58.58.140", "Frankfurt", "DE", 50.1109, 8.6821, "EU-DC", false),
        GroundTruthTarget("NL-LEASEWEB-AMS", "Leaseweb Amsterdam", "5.79.108.33", "Amsterdam", "NL", 52.3676, 4.9041, "EU-DC", false),
        GroundTruthTarget("ES-TELEFONICA-DNS", "Telefonica Espana RIMA Madrid", "80.58.61.250", "Madrid", "ES", 40.4168, -3.7038, "ES-ISP", false),
        GroundTruthTarget("ES-TELEFONICA-DNS2", "Telefonica Espana RIMA", "80.58.61.254", "Madrid", "ES", 40.4168, -3.7038, "ES-ISP", false),
        GroundTruthTarget("ES-REDIRIS", "RedIRIS Madrid (FTP)", "130.206.1.5", "Madrid", "ES", 40.4401, -3.6889, "ES-Edu", false),
        GroundTruthTarget("ANY-CLOUDFLARE-1", "Cloudflare DNS 1.1.1.1", "1.1.1.1", "Anycast", "US", 0.0000, 0.0000, "Anycast", true),
        GroundTruthTarget("ANY-GOOGLE-8", "Google Public DNS 8.8.8.8", "8.8.8.8", "Anycast", "US", 0.0000, 0.0000, "Anycast", true),
        GroundTruthTarget("ANY-QUAD9", "Quad9 DNS 9.9.9.9", "9.9.9.9", "Anycast", "CH", 0.0000, 0.0000, "Anycast", true),
        GroundTruthTarget("ANY-OPENDNS", "Cisco OpenDNS 208.67.222.222", "208.67.222.222", "Anycast", "US", 0.0000, 0.0000, "Anycast", true),
        GroundTruthTarget("ANY-ROOT-A", "A-Root DNS Server", "198.41.0.4", "Anycast", "US", 0.0000, 0.0000, "Anycast", true),
        GroundTruthTarget("ANY-ROOT-K", "K-Root DNS Server (RIPE)", "193.0.14.129", "Anycast", "NL", 0.0000, 0.0000, "Anycast", true),
        GroundTruthTarget("ANY-ROOT-L", "L-Root DNS Server (ICANN)", "199.7.83.42", "Anycast", "US", 0.0000, 0.0000, "Anycast", true),
        GroundTruthTarget("ANY-CLOUDFLARE-2", "Cloudflare DNS 1.0.0.1", "1.0.0.1", "Anycast", "US", 0.0000, 0.0000, "Anycast", true)
    )

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dp = Math.toRadians(lat2 - lat1)
        val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2.0 * r * asin(sqrt(a))
    }

    private fun percentile(sorted: List<Double>, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        if (sorted.size == 1) return sorted[0]
        val idx = (p / 100.0) * (sorted.size - 1)
        val lo = floor(idx).toInt()
        val hi = ceil(idx).toInt()
        if (lo == hi) return sorted[lo]
        val frac = idx - lo
        return sorted[lo] * (1.0 - frac) + sorted[hi] * frac
    }

    @Test
    fun benchmark100PlusGroundTruthIpsAndGoParity() = runBlocking {
        assertTrue("Dataset must contain at least 100 targets", targets.size >= 100)

        val bridge = GoBridgeImpl(JvmFallbackBridgeDriver())
        val sem = Semaphore(4)
        val startAll = System.currentTimeMillis()

        val rows = targets.mapIndexed { idx, target ->
            async(Dispatchers.IO) {
                delay(idx * 120L)
                sem.withPermit {
                    val t0 = System.currentTimeMillis()
                    val res = bridge.queryBgpAsn(target.ip, timeoutSec = 12)
                    val dur = System.currentTimeMillis() - t0
                    res.fold(
                        onSuccess = { info ->
                            val hasCoords = info.latitude != 0.0 || info.longitude != 0.0
                            val errKm = if (hasCoords && !target.isAnycast) {
                                haversineKm(target.lat, target.lon, info.latitude, info.longitude)
                            } else 0.0
                            EvalRow(
                                target = target,
                                success = hasCoords,
                                errorMsg = if (hasCoords) "" else "zero coordinates (0,0)",
                                result = info,
                                errorKm = errKm,
                                durationMs = dur
                            )
                        },
                        onFailure = { ex ->
                            EvalRow(
                                target = target,
                                success = false,
                                errorMsg = ex.message ?: ex.javaClass.simpleName,
                                durationMs = dur
                            )
                        }
                    )
                }
            }
        }.awaitAll()

        val total = rows.size
        val totalSuccess = rows.count { it.success }
        val unicastAll = rows.filter { !it.target.isAnycast }
        val unicastOk = unicastAll.filter { it.success }
        val anycastAll = rows.filter { it.target.isAnycast }
        val anycastDetected = anycastAll.count { it.result?.isAnycast == true }

        val errs = unicastOk.map { it.errorKm }.sorted()
        val meanErr = if (errs.isNotEmpty()) errs.average() else 0.0
        val medErr = percentile(errs, 50.0)
        val p75Err = percentile(errs, 75.0)
        val p90Err = percentile(errs, 90.0)
        val p95Err = percentile(errs, 95.0)
        val le5 = unicastOk.count { it.errorKm <= 5.0 }
        val le25 = unicastOk.count { it.errorKm <= 25.0 }
        val le50 = unicastOk.count { it.errorKm <= 50.0 }
        val le100 = unicastOk.count { it.errorKm <= 100.0 }
        val succRate = 100.0 * totalSuccess / total
        val uDenom = max(1, unicastOk.size).toDouble()
        val pct50 = 100.0 * le50 / uDenom
        val anycastRate = 100.0 * anycastDetected / max(1, anycastAll.size)
        val elapsedSec = (System.currentTimeMillis() - startAll) / 1000.0

        println("========================================================================")
        println("  RASTREADOR ANDROID BENCHMARK 100+ GROUND-TRUTH IP VERIFICATION")
        println("========================================================================")
        println("  Total Tested:      $total (${unicastAll.size} Unicast + ${anycastAll.size} Anycast controls)")
        println("  Success Rate:      $totalSuccess / $total (${"%.1f".format(succRate)}%)")
        println("  Unicast Valid:     ${unicastOk.size} / ${unicastAll.size}")
        println("  Median Error:      ${"%.2f".format(medErr)} km")
        println("  Mean Error:        ${"%.2f".format(meanErr)} km")
        println("  P75 Error:         ${"%.2f".format(p75Err)} km")
        println("  P90 Error:         ${"%.2f".format(p90Err)} km")
        println("  P95 Error:         ${"%.2f".format(p95Err)} km")
        println("  <= 5 km:           $le5 / ${unicastOk.size} (${"%.1f".format(100.0 * le5 / uDenom)}%)")
        println("  <= 25 km:          $le25 / ${unicastOk.size} (${"%.1f".format(100.0 * le25 / uDenom)}%)")
        println("  <= 50 km:          $le50 / ${unicastOk.size} (${"%.1f".format(pct50)}%)")
        println("  <= 100 km:         $le100 / ${unicastOk.size} (${"%.1f".format(100.0 * le100 / uDenom)}%)")
        println("  Anycast Detected:  $anycastDetected / ${anycastAll.size} (${"%.1f".format(anycastRate)}%)")
        println("  Elapsed Time:      ${"%.1f".format(elapsedSec)}s")

        println("\n------------------------ WORST 10 UNICAST OUTLIERS ---------------------")
        unicastOk.sortedByDescending { it.errorKm }.take(10).forEachIndexed { i, r ->
            val info = r.result
            println(
                "  %2d. %-16s | %-15s | GT=%-14s (%s) -> Got=%-14s (%s) | Err=%7.1f km | Prec=±%.1fkm | Fac=%s".format(
                    i + 1, r.target.id, r.target.ip, r.target.city, r.target.country,
                    info?.city ?: "", info?.country ?: "", r.errorKm, info?.precisionKm ?: 0.0, info?.facility ?: ""
                )
            )
        }

        // Optional Go-vs-Android parity comparison when Go baseline JSON is available
        val baselinePath = System.getProperty("rastreador.go.baseline")
            ?: "/Volumes/SSD/Proyectos/Rastreador/data/benchmark100_go_results.json"
        val baselineFile = File(baselinePath)
        if (baselineFile.exists()) {
            val json = Json { ignoreUnknownKeys = true }
            val goList = json.decodeFromString<List<GoBaselineEntry>>(baselineFile.readText())
            val goByIp = goList.associateBy { it.target.ip }
            val divergences = mutableListOf<Double>()
            var anycastMatches = 0
            var anycastCompared = 0
            val bigDiffs = mutableListOf<Pair<EvalRow, Double>>()

            for (r in rows) {
                val go = goByIp[r.target.ip] ?: continue
                if (r.target.isAnycast) {
                    anycastCompared++
                    if ((r.result?.isAnycast == true) == go.gotAnycast) anycastMatches++
                } else if (r.success && go.success && r.result != null) {
                    val dKm = haversineKm(r.result.latitude, r.result.longitude, go.gotLat, go.gotLon)
                    divergences.add(dKm)
                    if (dKm > 25.0) bigDiffs.add(r to dKm)
                }
            }
            divergences.sort()
            val medDiv = percentile(divergences, 50.0)
            val p90Div = percentile(divergences, 90.0)
            println("\n---------------------- GO CLI vs ANDROID PARITY ------------------------")
            println("  Compared Unicast:  ${divergences.size}")
            println("  Median Divergence: ${"%.2f".format(medDiv)} km")
            println("  P90 Divergence:    ${"%.2f".format(p90Div)} km")
            println("  Anycast Agreement: $anycastMatches / $anycastCompared")
            if (bigDiffs.isNotEmpty()) {
                println("  Divergences > 25 km (top 10):")
                bigDiffs.sortedByDescending { it.second }.take(10).forEach { (r, d) ->
                    val go = goByIp[r.target.ip]!!
                    println("    %-16s | %-15s | Android=%-12s vs Go=%-12s | Diff=%.1f km".format(
                        r.target.id, r.target.ip, r.result?.city ?: "", go.gotCity, d
                    ))
                }
            }
            assertTrue("Go-vs-Android median divergence should be <= 25 km, was $medDiv km", medDiv <= 25.0)
        } else {
            println("\n[INFO] Go baseline JSON not found at $baselinePath; skipping Go-vs-Android parity diff.")
        }

        assertTrue("Success rate must be >= 95%, was ${"%.1f".format(succRate)}%", succRate >= 95.0)
        assertTrue("Unicast median error must be <= 25 km, was ${"%.2f".format(medErr)} km", medErr <= 25.0)
        assertTrue("Unicast <= 50 km rate must be >= 75%, was ${"%.1f".format(pct50)}%", pct50 >= 75.0)
        assertTrue("Anycast detection must be >= 75%, was $anycastDetected/${anycastAll.size}", anycastRate >= 75.0)
    }
}

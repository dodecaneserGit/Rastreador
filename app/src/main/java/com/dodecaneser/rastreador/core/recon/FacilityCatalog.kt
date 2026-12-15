package com.dodecaneser.rastreador.core.recon

import java.text.Normalizer

data class FacilityRecord(
    val id: String,
    val name: String,
    val type: String, // "university", "research_lab", "datacenter", "ixp", "government"
    val city: String,
    val postalCode: String = "",
    val country: String,
    val countryCode: String,
    val lat: Double,
    val lon: Double,
    val precisionKm: Double,
    val domainRules: List<String> = emptyList(),   // Exact/suffix domain tokens (e.g. "ucm.es", "mit.edu")
    val orgRules: List<String> = emptyList(),      // Specific organization names (word-bounded)
    val siteTokens: List<String> = emptyList(),    // Specific DC site tokens or city+provider qualifiers
    val asns: List<Int> = emptyList()
)

data class FacilityMatchResult(
    val facility: FacilityRecord,
    val domainVerified: Boolean,
    val matchedBy: String
)

data class CentralOfficeRecord(
    val id: String,
    val isp: String,
    val name: String,
    val district: String,
    val city: String,
    val province: String,
    val countryCode: String,
    val lat: Double,
    val lon: Double,
    val precisionKm: Double,
    val cidrs: List<String>
)

data class PostalCentroidResult(
    val lat: Double,
    val lon: Double,
    val precisionKm: Double
)

/**
 * Ground-truth catalog of academic campuses, research labs, IXPs, datacenters,
 * Spanish telecom central offices (RIMA/FTTH), and Spanish postal centroids.
 *
 * All coordinate bugs fixed (ES-UPV: 39.4811, US-STANFORD: 37.4300).
 * Strict matching prevents multi-region datacenter and shared-NREN false positives.
 */
object FacilityCatalog {

    // Shared National Research & Education Networks (NEVER match solely on ASN + city!)
    private val SHARED_NREN_ASNS: Set<Int> = setOf(
        766,  // RedIRIS (ES)
        1307, // CESCA / Anella Científica (ES)
        786,  // JANET (GB)
        680,  // DFN (DE)
        568,  // LRZ / Munich scientific network (DE)
        2200, // RENATER (FR)
        1103, // SURFnet (NL)
        559,  // SWITCH (CH)
        2500, // WIDE (JP)
        2907, // SINET (JP)
        2611, // BELNET (BE)
        1653, // SUNET (SE)
        7575  // AARNet (AU)
    )

    val KNOWN_FACILITIES: List<FacilityRecord> = listOf(
        // ==================== UNIVERSIDADES Y CENTROS DE INVESTIGACIÓN ESPAÑOLES ====================
        FacilityRecord(
            id = "ES-USAL", name = "Universidad de Salamanca (Campus Canalejas/Unamuno)", type = "university",
            city = "Salamanca", postalCode = "37007", country = "España", countryCode = "ES",
            lat = 40.9616, lon = -5.6698, precisionKm = 0.45,
            domainRules = listOf("usal.es"),
            orgRules = listOf("universidad de salamanca"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UCM", name = "Universidad Complutense de Madrid (Ciudad Universitaria)", type = "university",
            city = "Madrid", postalCode = "28040", country = "España", countryCode = "ES",
            lat = 40.4489, lon = -3.7297, precisionKm = 0.50,
            domainRules = listOf("ucm.es"),
            orgRules = listOf("universidad complutense"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UPM", name = "Universidad Politécnica de Madrid (Campus Moncloa)", type = "university",
            city = "Madrid", postalCode = "28040", country = "España", countryCode = "ES",
            lat = 40.4497, lon = -3.7275, precisionKm = 0.40,
            domainRules = listOf("upm.es"),
            orgRules = listOf("universidad politecnica de madrid"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UAM", name = "Universidad Autónoma de Madrid (Campus Cantoblanco)", type = "university",
            city = "Madrid", postalCode = "28049", country = "España", countryCode = "ES",
            lat = 40.5466, lon = -3.6934, precisionKm = 0.55,
            domainRules = listOf("uam.es"),
            orgRules = listOf("universidad autonoma de madrid"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UC3M", name = "Universidad Carlos III de Madrid (Campus Getafe/Leganés)", type = "university",
            city = "Getafe", postalCode = "28903", country = "España", countryCode = "ES",
            lat = 40.3039, lon = -3.7288, precisionKm = 0.45,
            domainRules = listOf("uc3m.es"),
            orgRules = listOf("universidad carlos iii", "carlos iii de madrid"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UAH", name = "Universidad de Alcalá (Colegio de San Ildefonso)", type = "university",
            city = "Alcalá de Henares", postalCode = "28801", country = "España", countryCode = "ES",
            lat = 40.4833, lon = -3.3636, precisionKm = 0.40,
            domainRules = listOf("uah.es"),
            orgRules = listOf("universidad de alcala"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UPC", name = "Universitat Politècnica de Catalunya (Campus Nord)", type = "university",
            city = "Barcelona", postalCode = "08034", country = "España", countryCode = "ES",
            lat = 41.3892, lon = 2.1134, precisionKm = 0.40,
            domainRules = listOf("upc.edu", "upc.es"),
            orgRules = listOf("universitat politecnica de catalunya", "universidad politecnica de cataluna"),
            asns = listOf(766, 1307)
        ),
        FacilityRecord(
            id = "ES-UB", name = "Universitat de Barcelona (Edifici Històric)", type = "university",
            city = "Barcelona", postalCode = "08007", country = "España", countryCode = "ES",
            lat = 41.3870, lon = 2.1649, precisionKm = 0.35,
            domainRules = listOf("ub.edu"),
            orgRules = listOf("universitat de barcelona", "universidad de barcelona"),
            asns = listOf(766, 1307)
        ),
        FacilityRecord(
            id = "ES-UAB", name = "Universitat Autònoma de Barcelona (Campus Bellaterra)", type = "university",
            city = "Cerdanyola del Vallès", postalCode = "08193", country = "España", countryCode = "ES",
            lat = 41.5005, lon = 2.1090, precisionKm = 0.50,
            domainRules = listOf("uab.cat", "uab.es"),
            orgRules = listOf("autonoma de barcelona"),
            asns = listOf(766, 1307)
        ),
        FacilityRecord(
            id = "ES-UPF", name = "Universitat Pompeu Fabra (Campus Ciutadella/Poblenou)", type = "university",
            city = "Barcelona", postalCode = "08005", country = "España", countryCode = "ES",
            lat = 41.3895, lon = 2.1932, precisionKm = 0.35,
            domainRules = listOf("upf.edu"),
            orgRules = listOf("pompeu fabra"),
            asns = listOf(766, 1307)
        ),
        FacilityRecord(
            id = "ES-UPV", name = "Universitat Politècnica de València (Campus de Vera)", type = "university",
            city = "Valencia", postalCode = "46022", country = "España", countryCode = "ES",
            lat = 39.4811, lon = -0.3429, precisionKm = 0.45, // FIXED from 49.4811!
            domainRules = listOf("upv.es"),
            orgRules = listOf("politecnica de valencia"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UV", name = "Universitat de València (Campus Blasco Ibáñez)", type = "university",
            city = "Valencia", postalCode = "46010", country = "España", countryCode = "ES",
            lat = 39.4795, lon = -0.3582, precisionKm = 0.40,
            domainRules = listOf("uv.es"),
            orgRules = listOf("universitat de valencia", "universidad de valencia"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-US", name = "Universidad de Sevilla (Rectorado Fábrica de Tabacos)", type = "university",
            city = "Sevilla", postalCode = "41004", country = "España", countryCode = "ES",
            lat = 37.3804, lon = -5.9912, precisionKm = 0.40,
            domainRules = listOf("us.es"),
            orgRules = listOf("universidad de sevilla"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UPO", name = "Universidad Pablo de Olavide", type = "university",
            city = "Sevilla", postalCode = "41013", country = "España", countryCode = "ES",
            lat = 37.3541, lon = -5.9372, precisionKm = 0.50,
            domainRules = listOf("upo.es"),
            orgRules = listOf("pablo de olavide"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UGR", name = "Universidad de Granada (Hospital Real)", type = "university",
            city = "Granada", postalCode = "18071", country = "España", countryCode = "ES",
            lat = 37.1852, lon = -3.6006, precisionKm = 0.40,
            domainRules = listOf("ugr.es"),
            orgRules = listOf("universidad de granada"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UNIZAR", name = "Universidad de Zaragoza (Campus San Francisco)", type = "university",
            city = "Zaragoza", postalCode = "50009", country = "España", countryCode = "ES",
            lat = 41.6425, lon = -0.9015, precisionKm = 0.45,
            domainRules = listOf("unizar.es"),
            orgRules = listOf("universidad de zaragoza"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UNIOVI", name = "Universidad de Oviedo (Edificio Histórico)", type = "university",
            city = "Oviedo", postalCode = "33003", country = "España", countryCode = "ES",
            lat = 43.3619, lon = -5.8494, precisionKm = 0.40,
            domainRules = listOf("uniovi.es"),
            orgRules = listOf("universidad de oviedo"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-USC", name = "Universidad de Santiago de Compostela (Colexio de San Xerome)", type = "university",
            city = "Santiago de Compostela", postalCode = "15782", country = "España", countryCode = "ES",
            lat = 42.8790, lon = -8.5448, precisionKm = 0.45,
            domainRules = listOf("usc.es", "usc.gal"),
            orgRules = listOf("santiago de compostela"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UDC", name = "Universidade da Coruña (Campus de Elviña)", type = "university",
            city = "A Coruña", postalCode = "15071", country = "España", countryCode = "ES",
            lat = 43.3328, lon = -8.4106, precisionKm = 0.45,
            domainRules = listOf("udc.es"),
            orgRules = listOf("universidade da coruna", "universidad de a coruna"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UVIGO", name = "Universidade de Vigo (Campus As Lagoas)", type = "university",
            city = "Vigo", postalCode = "36310", country = "España", countryCode = "ES",
            lat = 42.1698, lon = -8.6853, precisionKm = 0.50,
            domainRules = listOf("uvigo.es"),
            orgRules = listOf("universidade de vigo", "universidad de vigo"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-EHU", name = "Universidad del País Vasco / Euskal Herriko Unibertsitatea", type = "university",
            city = "Leioa/Bilbao", postalCode = "48940", country = "España", countryCode = "ES",
            lat = 43.3308, lon = -2.9692, precisionKm = 0.50,
            domainRules = listOf("ehu.eus", "ehu.es"),
            orgRules = listOf("euskal herriko", "universidad del pais vasco"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UVA", name = "Universidad de Valladolid (Palacio de Santa Cruz)", type = "university",
            city = "Valladolid", postalCode = "47002", country = "España", countryCode = "ES",
            lat = 41.6517, lon = -4.7212, precisionKm = 0.40,
            domainRules = listOf("uva.es"),
            orgRules = listOf("universidad de valladolid"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UMA", name = "Universidad de Málaga (Campus de Teatinos)", type = "university",
            city = "Málaga", postalCode = "29071", country = "España", countryCode = "ES",
            lat = 36.7166, lon = -4.4786, precisionKm = 0.50,
            domainRules = listOf("uma.es"),
            orgRules = listOf("universidad de malaga"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UM", name = "Universidad de Murcia (Campus de Espinardo)", type = "university",
            city = "Murcia", postalCode = "30100", country = "España", countryCode = "ES",
            lat = 38.0195, lon = -1.1712, precisionKm = 0.50,
            domainRules = listOf("um.es"),
            orgRules = listOf("universidad de murcia"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UA", name = "Universidad de Alicante (Campus San Vicente)", type = "university",
            city = "San Vicente del Raspeig", postalCode = "03690", country = "España", countryCode = "ES",
            lat = 38.3847, lon = -0.5133, precisionKm = 0.50,
            domainRules = listOf("ua.es"),
            orgRules = listOf("universidad de alicante"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UCO", name = "Universidad de Córdoba (Campus de Rabanales)", type = "university",
            city = "Córdoba", postalCode = "14071", country = "España", countryCode = "ES",
            lat = 37.9157, lon = -4.7231, precisionKm = 0.50,
            domainRules = listOf("uco.es"),
            orgRules = listOf("universidad de cordoba"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UCA", name = "Universidad de Cádiz (Rectorado Calle Ancha)", type = "university",
            city = "Cádiz", postalCode = "11001", country = "España", countryCode = "ES",
            lat = 36.5336, lon = -6.2974, precisionKm = 0.40,
            domainRules = listOf("uca.es"),
            orgRules = listOf("universidad de cadiz"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-UNICAN", name = "Universidad de Cantabria (Campus Las Llamas)", type = "university",
            city = "Santander", postalCode = "39005", country = "España", countryCode = "ES",
            lat = 43.4797, lon = -3.8016, precisionKm = 0.45,
            domainRules = listOf("unican.es"),
            orgRules = listOf("universidad de cantabria"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-ULL", name = "Universidad de La Laguna (Campus Central)", type = "university",
            city = "San Cristóbal de La Laguna", postalCode = "38200", country = "España", countryCode = "ES",
            lat = 28.4815, lon = -16.3175, precisionKm = 0.45,
            domainRules = listOf("ull.es"),
            orgRules = listOf("universidad de la laguna"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-ULPGC", name = "Universidad de Las Palmas de Gran Canaria (Campus Tafira)", type = "university",
            city = "Las Palmas de Gran Canaria", postalCode = "35017", country = "España", countryCode = "ES",
            lat = 28.0722, lon = -15.4525, precisionKm = 0.50,
            domainRules = listOf("ulpgc.es"),
            orgRules = listOf("las palmas de gran canaria"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-CSIC", name = "CSIC - Consejo Superior de Investigaciones Científicas", type = "research_lab",
            city = "Madrid", postalCode = "28006", country = "España", countryCode = "ES",
            lat = 40.4407, lon = -3.6874, precisionKm = 0.30,
            domainRules = listOf("csic.es"),
            orgRules = listOf("consejo superior de investigaciones"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-CIEMAT", name = "CIEMAT Centro de Investigaciones Energéticas", type = "research_lab",
            city = "Madrid", postalCode = "28040", country = "España", countryCode = "ES",
            lat = 40.4568, lon = -3.7328, precisionKm = 0.35,
            domainRules = listOf("ciemat.es"),
            orgRules = listOf("ciemat"),
            asns = listOf(766)
        ),
        FacilityRecord(
            id = "ES-BSC", name = "Barcelona Supercomputing Center (Torre Girona)", type = "research_lab",
            city = "Barcelona", postalCode = "08034", country = "España", countryCode = "ES",
            lat = 41.3891, lon = 2.1158, precisionKm = 0.25,
            domainRules = listOf("bsc.es"),
            orgRules = listOf("barcelona supercomputing"),
            asns = listOf(766, 1307)
        ),
        FacilityRecord(
            id = "ES-IAC", name = "Instituto de Astrofísica de Canarias (Sede Central)", type = "research_lab",
            city = "La Laguna", postalCode = "38205", country = "España", countryCode = "ES",
            lat = 28.4731, lon = -16.3094, precisionKm = 0.30,
            domainRules = listOf("iac.es"),
            orgRules = listOf("instituto de astrofisica de canarias"),
            asns = listOf(766)
        ),

        // ==================== INSTITUTOS Y UNIVERSIDADES DE EUROPA Y ASIA ====================
        FacilityRecord(
            id = "CH-CERN", name = "CERN - European Organization for Nuclear Research", type = "research_lab",
            city = "Meyrin / Geneva", postalCode = "1211", country = "Switzerland", countryCode = "CH",
            lat = 46.2330, lon = 6.0557, precisionKm = 0.40,
            domainRules = listOf("cern.ch"),
            orgRules = listOf("european organization for nuclear research"),
            asns = listOf(513)
        ),
        FacilityRecord(
            id = "CH-ETHZ", name = "ETH Zürich - Eidgenössische Technische Hochschule", type = "university",
            city = "Zürich", postalCode = "8092", country = "Switzerland", countryCode = "CH",
            lat = 47.3763, lon = 8.5481, precisionKm = 0.35,
            domainRules = listOf("ethz.ch"),
            orgRules = listOf("eth zurich", "eidgenossische technische hochschule"),
            asns = listOf(559)
        ),
        FacilityRecord(
            id = "CH-EPFL", name = "EPFL - École Polytechnique Fédérale de Lausanne", type = "university",
            city = "Lausanne", postalCode = "1015", country = "Switzerland", countryCode = "CH",
            lat = 46.5191, lon = 6.5668, precisionKm = 0.40,
            domainRules = listOf("epfl.ch"),
            orgRules = listOf("ecole polytechnique federale de lausanne"),
            asns = listOf(559)
        ),
        FacilityRecord(
            id = "GB-OXFORD", name = "University of Oxford (Wellington Square / IT Services)", type = "university",
            city = "Oxford", postalCode = "OX1 2JD", country = "United Kingdom", countryCode = "GB",
            lat = 51.7589, lon = -1.2587, precisionKm = 0.40,
            domainRules = listOf("ox.ac.uk", "oxford.ac.uk"),
            orgRules = listOf("university of oxford"),
            asns = listOf(786)
        ),
        FacilityRecord(
            id = "GB-CAMBRIDGE", name = "University of Cambridge (The Old Schools / IT)", type = "university",
            city = "Cambridge", postalCode = "CB2 1TN", country = "United Kingdom", countryCode = "GB",
            lat = 52.2053, lon = 0.1166, precisionKm = 0.40,
            domainRules = listOf("cam.ac.uk"),
            orgRules = listOf("university of cambridge"),
            asns = listOf(786)
        ),
        FacilityRecord(
            id = "GB-IMPERIAL", name = "Imperial College London (South Kensington Campus)", type = "university",
            city = "London", postalCode = "SW7 2AZ", country = "United Kingdom", countryCode = "GB",
            lat = 51.4988, lon = -0.1749, precisionKm = 0.30,
            domainRules = listOf("imperial.ac.uk"),
            orgRules = listOf("imperial college london", "imperial college"),
            asns = listOf(786)
        ),
        FacilityRecord(
            id = "GB-UCL", name = "University College London (Bloomsbury Campus)", type = "university",
            city = "London", postalCode = "WC1E 6BT", country = "United Kingdom", countryCode = "GB",
            lat = 51.5246, lon = -0.1340, precisionKm = 0.30,
            domainRules = listOf("ucl.ac.uk"),
            orgRules = listOf("university college london"),
            asns = listOf(786)
        ),
        FacilityRecord(
            id = "DE-TUM", name = "Technical University of Munich (TUM Main Campus)", type = "university",
            city = "Munich", postalCode = "80333", country = "Germany", countryCode = "DE",
            lat = 48.1497, lon = 11.5681, precisionKm = 0.40,
            domainRules = listOf("tum.de", "tu-muenchen.de"),
            orgRules = listOf("technische universitaet muenchen", "technical university of munich"),
            asns = listOf(568)
        ),
        FacilityRecord(
            id = "DE-LMU", name = "LMU Ludwig-Maximilians-Universität München", type = "university",
            city = "Munich", postalCode = "80539", country = "Germany", countryCode = "DE",
            lat = 48.1508, lon = 11.5802, precisionKm = 0.40,
            domainRules = listOf("uni-muenchen.de", "lmu.de"),
            orgRules = listOf("ludwig-maximilians"),
            asns = listOf(568)
        ),
        FacilityRecord(
            id = "DE-MPI-INF", name = "Max Planck Institute for Informatics", type = "research_lab",
            city = "Saarbrücken", postalCode = "66123", country = "Germany", countryCode = "DE",
            lat = 49.2580, lon = 7.0435, precisionKm = 0.30,
            domainRules = listOf("mpi-inf.mpg.de"),
            orgRules = listOf("max planck institute for informatics"),
            asns = listOf(680)
        ),
        FacilityRecord(
            id = "FR-SORBONNE", name = "Sorbonne Université (Campus Pierre et Marie Curie)", type = "university",
            city = "Paris", postalCode = "75005", country = "France", countryCode = "FR",
            lat = 48.8471, lon = 2.3574, precisionKm = 0.35,
            domainRules = listOf("sorbonne-universite.fr", "upmc.fr"),
            orgRules = listOf("sorbonne universite"),
            asns = listOf(2200)
        ),
        FacilityRecord(
            id = "FR-POLYTECH", name = "Institut Polytechnique de Paris (École Polytechnique)", type = "university",
            city = "Palaiseau", postalCode = "91120", country = "France", countryCode = "FR",
            lat = 48.7130, lon = 2.2084, precisionKm = 0.45,
            domainRules = listOf("polytechnique.fr", "polytechnique.edu"),
            orgRules = listOf("ecole polytechnique"),
            asns = listOf(2200)
        ),
        FacilityRecord(
            id = "NL-UVA", name = "University of Amsterdam (Roeterseiland / Science Park)", type = "university",
            city = "Amsterdam", postalCode = "1018 WS", country = "Netherlands", countryCode = "NL",
            lat = 52.3622, lon = 4.9125, precisionKm = 0.35,
            domainRules = listOf("uva.nl"),
            orgRules = listOf("universiteit van amsterdam", "university of amsterdam"),
            asns = listOf(1103)
        ),
        FacilityRecord(
            id = "NL-TUDELFT", name = "Delft University of Technology (TU Delft Aula)", type = "university",
            city = "Delft", postalCode = "2628 BL", country = "Netherlands", countryCode = "NL",
            lat = 51.9989, lon = 4.3736, precisionKm = 0.40,
            domainRules = listOf("tudelft.nl"),
            orgRules = listOf("delft university of technology"),
            asns = listOf(1103)
        ),
        FacilityRecord(
            id = "BE-KULEUVEN", name = "KU Leuven (Katholieke Universiteit Leuven)", type = "university",
            city = "Leuven", postalCode = "3000", country = "Belgium", countryCode = "BE",
            lat = 50.8778, lon = 4.7003, precisionKm = 0.35,
            domainRules = listOf("kuleuven.be"),
            orgRules = listOf("ku leuven", "katholieke universiteit leuven"),
            asns = listOf(2611)
        ),
        FacilityRecord(
            id = "SE-KAROLINSKA", name = "Karolinska Institutet (Solna Campus)", type = "university",
            city = "Stockholm/Solna", postalCode = "171 77", country = "Sweden", countryCode = "SE",
            lat = 59.3498, lon = 18.0289, precisionKm = 0.40,
            domainRules = listOf("ki.se"),
            orgRules = listOf("karolinska institutet"),
            asns = listOf(1653)
        ),
        FacilityRecord(
            id = "JP-UTOKYO", name = "The University of Tokyo (Hongo Campus)", type = "university",
            city = "Tokyo", postalCode = "113-8654", country = "Japan", countryCode = "JP",
            lat = 35.7126, lon = 139.7620, precisionKm = 0.40,
            domainRules = listOf("u-tokyo.ac.jp"),
            orgRules = listOf("university of tokyo"),
            asns = listOf(2500, 2907)
        ),
        FacilityRecord(
            id = "JP-KYOTO", name = "Kyoto University (Yoshida Main Campus)", type = "university",
            city = "Kyoto", postalCode = "606-8501", country = "Japan", countryCode = "JP",
            lat = 35.0262, lon = 135.7808, precisionKm = 0.40,
            domainRules = listOf("kyoto-u.ac.jp"),
            orgRules = listOf("kyoto university"),
            asns = listOf(2500, 2907)
        ),
        FacilityRecord(
            id = "SG-NUS", name = "National University of Singapore (Kent Ridge)", type = "university",
            city = "Singapore", postalCode = "119077", country = "Singapore", countryCode = "SG",
            lat = 1.2966, lon = 103.7764, precisionKm = 0.45,
            domainRules = listOf("nus.edu.sg"),
            orgRules = listOf("national university of singapore"),
            asns = listOf(4606)
        ),
        FacilityRecord(
            id = "AU-ANU", name = "Australian National University (Acton Campus)", type = "university",
            city = "Canberra", postalCode = "2601", country = "Australia", countryCode = "AU",
            lat = -35.2777, lon = 149.1185, precisionKm = 0.45,
            domainRules = listOf("anu.edu.au"),
            orgRules = listOf("australian national university"),
            asns = listOf(7575)
        ),

        // ==================== UNIVERSIDADES Y LABORATORIOS DE ESTADOS UNIDOS ====================
        FacilityRecord(
            id = "US-MIT", name = "Massachusetts Institute of Technology (Ray & Maria Stata Center)", type = "university",
            city = "Cambridge", postalCode = "02139", country = "United States", countryCode = "US",
            lat = 42.3616, lon = -71.0906, precisionKm = 0.30,
            domainRules = listOf("mit.edu"),
            orgRules = listOf("massachusetts institute of technology"),
            asns = listOf(3)
        ),
        FacilityRecord(
            id = "US-HARVARD", name = "Harvard University (Massachusetts Hall & Yard)", type = "university",
            city = "Cambridge", postalCode = "02138", country = "United States", countryCode = "US",
            lat = 42.3770, lon = -71.1167, precisionKm = 0.35,
            domainRules = listOf("harvard.edu"),
            orgRules = listOf("harvard university"),
            asns = listOf(11)
        ),
        FacilityRecord(
            id = "US-STANFORD", name = "Stanford University (Gates Computer Science Building)", type = "university",
            city = "Stanford", postalCode = "94305", country = "United States", countryCode = "US",
            lat = 37.4300, lon = -122.1733, precisionKm = 0.40, // FIXED from 47.4300!
            domainRules = listOf("stanford.edu"),
            orgRules = listOf("stanford university"),
            asns = listOf(32)
        ),
        FacilityRecord(
            id = "US-BERKELEY", name = "University of California, Berkeley (Soda Hall)", type = "university",
            city = "Berkeley", postalCode = "94720", country = "United States", countryCode = "US",
            lat = 37.8756, lon = -122.2588, precisionKm = 0.35,
            domainRules = listOf("berkeley.edu"),
            orgRules = listOf("university of california, berkeley", "uc berkeley"),
            asns = listOf(25)
        ),
        FacilityRecord(
            id = "US-PRINCETON", name = "Princeton University (Nassau Hall)", type = "university",
            city = "Princeton", postalCode = "08544", country = "United States", countryCode = "US",
            lat = 40.3430, lon = -74.6514, precisionKm = 0.35,
            domainRules = listOf("princeton.edu"),
            orgRules = listOf("princeton university"),
            asns = listOf(88)
        ),
        FacilityRecord(
            id = "US-COLUMBIA", name = "Columbia University (Low Memorial Library)", type = "university",
            city = "New York", postalCode = "10027", country = "United States", countryCode = "US",
            lat = 40.8075, lon = -73.9626, precisionKm = 0.30,
            domainRules = listOf("columbia.edu"),
            orgRules = listOf("columbia university"),
            asns = listOf(14)
        ),
        FacilityRecord(
            id = "US-YALE", name = "Yale University (Woodbridge Hall)", type = "university",
            city = "New Haven", postalCode = "06520", country = "United States", countryCode = "US",
            lat = 41.3110, lon = -72.9288, precisionKm = 0.35,
            domainRules = listOf("yale.edu"),
            orgRules = listOf("yale university"),
            asns = listOf(29)
        ),
        FacilityRecord(
            id = "US-CALTECH", name = "California Institute of Technology (Beckman Institute)", type = "university",
            city = "Pasadena", postalCode = "91125", country = "United States", countryCode = "US",
            lat = 34.1377, lon = -118.1253, precisionKm = 0.30,
            domainRules = listOf("caltech.edu"),
            orgRules = listOf("california institute of technology"),
            asns = listOf(157)
        ),
        FacilityRecord(
            id = "US-CMU", name = "Carnegie Mellon University (Gates Center)", type = "university",
            city = "Pittsburgh", postalCode = "15213", country = "United States", countryCode = "US",
            lat = 40.4444, lon = -79.9430, precisionKm = 0.35,
            domainRules = listOf("cmu.edu"),
            orgRules = listOf("carnegie mellon"),
            asns = listOf(9)
        ),
        FacilityRecord(
            id = "US-CORNELL", name = "Cornell University (Ithaca Central Campus)", type = "university",
            city = "Ithaca", postalCode = "14853", country = "United States", countryCode = "US",
            lat = 42.4534, lon = -76.4735, precisionKm = 0.45,
            domainRules = listOf("cornell.edu"),
            orgRules = listOf("cornell university"),
            asns = listOf(63)
        ),
        FacilityRecord(
            id = "US-UW", name = "University of Washington (Paul G. Allen Center)", type = "university",
            city = "Seattle", postalCode = "98195", country = "United States", countryCode = "US",
            lat = 47.6534, lon = -122.3059, precisionKm = 0.35,
            domainRules = listOf("washington.edu"),
            orgRules = listOf("university of washington"),
            asns = listOf(73)
        ),
        FacilityRecord(
            id = "US-UMICH", name = "University of Michigan (North Campus / Central)", type = "university",
            city = "Ann Arbor", postalCode = "48109", country = "United States", countryCode = "US",
            lat = 42.2780, lon = -83.7382, precisionKm = 0.45,
            domainRules = listOf("umich.edu"),
            orgRules = listOf("university of michigan"),
            asns = listOf(36)
        ),
        FacilityRecord(
            id = "US-GEORGIATECH", name = "Georgia Institute of Technology (Klaus Advanced Computing)", type = "university",
            city = "Atlanta", postalCode = "30332", country = "United States", countryCode = "US",
            lat = 33.7773, lon = -84.3962, precisionKm = 0.35,
            domainRules = listOf("gatech.edu"),
            orgRules = listOf("georgia institute of technology"),
            asns = listOf(2637)
        ),
        FacilityRecord(
            id = "US-UTAUSTIN", name = "University of Texas at Austin (Gates Dell Complex)", type = "university",
            city = "Austin", postalCode = "78712", country = "United States", countryCode = "US",
            lat = 30.2861, lon = -97.7366, precisionKm = 0.40,
            domainRules = listOf("utexas.edu"),
            orgRules = listOf("university of texas at austin"),
            asns = listOf(3354)
        ),
        FacilityRecord(
            id = "US-UIUC", name = "University of Illinois Urbana-Champaign (Siebel Center)", type = "university",
            city = "Urbana", postalCode = "61801", country = "United States", countryCode = "US",
            lat = 40.1138, lon = -88.2249, precisionKm = 0.35,
            domainRules = listOf("uiuc.edu", "illinois.edu"),
            orgRules = listOf("illinois urbana", "university of illinois"),
            asns = listOf(38)
        ),
        FacilityRecord(
            id = "US-NASA-AMES", name = "NASA Ames Research Center (Moffett Field)", type = "research_lab",
            city = "Mountain View", postalCode = "94035", country = "United States", countryCode = "US",
            lat = 37.4152, lon = -122.0626, precisionKm = 0.35,
            domainRules = listOf("arc.nasa.gov"),
            orgRules = listOf("nasa ames", "ames research center")
        ),
        FacilityRecord(
            id = "US-NASA-GODDARD", name = "NASA Goddard Space Flight Center", type = "research_lab",
            city = "Greenbelt", postalCode = "20771", country = "United States", countryCode = "US",
            lat = 38.9959, lon = -76.8526, precisionKm = 0.40,
            domainRules = listOf("gsfc.nasa.gov"),
            orgRules = listOf("goddard space flight")
        ),
        FacilityRecord(
            id = "US-FERMILAB", name = "Fermi National Accelerator Laboratory (Wilson Hall)", type = "research_lab",
            city = "Batavia", postalCode = "60510", country = "United States", countryCode = "US",
            lat = 41.8419, lon = -88.2573, precisionKm = 0.45,
            domainRules = listOf("fnal.gov"),
            orgRules = listOf("fermilab", "fermi national accelerator"),
            asns = listOf(3152)
        ),
        FacilityRecord(
            id = "US-LBNL", name = "Lawrence Berkeley National Laboratory (LBNL)", type = "research_lab",
            city = "Berkeley", postalCode = "94720", country = "United States", countryCode = "US",
            lat = 37.8756, lon = -122.2508, precisionKm = 0.30,
            domainRules = listOf("lbl.gov"),
            orgRules = listOf("lawrence berkeley national laboratory")
        ),

        // ==================== DATACENTERS & IXPs (STRICT SITE-QUALIFIED ONLY) ====================
        FacilityRecord(
            id = "DE-HETZNER-FSN1", name = "Hetzner Datacenter Park Falkenstein (FSN1)", type = "datacenter",
            city = "Falkenstein", postalCode = "08223", country = "Germany", countryCode = "DE",
            lat = 50.4789, lon = 12.3705, precisionKm = 0.50,
            siteTokens = listOf("fsn1", "falkenstein"),
            asns = listOf(24940)
        ),
        FacilityRecord(
            id = "DE-HETZNER-NBG1", name = "Hetzner Datacenter Park Nürnberg (NBG1)", type = "datacenter",
            city = "Nürnberg", postalCode = "90431", country = "Germany", countryCode = "DE",
            lat = 49.4312, lon = 11.0264, precisionKm = 0.50,
            siteTokens = listOf("nbg1", "nuernberg", "nuremberg", "nurnberg"),
            asns = listOf(24940)
        ),
        FacilityRecord(
            id = "FI-HETZNER-HEL1", name = "Hetzner Datacenter Park Helsinki (HEL1)", type = "datacenter",
            city = "Helsinki", postalCode = "04300", country = "Finland", countryCode = "FI",
            lat = 60.4072, lon = 25.0264, precisionKm = 0.50,
            siteTokens = listOf("hel1", "tuusula", "helsinki"),
            asns = listOf(24940)
        ),
        FacilityRecord(
            id = "FR-OVH-RBX", name = "OVHcloud Datacenter Campus Roubaix (RBX)", type = "datacenter",
            city = "Roubaix", postalCode = "59100", country = "France", countryCode = "FR",
            lat = 50.6927, lon = 3.1778, precisionKm = 0.50,
            siteTokens = listOf("rbx", "roubaix"),
            asns = listOf(16276)
        ),
        FacilityRecord(
            id = "FR-OVH-GRA", name = "OVHcloud Datacenter Gravelines (GRA)", type = "datacenter",
            city = "Gravelines", postalCode = "59820", country = "France", countryCode = "FR",
            lat = 50.9872, lon = 2.1245, precisionKm = 0.50,
            siteTokens = listOf("gra1", "gra2", "gravelines"),
            asns = listOf(16276)
        ),
        FacilityRecord(
            id = "FR-OVH-SBG", name = "OVHcloud Datacenter Strasbourg (SBG)", type = "datacenter",
            city = "Strasbourg", postalCode = "67000", country = "France", countryCode = "FR",
            lat = 48.5303, lon = 7.7942, precisionKm = 0.50,
            siteTokens = listOf("sbg1", "sbg2", "strasbourg"),
            asns = listOf(16276)
        ),
        FacilityRecord(
            id = "ES-EQUINIX-MD2", name = "Equinix IBX MD2 Datacenter Madrid (Alcobendas)", type = "datacenter",
            city = "Madrid", postalCode = "28108", country = "España", countryCode = "ES",
            lat = 40.5283, lon = -3.6547, precisionKm = 0.50,
            orgRules = listOf("equinix spain"),
            siteTokens = listOf("md2", "valgrande 6"),
            asns = listOf(24115, 12695)
        ),
        FacilityRecord(
            id = "ES-INTERXION-MAD1", name = "Interxion MAD1 / Digital Realty Madrid", type = "datacenter",
            city = "Madrid", postalCode = "28037", country = "España", countryCode = "ES",
            lat = 40.4357, lon = -3.6264, precisionKm = 0.50,
            siteTokens = listOf("albasanz 71", "mad1"),
            asns = listOf(8218, 31334)
        ),
        FacilityRecord(
            id = "DE-DECIX-FRA", name = "DE-CIX Frankfurt / Interxion FRA1 Campus", type = "ixp",
            city = "Frankfurt", postalCode = "60314", country = "Germany", countryCode = "DE",
            lat = 50.1154, lon = 8.7291, precisionKm = 0.50,
            orgRules = listOf("de-cix"),
            siteTokens = listOf("hanauer landstrasse 322"),
            asns = listOf(6695)
        ),
        FacilityRecord(
            id = "NL-AMSIX-EQUINIX", name = "AMS-IX / Equinix AM3 Science Park Amsterdam", type = "ixp",
            city = "Amsterdam", postalCode = "1098 XH", country = "Netherlands", countryCode = "NL",
            lat = 52.3551, lon = 4.9542, precisionKm = 0.50,
            orgRules = listOf("ams-ix"),
            siteTokens = listOf("science park 610"),
            asns = listOf(1200)
        ),
        FacilityRecord(
            id = "US-DO-NYC3", name = "DigitalOcean NYC3 Datacenter (111 8th Avenue)", type = "datacenter",
            city = "New York", postalCode = "10011", country = "United States", countryCode = "US",
            lat = 40.7402, lon = -74.0022, precisionKm = 0.50,
            siteTokens = listOf("nyc3", "digitalocean nyc3"),
            asns = listOf(14061)
        ),
        FacilityRecord(
            id = "NL-DO-AMS3", name = "DigitalOcean AMS3 Datacenter (Kabelweg 57)", type = "datacenter",
            city = "Amsterdam", postalCode = "1014 BA", country = "Netherlands", countryCode = "NL",
            lat = 52.3906, lon = 4.8517, precisionKm = 0.50,
            siteTokens = listOf("ams3", "digitalocean ams3"),
            asns = listOf(14061)
        ),
        FacilityRecord(
            id = "DE-DO-FRA1", name = "DigitalOcean FRA1 Datacenter (Hanauer Landstraße)", type = "datacenter",
            city = "Frankfurt", postalCode = "60314", country = "Germany", countryCode = "DE",
            lat = 50.1160, lon = 8.7300, precisionKm = 0.50,
            siteTokens = listOf("fra1", "digitalocean fra1"),
            asns = listOf(14061)
        )
    )

    val KNOWN_CENTRALES: List<CentralOfficeRecord> = listOf(
        // ==================== MADRID CAPITAL Y ÁREA METROPOLITANA ====================
        CentralOfficeRecord(
            id = "ES-MAD-TETUAN", isp = "Telefónica de España (RIMA)",
            name = "Central Tetuán / Cuatro Caminos (Bravo Murillo)", district = "Tetuán / Cuatro Caminos",
            city = "Madrid", province = "Madrid", countryCode = "ES",
            lat = 40.4535, lon = -3.7042, precisionKm = 1.2,
            cidrs = listOf("2.139.24.0/22", "2.139.25.0/24", "80.58.12.0/22", "81.36.48.0/21", "83.34.128.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-CHAMBERI", isp = "Telefónica de España (RIMA)",
            name = "Central Chamberí (Santa Engracia)", district = "Chamberí",
            city = "Madrid", province = "Madrid", countryCode = "ES",
            lat = 40.4370, lon = -3.6990, precisionKm = 1.0,
            cidrs = listOf("2.139.20.0/22", "80.58.16.0/22", "83.34.64.0/20", "88.2.128.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-CENTRO", isp = "Telefónica de España (RIMA)",
            name = "Central San Jerónimo (Centro Histórico / Gran Vía)", district = "Centro / Sol",
            city = "Madrid", province = "Madrid", countryCode = "ES",
            lat = 40.4165, lon = -3.7010, precisionKm = 1.1,
            cidrs = listOf("2.139.16.0/22", "80.58.0.0/22", "81.36.32.0/21", "83.34.0.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-SALAMANCA", isp = "Telefónica de España (RIMA)",
            name = "Central Goya / Salamanca (Calle Goya / Serrano)", district = "Barrio de Salamanca",
            city = "Madrid", province = "Madrid", countryCode = "ES",
            lat = 40.4250, lon = -3.6820, precisionKm = 1.2,
            cidrs = listOf("2.139.28.0/22", "80.58.20.0/22", "83.34.96.0/20", "88.2.160.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-CHAMARTIN", isp = "Telefónica de España (RIMA)",
            name = "Central Chamartín (Mateo Inurria / Plaza Castilla)", district = "Chamartín / Castilla",
            city = "Madrid", province = "Madrid", countryCode = "ES",
            lat = 40.4680, lon = -3.6870, precisionKm = 1.3,
            cidrs = listOf("2.139.32.0/22", "80.58.24.0/22", "83.35.0.0/20", "88.2.192.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-DELICIAS", isp = "Telefónica de España (RIMA)",
            name = "Central Delicias / Arganzuela (Paseo Delicias)", district = "Arganzuela / Delicias",
            city = "Madrid", province = "Madrid", countryCode = "ES",
            lat = 40.3995, lon = -3.6940, precisionKm = 1.2,
            cidrs = listOf("2.139.8.0/22", "80.58.28.0/22", "83.35.32.0/20", "88.3.0.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-CARABANCHEL", isp = "Telefónica de España (RIMA)",
            name = "Central Buenavista / Carabanchel (General Ricardos)", district = "Carabanchel / Usera",
            city = "Madrid", province = "Madrid", countryCode = "ES",
            lat = 40.3780, lon = -3.7430, precisionKm = 1.4,
            cidrs = listOf("2.139.0.0/22", "80.58.32.0/22", "83.35.64.0/20", "88.3.32.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-ALUCHE", isp = "Telefónica de España (RIMA)",
            name = "Central Aluche / Latina (Calle Maqueda)", district = "Latina / Aluche",
            city = "Madrid", province = "Madrid", countryCode = "ES",
            lat = 40.3880, lon = -3.7620, precisionKm = 1.4,
            cidrs = listOf("2.139.4.0/22", "80.58.36.0/22", "83.35.96.0/20", "88.3.64.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-CONCEPCION", isp = "Telefónica de España (RIMA)",
            name = "Central Concepción / Ciudad Lineal (Arturo Soria)", district = "Ciudad Lineal / San Blas",
            city = "Madrid", province = "Madrid", countryCode = "ES",
            lat = 40.4430, lon = -3.6510, precisionKm = 1.3,
            cidrs = listOf("2.139.12.0/22", "80.58.40.0/22", "83.35.128.0/20", "88.3.96.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-ALCOBENDAS", isp = "Telefónica de España (RIMA)",
            name = "Central Alcobendas / San Sebastián de los Reyes", district = "Alcobendas / Norte",
            city = "Alcobendas", province = "Madrid", countryCode = "ES",
            lat = 40.5410, lon = -3.6380, precisionKm = 1.5,
            cidrs = listOf("2.139.36.0/22", "80.58.44.0/22", "83.36.0.0/20")
        ),
        CentralOfficeRecord(
            id = "ES-MAD-GETAFE", isp = "Telefónica de España (RIMA)",
            name = "Central Getafe / Leganés Sur", district = "Getafe Centro",
            city = "Getafe", province = "Madrid", countryCode = "ES",
            lat = 40.3060, lon = -3.7310, precisionKm = 1.5,
            cidrs = listOf("2.139.40.0/22", "80.58.48.0/22", "83.36.32.0/20")
        ),
        // ==================== BARCELONA CAPITAL Y METROPOLITANA ====================
        CentralOfficeRecord(
            id = "ES-BCN-EIXAMPLE", isp = "Telefónica de España (RIMA)",
            name = "Central Eixample (Comte d'Urgell)", district = "L'Eixample",
            city = "Barcelona", province = "Barcelona", countryCode = "ES",
            lat = 41.3850, lon = 2.1550, precisionKm = 1.2,
            cidrs = listOf("2.136.0.0/20", "80.58.64.0/20", "81.36.64.0/20", "83.40.0.0/19")
        ),
        CentralOfficeRecord(
            id = "ES-BCN-GRACIA", isp = "Telefónica de España (RIMA)",
            name = "Central Gràcia (Travessera de Gràcia)", district = "Gràcia",
            city = "Barcelona", province = "Barcelona", countryCode = "ES",
            lat = 41.4030, lon = 2.1580, precisionKm = 1.1,
            cidrs = listOf("2.136.16.0/20", "80.58.80.0/20", "83.40.32.0/19")
        ),
        CentralOfficeRecord(
            id = "ES-BCN-POBLENOU", isp = "Telefónica de España (RIMA)",
            name = "Central Poblenou / Sant Martí (Rambla del Poblenou)", district = "Sant Martí / 22@",
            city = "Barcelona", province = "Barcelona", countryCode = "ES",
            lat = 41.4010, lon = 2.2020, precisionKm = 1.2,
            cidrs = listOf("2.136.32.0/20", "80.58.96.0/20", "83.40.64.0/19")
        ),
        CentralOfficeRecord(
            id = "ES-BCN-SANTS", isp = "Telefónica de España (RIMA)",
            name = "Central Sants / Montjuïc (Carrer de Sants)", district = "Sants-Montjuïc",
            city = "Barcelona", province = "Barcelona", countryCode = "ES",
            lat = 41.3760, lon = 2.1350, precisionKm = 1.3,
            cidrs = listOf("2.136.48.0/20", "80.58.112.0/20", "83.40.96.0/19")
        ),
        // ==================== VALENCIA, SEVILLA, BILBAO, ZARAGOZA ====================
        CentralOfficeRecord(
            id = "ES-VLC-ALAMEDA", isp = "Telefónica de España (RIMA)",
            name = "Central Alameda / Mestalla", district = "El Pla del Real / Mestalla",
            city = "Valencia", province = "Valencia", countryCode = "ES",
            lat = 39.4750, lon = -0.3640, precisionKm = 1.3,
            cidrs = listOf("2.137.0.0/20", "80.58.128.0/20", "83.45.0.0/19")
        ),
        CentralOfficeRecord(
            id = "ES-VLC-RUZAFACENTRO", isp = "Telefónica de España (RIMA)",
            name = "Central Ruzafa / Ensanche", district = "L'Eixample / Ruzafa",
            city = "Valencia", province = "Valencia", countryCode = "ES",
            lat = 39.4610, lon = -0.3740, precisionKm = 1.2,
            cidrs = listOf("2.137.16.0/20", "80.58.144.0/20", "83.45.32.0/19")
        ),
        CentralOfficeRecord(
            id = "ES-SEV-NERVION", isp = "Telefónica de España (RIMA)",
            name = "Central Nervión / Eduardo Dato", district = "Nervión",
            city = "Sevilla", province = "Sevilla", countryCode = "ES",
            lat = 37.3820, lon = -5.9730, precisionKm = 1.3,
            cidrs = listOf("2.138.0.0/20", "80.58.160.0/20", "83.50.0.0/19")
        ),
        CentralOfficeRecord(
            id = "ES-SEV-TRIANA", isp = "Telefónica de España (RIMA)",
            name = "Central Triana / Los Remedios (Calle San Jacinto)", district = "Triana / Los Remedios",
            city = "Sevilla", province = "Sevilla", countryCode = "ES",
            lat = 37.3830, lon = -6.0040, precisionKm = 1.3,
            cidrs = listOf("2.138.16.0/20", "80.58.176.0/20", "83.50.32.0/19")
        ),
        CentralOfficeRecord(
            id = "ES-BIO-ENSANCHE", isp = "Telefónica de España (RIMA)",
            name = "Central Bilbao Ensanche (Gran Vía Don Diego)", district = "Abando / Ensanche",
            city = "Bilbao", province = "Bizkaia", countryCode = "ES",
            lat = 43.2620, lon = -2.9340, precisionKm = 1.2,
            cidrs = listOf("2.140.0.0/20", "80.58.192.0/20", "83.55.0.0/19")
        ),
        CentralOfficeRecord(
            id = "ES-ZAZ-CENTRO", isp = "Telefónica de España (RIMA)",
            name = "Central Zaragoza Centro (Paseo Independencia)", district = "Centro",
            city = "Zaragoza", province = "Zaragoza", countryCode = "ES",
            lat = 41.6500, lon = -0.8830, precisionKm = 1.3,
            cidrs = listOf("2.141.0.0/20", "80.58.208.0/20", "83.60.0.0/19")
        )
    )

    private val SPANISH_POSTAL_CENTROIDS: Map<String, PostalCentroidResult> = mapOf(
        "37007" to PostalCentroidResult(40.9635, -5.6635, 0.75),
        "37008" to PostalCentroidResult(40.9635, -5.6635, 0.75),
        "37001" to PostalCentroidResult(40.9635, -5.6635, 0.75),
        "37002" to PostalCentroidResult(40.9635, -5.6635, 0.75),
        "28040" to PostalCentroidResult(40.4490, -3.7290, 0.50),
        "28001" to PostalCentroidResult(40.4255, -3.6883, 0.70),
        "28002" to PostalCentroidResult(40.4462, -3.6745, 0.70),
        "28006" to PostalCentroidResult(40.4368, -3.6815, 0.70),
        "28020" to PostalCentroidResult(40.4530, -3.6930, 0.70),
        "28108" to PostalCentroidResult(40.5300, -3.6500, 0.65),
        "08034" to PostalCentroidResult(41.3880, 2.1120, 0.55),
        "08007" to PostalCentroidResult(41.3880, 2.1670, 0.60),
        "08001" to PostalCentroidResult(41.3800, 2.1700, 0.60),
        "08002" to PostalCentroidResult(41.3820, 2.1770, 0.60),
        "46022" to PostalCentroidResult(39.4800, -0.3450, 0.60),
        "41004" to PostalCentroidResult(37.3850, -5.9900, 0.65),
        "18071" to PostalCentroidResult(37.1800, -3.6000, 0.65),
        "18001" to PostalCentroidResult(37.1773, -3.5986, 0.65),
        "50009" to PostalCentroidResult(41.6400, -0.9000, 0.65)
    )

    /**
     * Strict facility matcher:
     * 1. Domain suffix match on PTR hostname (highest confidence, domainVerified=true)
     * 2. Site-qualified datacenter match (requires ASN match AND specific site/city token in PTR or city)
     * 3. Word-bounded organization name match in ASOrg/ISP (domainVerified=false)
     * 4. Dedicated single-institution ASN match (NEVER for shared NRENs!)
     */
    fun findStrictMatch(
        asn: Int,
        org: String,
        isp: String,
        hostname: String,
        city: String
    ): FacilityMatchResult? {
        val normHost = normalize(hostname).trimEnd('.')
        val normOrgIsp = normalize("$org $isp")
        val normCity = normalize(city)
        val normSiteContext = normalize("$hostname $city $org")

        // Pass 1: PTR domain suffix verification (strict dot boundary)
        if (normHost.isNotEmpty()) {
            for (fac in KNOWN_FACILITIES) {
                for (dom in fac.domainRules) {
                    if (normHost == dom || normHost.endsWith(".$dom")) {
                        return FacilityMatchResult(fac, domainVerified = true, matchedBy = "PTR domain ($dom)")
                    }
                }
            }
        }

        // Pass 2: Site-qualified datacenter/IXP match (requires ASN match + specific site/city token)
        if (asn > 0) {
            for (fac in KNOWN_FACILITIES) {
                if (fac.siteTokens.isNotEmpty() && asn in fac.asns) {
                    for (token in fac.siteTokens) {
                        if (containsWordToken(normSiteContext, token)) {
                            val isPtrVerified = containsWordToken(normHost, token)
                            return FacilityMatchResult(fac, domainVerified = isPtrVerified, matchedBy = "ASN$asn + site($token)")
                        }
                    }
                }
            }
        }

        // Pass 3: Specific organization name match (word-bounded)
        if (normOrgIsp.isNotEmpty()) {
            for (fac in KNOWN_FACILITIES) {
                for (rule in fac.orgRules) {
                    if (containsWordToken(normOrgIsp, normalize(rule))) {
                        return FacilityMatchResult(fac, domainVerified = false, matchedBy = "Org($rule)")
                    }
                }
            }
        }

        // Pass 4: Dedicated single-campus ASN match (strictly excluding shared NRENs and multi-site datacenters)
        if (asn > 0 && asn !in SHARED_NREN_ASNS) {
            for (fac in KNOWN_FACILITIES) {
                if (fac.type in setOf("university", "research_lab") &&
                    fac.asns.size == 1 &&
                    fac.asns[0] == asn
                ) {
                    return FacilityMatchResult(fac, domainVerified = false, matchedBy = "Dedicated ASN$asn")
                }
            }
        }

        return null
    }

    fun lookupCentralTelefonica(ip: String): CentralOfficeRecord? {
        val ipLong = GeoMath.ipToLong(ip)
        if (ipLong == 0L) return null
        for (central in KNOWN_CENTRALES) {
            for (cidr in central.cidrs) {
                if (GeoMath.cidrMatches(cidr, ipLong)) {
                    return central
                }
            }
        }
        return null
    }

    fun postalCentroid(countryCode: String, zip: String): PostalCentroidResult? {
        if (!countryCode.equals("ES", ignoreCase = true)) return null
        val cleaned = zip.trim()
        if (cleaned.isEmpty()) return null
        return SPANISH_POSTAL_CENTROIDS[cleaned]
    }

    private fun normalize(text: String): String {
        if (text.isBlank()) return ""
        val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "").lowercase().trim()
    }

    private fun containsWordToken(haystack: String, needle: String): Boolean {
        if (haystack.isBlank() || needle.isBlank()) return false
        val escaped = Regex.escape(needle)
        val regex = Regex("""(?:^|[^a-z0-9])$escaped(?:[^a-z0-9]|$)""")
        return regex.containsMatchIn(haystack)
    }
}

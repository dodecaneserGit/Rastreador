package com.dodecaneser.rastreador.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dodecaneser.rastreador.core.GoBridgeImpl
import com.dodecaneser.rastreador.core.RastreadorCoreEngine
import com.dodecaneser.rastreador.core.model.BgpAsnResult
import com.dodecaneser.rastreador.core.model.IpIdResult
import com.dodecaneser.rastreador.core.model.TunnelResult
import com.dodecaneser.rastreador.ui.components.EmptyStateCard
import com.dodecaneser.rastreador.ui.components.ErrorBanner
import com.dodecaneser.rastreador.ui.components.KeyValueRow
import com.dodecaneser.rastreador.ui.components.LoadingStateCard
import com.dodecaneser.rastreador.ui.components.SectionHeader
import com.dodecaneser.rastreador.ui.components.StatusBadge
import com.dodecaneser.rastreador.ui.components.TacticalCard
import com.dodecaneser.rastreador.ui.components.TargetInputKind
import com.dodecaneser.rastreador.ui.components.classifyTargetInput
import com.dodecaneser.rastreador.ui.components.describePrecision
import com.dodecaneser.rastreador.ui.theme.CyberColors
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

private val INTEL_PRESETS = listOf("138.100.1.1", "2.139.25.3", "8.8.8.8", "1.1.1.1")

@Composable
fun NetworkIntelScreen(
    engine: RastreadorCoreEngine = remember { GoBridgeImpl() },
    activeIp: String = "",
    autoAuditNonce: Int = 0,
    onIpCommitted: (String) -> Unit = {},
    onOpenInRadar: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var targetIp by remember { mutableStateOf(activeIp) }
    var auditedIp by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var bgpResult by remember { mutableStateOf<BgpAsnResult?>(null) }
    var ipIdResult by remember { mutableStateOf<IpIdResult?>(null) }
    var tunnelResult by remember { mutableStateOf<TunnelResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun runIntelAudit(rawIp: String) {
        val cleaned = rawIp.trim()
        if (cleaned.isEmpty()) return
        if (classifyTargetInput(cleaned) != TargetInputKind.IPV4) {
            errorMessage = "Introduce una dirección IPv4 válida (por ejemplo, 138.100.1.1)."
            return
        }

        keyboardController?.hide()
        targetIp = cleaned
        auditedIp = cleaned
        onIpCommitted(cleaned)

        isLoading = true
        errorMessage = null
        bgpResult = null
        ipIdResult = null
        tunnelResult = null

        coroutineScope.launch {
            try {
                val bgpDeferred = async { engine.queryBgpAsn(cleaned) }
                val tunnelDeferred = async { engine.analyzeTunnel(cleaned) }
                val ipIdDeferred = async { engine.analyzeIpId(cleaned) }

                val bgpRes = bgpDeferred.await()
                val tunnelRes = tunnelDeferred.await()
                val ipIdRes = ipIdDeferred.await()

                bgpRes.onSuccess { bgpResult = it }
                tunnelRes.onSuccess { tunnelResult = it }
                ipIdRes.onSuccess { ipIdResult = it }

                if (bgpResult == null && tunnelResult == null && ipIdResult == null) {
                    errorMessage = bgpRes.exceptionOrNull()?.message
                        ?: tunnelRes.exceptionOrNull()?.message
                        ?: ipIdRes.exceptionOrNull()?.message
                        ?: "No se pudo obtener telemetría de red para $cleaned."
                }
            } catch (e: Exception) {
                errorMessage = e.message ?: "Error inesperado durante la auditoría de red."
            } finally {
                isLoading = false
            }
        }
    }

    // Sync with active IP from RadarMapScreen
    LaunchedEffect(activeIp, autoAuditNonce) {
        if (activeIp.isNotBlank() && classifyTargetInput(activeIp) == TargetInputKind.IPV4) {
            if (targetIp != activeIp) {
                targetIp = activeIp
            }
            if (auditedIp != activeIp || autoAuditNonce > 0) {
                runIntelAudit(activeIp)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CyberColors.VoidBlack)
            .verticalScroll(scrollState)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        // --- Header ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Inteligencia de Red",
                    style = MaterialTheme.typography.displayMedium,
                    color = CyberColors.PureWhite
                )
                Text(
                    text = "Auditoría BGP/ASN, PTR, detección VPN y huella IP-ID",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberColors.TextMuted
                )
            }
            val (badgeText, badgeColor) = when {
                isLoading -> "Auditando" to CyberColors.WarningAmber
                bgpResult != null || tunnelResult != null || ipIdResult != null -> "Completado" to CyberColors.MatrixGreen
                else -> "En espera" to CyberColors.TacticalCrimson
            }
            StatusBadge(label = badgeText, accentColor = badgeColor)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- IP Search Bar ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = targetIp,
                onValueChange = {
                    targetIp = it
                    if (errorMessage != null) errorMessage = null
                },
                label = { Text("Dirección IPv4 objetivo", color = CyberColors.TextSecondary) },
                placeholder = { Text("Ej. 138.100.1.1", color = CyberColors.TextMuted, fontSize = 13.sp) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = FontFamily.Monospace,
                    color = CyberColors.PureWhite
                ),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = CyberColors.TacticalCrimson
                    )
                },
                trailingIcon = {
                    if (targetIp.isNotEmpty()) {
                        IconButton(onClick = { targetIp = "" }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Limpiar",
                                tint = CyberColors.TextSecondary
                            )
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyberColors.TacticalCrimson,
                    unfocusedBorderColor = CyberColors.SurfaceBorder,
                    focusedContainerColor = CyberColors.SurfaceDark,
                    unfocusedContainerColor = CyberColors.SurfaceDark,
                    focusedTextColor = CyberColors.PureWhite,
                    unfocusedTextColor = CyberColors.PureWhite,
                    cursorColor = CyberColors.TacticalCrimson
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { runIntelAudit(targetIp) })
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { runIntelAudit(targetIp) },
                enabled = !isLoading && targetIp.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyberColors.TacticalRed,
                    contentColor = CyberColors.PureWhite,
                    disabledContainerColor = CyberColors.SurfaceElevated,
                    disabledContentColor = CyberColors.TextMuted
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = CyberColors.PureWhite,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = "Auditar",
                        style = MaterialTheme.typography.labelLarge.copy(color = CyberColors.PureWhite)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Quick IP chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(INTEL_PRESETS) { ip ->
                val selected = auditedIp == ip
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) CyberColors.TacticalRed else CyberColors.SurfaceElevated)
                        .border(
                            1.dp,
                            if (selected) CyberColors.TacticalCrimson else CyberColors.SurfaceBorder,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { runIntelAudit(ip) }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = ip,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = CyberColors.PureWhite,
                            fontSize = 11.sp
                        )
                    )
                }
            }
        }

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            ErrorBanner(
                message = errorMessage!!,
                onRetry = if (targetIp.isNotBlank()) ({ runIntelAudit(targetIp) }) else null
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        when {
            isLoading -> {
                LoadingStateCard(
                    title = "Auditando ${auditedIp.orEmpty()}...",
                    subtitle = "Ejecutando sondas BGP/ASN, DNS inverso (PTR), diferencial TCP/TLS (VPN) y muestreo IP-ID."
                )
            }

            bgpResult == null && tunnelResult == null && ipIdResult == null -> {
                EmptyStateCard(
                    title = "Sin auditoría activa",
                    description = "Introduce una IPv4 arriba o rastrea una IP en el Mapa Radar para inspeccionar su operador BGP/ASN, infraestructura PTR, riesgo de VPN/Proxy y comportamiento IP-ID."
                )
            }

            else -> {
                // --- Card 1: BGP Routing & Autonomous System ---
                bgpResult?.let { bgp ->
                    val precision = describePrecision(bgp, bgp.precisionKm)
                    TacticalCard(borderColor = CyberColors.TacticalCrimson.copy(alpha = 0.65f)) {
                        SectionHeader(
                            title = "Enrutamiento BGP y Sistema Autónomo",
                            subtitle = "Identifica la red propietaria de la IP, su operador y el consenso geográfico.",
                            accentColor = CyberColors.TacticalCrimson,
                            trailing = {
                                StatusBadge(
                                    label = if (bgp.asn > 0) "AS${bgp.asn}" else "ASN N/D",
                                    accentColor = CyberColors.TacticalCrimson
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        KeyValueRow("IP analizada", bgp.ip, monospaceValue = true)
                        KeyValueRow(
                            label = "Organización / Operador",
                            value = bgp.asOrg.ifBlank { bgp.isp }.ifBlank { "No reportado" }
                        )
                        val location = listOfNotNull(
                            bgp.city.ifBlank { null },
                            bgp.region.ifBlank { null },
                            bgp.country.ifBlank { bgp.countryCode.ifBlank { null } }
                        ).distinct().joinToString(", ").ifBlank { "No disponible" }
                        KeyValueRow("Ubicación consensuada", location)

                        if (bgp.zip.isNotBlank()) {
                            KeyValueRow("Código postal", bgp.zip, monospaceValue = true)
                        }

                        KeyValueRow(
                            label = "Método de resolución",
                            value = precision.methodTitle,
                            valueColor = precision.color
                        )

                        if (bgp.sourcesAgreed > 0 || bgp.geoSources.isNotEmpty()) {
                            val total = bgp.geoSources.size.coerceAtLeast(bgp.sourcesAgreed)
                            val spread = if (bgp.sourceSpreadKm > 0.0) {
                                String.format(Locale.US, " (dispersión %.1f km)", bgp.sourceSpreadKm)
                            } else ""
                            KeyValueRow(
                                label = "Consenso multi-fuente",
                                value = "${bgp.sourcesAgreed}/$total fuentes$spread"
                            )
                        }

                        val networkTraits = buildList {
                            if (bgp.isAnycast) add("Anycast")
                            if (bgp.isCloud) add("Cloud / Datacenter")
                            if (bgp.isVpn) add("VPN")
                            if (bgp.isProxy) add("Proxy")
                            if (bgp.isTorExit) add("Nodo Tor")
                        }
                        KeyValueRow(
                            label = "Perfil de red",
                            value = if (networkTraits.isEmpty()) "Red estándar / Unicast" else networkTraits.joinToString(" · "),
                            valueColor = if (bgp.isAnycast || bgp.isVpn || bgp.isProxy) CyberColors.WarningAmber else CyberColors.MatrixGreen,
                            showDivider = false
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onOpenInRadar(bgp.ip) },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, CyberColors.TacticalCrimson),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = CyberColors.SurfaceElevated,
                                contentColor = CyberColors.PureWhite
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Ver ubicación en Mapa Radar →",
                                style = MaterialTheme.typography.labelLarge.copy(color = CyberColors.PureWhite)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // --- Card 2: PTR & Physical Infrastructure ---
                    TacticalCard(borderColor = CyberColors.SurfaceBorder) {
                        SectionHeader(
                            title = "DNS Inverso (PTR) e Infraestructura",
                            subtitle = "El nombre PTR y las pistas IATA/centrales permiten ubicar el nodo físico exacto.",
                            accentColor = CyberColors.CyberCyan
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        KeyValueRow(
                            label = "Hostname PTR",
                            value = bgp.hostname.ifBlank { "Sin registro PTR público" },
                            monospaceValue = bgp.hostname.isNotBlank(),
                            valueColor = if (bgp.hostname.isNotBlank()) CyberColors.PureWhite else CyberColors.TextMuted
                        )
                        KeyValueRow(
                            label = "Instalación / Central",
                            value = bgp.facility.ifBlank { "No vinculada a central catalogada" },
                            valueColor = if (bgp.facility.isNotBlank()) CyberColors.MatrixGreen else CyberColors.TextMuted
                        )
                        if (bgp.airportCode.isNotBlank()) {
                            KeyValueRow(
                                label = "Código IATA en PTR",
                                value = bgp.airportCode,
                                monospaceValue = true,
                                valueColor = CyberColors.CyberCyan
                            )
                        }

                        if (bgp.indicators.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "INDICADORES DETECTADOS",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberColors.TextMuted
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            bgp.indicators.forEach { item ->
                                FindingRow(item)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                // --- Card 3: VPN / Tunnel Analysis ---
                tunnelResult?.let { tunnel ->
                    val detected = tunnel.isTunnelDetected
                    val accent = if (detected) CyberColors.WarningAmber else CyberColors.MatrixGreen
                    val statusLabel = if (detected) "TÚNEL: ${tunnel.tunnelType}" else "CONEXIÓN DIRECTA"

                    TacticalCard(borderColor = accent.copy(alpha = 0.6f)) {
                        SectionHeader(
                            title = "Análisis de Túnel VPN / Proxy",
                            subtitle = "Compara la latencia TCP (capa 4) con la de aplicación (capa 7) para detectar encapsulación.",
                            accentColor = accent,
                            trailing = {
                                StatusBadge(label = statusLabel, accentColor = accent)
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        KeyValueRow(
                            label = "Nivel de confianza",
                            value = translateConfidence(tunnel.confidence),
                            valueColor = accent
                        )
                        KeyValueRow(
                            label = "Latencia TCP (L4)",
                            value = formatMs(tunnel.l4TcpRttMs),
                            monospaceValue = true
                        )
                        KeyValueRow(
                            label = "Latencia Aplicación (L7)",
                            value = formatMs(tunnel.l7AppRttMs),
                            monospaceValue = true
                        )
                        KeyValueRow(
                            label = "Diferencia (Delta RTT)",
                            value = formatMs(tunnel.deltaRttMs),
                            monospaceValue = true,
                            valueColor = if (tunnel.deltaRttMs > 25.0) CyberColors.WarningAmber else CyberColors.PureWhite
                        )
                        KeyValueRow(
                            label = "Recorte MSS (Clamping)",
                            value = if (tunnel.mssClampingDetected) "Detectado (posible encapsulación)" else "No detectado",
                            valueColor = if (tunnel.mssClampingDetected) CyberColors.WarningAmber else CyberColors.TextSecondary,
                            showDivider = tunnel.estimatedTunnelKm > 0.0 || tunnel.findings.isNotEmpty()
                        )
                        if (tunnel.estimatedTunnelKm > 0.0) {
                            KeyValueRow(
                                label = "Distancia estimada túnel",
                                value = String.format(Locale.US, "~ %.0f km", tunnel.estimatedTunnelKm),
                                monospaceValue = true,
                                showDivider = tunnel.findings.isNotEmpty()
                            )
                        }
                        if (tunnel.findings.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            tunnel.findings.forEach { finding ->
                                FindingRow(finding)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                // --- Card 4: IP-ID Telemetry & Hardware Fingerprint ---
                ipIdResult?.let { ipid ->
                    TacticalCard(borderColor = CyberColors.TacticalRuby.copy(alpha = 0.6f)) {
                        SectionHeader(
                            title = "Telemetría IP-ID y Huella (RFC 6864)",
                            subtitle = "Evalúa la generación de identificadores IPv4 para inferir tráfico y pila TCP/IP remota.",
                            accentColor = CyberColors.TacticalRuby
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        KeyValueRow(
                            label = "Tipo de generación",
                            value = translateIpIdType(ipid.generationType)
                        )
                        KeyValueRow(
                            label = "Velocidad IP-ID",
                            value = String.format(Locale.US, "%.1f IDs/s", ipid.velocityPacketsPerSec),
                            monospaceValue = true
                        )
                        KeyValueRow(
                            label = "Linealidad (R²)",
                            value = String.format(Locale.US, "%.2f", ipid.linearityScore),
                            monospaceValue = true
                        )
                        if (ipid.clockFrequencyHz > 0.0) {
                            KeyValueRow(
                                label = "Frecuencia de reloj",
                                value = String.format(Locale.US, "%.1f Hz", ipid.clockFrequencyHz),
                                monospaceValue = true
                            )
                        }
                        KeyValueRow(
                            label = "Huella de correlación",
                            value = ipid.correlationFingerprint.ifBlank { "No determinada" },
                            monospaceValue = true
                        )
                        KeyValueRow(
                            label = "Muestras analizadas",
                            value = "${ipid.totalSamples}",
                            monospaceValue = true,
                            showDivider = ipid.findings.isNotEmpty()
                        )
                        if (ipid.findings.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            ipid.findings.forEach { finding ->
                                FindingRow(finding)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun FindingRow(text: String) {
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = CyberColors.TacticalCrimson,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(14.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = CyberColors.TextPrimary
        )
    }
}

private fun formatMs(ms: Double): String =
    if (ms > 0.0) String.format(Locale.US, "%.1f ms", ms) else "N/D"

private fun translateConfidence(raw: String): String = when (raw.uppercase(Locale.US)) {
    "HIGH" -> "Alta"
    "MEDIUM" -> "Media"
    "LOW" -> "Baja"
    else -> raw.ifBlank { "No disponible" }
}

private fun translateIpIdType(raw: String): String = when (raw.uppercase(Locale.US)) {
    "GLOBAL_INCREMENTAL" -> "Incremental global"
    "RANDOMIZED" -> "Aleatorio (moderno)"
    "CONSTANT_ZERO" -> "Cero constante (DF activo)"
    "PER_HOST_HASH" -> "Hash por destino (Linux/BSD)"
    else -> raw.ifBlank { "No determinado" }
}

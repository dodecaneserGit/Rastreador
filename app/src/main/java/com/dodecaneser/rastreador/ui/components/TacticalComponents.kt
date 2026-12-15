package com.dodecaneser.rastreador.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dodecaneser.rastreador.core.model.BgpAsnResult
import com.dodecaneser.rastreador.ui.theme.CyberColors

/**
 * Reusable tactical dark card with clean rounded corners and crisp border.
 */
@Composable
fun TacticalCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CyberColors.SurfaceBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CyberColors.SurfaceDark)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .padding(14.dp),
        content = content
    )
}

/**
 * High-contrast pill badge with indicator dot.
 */
@Composable
fun StatusBadge(
    label: String,
    accentColor: Color,
    backgroundColor: Color = accentColor.copy(alpha = 0.18f),
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(backgroundColor)
            .border(1.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = CyberColors.PureWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Section header with optional plain-Spanish explanatory subtitle.
 */
@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    accentColor: Color = CyberColors.TacticalCrimson,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = CyberColors.PureWhite,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = CyberColors.TextMuted,
                        fontSize = 12.sp
                    )
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * Clean key-value readout row that handles long values gracefully without overlapping.
 */
@Composable
fun KeyValueRow(
    label: String,
    value: String,
    monospaceValue: Boolean = false,
    valueColor: Color = CyberColors.PureWhite,
    showDivider: Boolean = true
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = CyberColors.TextSecondary,
                    fontSize = 12.sp
                ),
                modifier = Modifier.weight(0.42f)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = valueColor,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = if (monospaceValue) FontFamily.Monospace else FontFamily.SansSerif,
                    fontSize = 13.sp
                ),
                modifier = Modifier.weight(0.58f)
            )
        }
        if (showDivider) {
            HorizontalDivider(color = CyberColors.SurfaceBorder.copy(alpha = 0.45f), thickness = 0.75.dp)
        }
    }
}

/**
 * Honest loading state card shown while real network/engine queries are running.
 */
@Composable
fun LoadingStateCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    TacticalCard(
        modifier = modifier,
        borderColor = CyberColors.TacticalCrimson.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(26.dp),
                color = CyberColors.TacticalRed,
                strokeWidth = 2.5.dp
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(color = CyberColors.PureWhite)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(color = CyberColors.TextSecondary)
                )
            }
        }
    }
}

/**
 * Honest empty state card (zero fake placeholder data).
 */
@Composable
fun EmptyStateCard(
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    TacticalCard(
        modifier = modifier,
        borderColor = CyberColors.SurfaceBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = CyberColors.TacticalCrimson,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(color = CyberColors.PureWhite)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium.copy(color = CyberColors.TextSecondary)
                )
            }
        }
    }
}

/**
 * High-contrast error banner with optional retry button.
 */
@Composable
fun ErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CyberColors.BadgeRedBg)
            .border(1.dp, CyberColors.AlertCrimson, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = CyberColors.TacticalCrimson,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = CyberColors.PureWhite,
                fontWeight = FontWeight.Medium
            ),
            modifier = Modifier.weight(1f)
        )
        if (onRetry != null) {
            TextButton(onClick = onRetry) {
                Text(
                    text = "Reintentar",
                    color = CyberColors.PureWhite,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * Interprets geolocation precision and resolution method into intuitive Spanish UI metadata.
 */
data class PrecisionMeta(
    val badgeLabel: String,
    val methodTitle: String,
    val explanation: String,
    val color: Color
)

fun describePrecision(bgp: BgpAsnResult?, confidenceKm: Double): PrecisionMeta {
    if (bgp == null) {
        return when {
            confidenceKm > 0 && confidenceKm <= 0.5 -> PrecisionMeta(
                badgeLabel = "ALTA · WI-FI",
                methodTitle = "Triangulación Wi-Fi (BSSID)",
                explanation = "Ubicación estimada mediante coincidencia de punto de acceso 802.11.",
                color = CyberColors.MatrixGreen
            )
            confidenceKm > 0 && confidenceKm <= 15.0 -> PrecisionMeta(
                badgeLabel = "ALTA",
                methodTitle = "Estimación Geoespacial",
                explanation = "Radio de incertidumbre reducido.",
                color = CyberColors.MatrixGreen
            )
            else -> PrecisionMeta(
                badgeLabel = "MEDIA",
                methodTitle = "Estimación Geoespacial",
                explanation = "Ubicación aproximada dentro del radio indicado.",
                color = CyberColors.WarningAmber
            )
        }
    }

    if (bgp.isAnycast || bgp.resolutionMethod == "anycast_edge") {
        return PrecisionMeta(
            badgeLabel = "ANYCAST / BORDE",
            methodTitle = "Red Anycast (PoP más cercano)",
            explanation = "Esta IP opera en múltiples nodos mundiales; el mapa muestra el punto de presencia (PoP) más cercano.",
            color = CyberColors.WarningAmber
        )
    }

    return when (bgp.resolutionMethod) {
        "ground_truth_facility" -> PrecisionMeta(
            badgeLabel = "ALTA · INSTALACIÓN",
            methodTitle = "Instalación verificada",
            explanation = "Coincidencia verificada con una universidad, centro de datos o institución conocida.",
            color = CyberColors.MatrixGreen
        )
        "telecom_central" -> PrecisionMeta(
            badgeLabel = "ALTA · CENTRAL FTTH",
            methodTitle = "Central telefónica / FTTH",
            explanation = "Subred correlacionada con una central de telecomunicaciones confirmada por consenso GeoIP.",
            color = CyberColors.MatrixGreen
        )
        "postal_centroid" -> PrecisionMeta(
            badgeLabel = "ALTA · CÓDIGO POSTAL",
            methodTitle = "Centroide postal",
            explanation = "Ubicación refinada al código postal reportado y validado frente al consenso GeoIP.",
            color = CyberColors.MatrixGreen
        )
        "multi_source_consensus" -> {
            val agreedLabel = if (bgp.sourcesAgreed > 0) " (${bgp.sourcesAgreed} fuentes)" else ""
            val isHigh = confidenceKm in 0.01..25.0
            PrecisionMeta(
                badgeLabel = if (isHigh) "ALTA · CONSENSO$agreedLabel" else "MEDIA · CONSENSO$agreedLabel",
                methodTitle = "Consenso multi-fuente GeoIP",
                explanation = "Calculado combinando múltiples bases GeoIP y descartando fuentes atípicas.",
                color = if (isHigh) CyberColors.MatrixGreen else CyberColors.WarningAmber
            )
        }
        "ptr_metro_hint" -> PrecisionMeta(
            badgeLabel = "MEDIA · DNS/PTR",
            methodTitle = "Pista metropolitana PTR/IATA",
            explanation = "Ciudad o nodo deducido a partir del nombre DNS inverso (PTR) del router.",
            color = CyberColors.WarningAmber
        )
        "local_network" -> PrecisionMeta(
            badgeLabel = "RED PRIVADA",
            methodTitle = "Dirección de red local (RFC 1918)",
            explanation = "Las IPs privadas no son enrutables en Internet y no tienen geolocalización pública.",
            color = CyberColors.TextMuted
        )
        else -> {
            val radius = if (confidenceKm > 0) confidenceKm else bgp.precisionKm
            when {
                radius in 0.01..15.0 -> PrecisionMeta(
                    badgeLabel = "ALTA",
                    methodTitle = "Geolocalización directa",
                    explanation = "Alta concordancia en la ubicación estimada.",
                    color = CyberColors.MatrixGreen
                )
                radius in 15.01..55.0 -> PrecisionMeta(
                    badgeLabel = "MEDIA",
                    methodTitle = "Geolocalización regional",
                    explanation = "Precisión a nivel de ciudad o área metropolitana.",
                    color = CyberColors.WarningAmber
                )
                else -> PrecisionMeta(
                    badgeLabel = "APROXIMADA",
                    methodTitle = "Geolocalización amplia",
                    explanation = "Las fuentes presentan dispersión; la ubicación es orientativa.",
                    color = CyberColors.TacticalCrimson
                )
            }
        }
    }
}

enum class TargetInputKind {
    EMPTY, IPV4, BSSID, INVALID
}

private val IPV4_REGEX = Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")
private val BSSID_REGEX = Regex("^([0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}$")

fun classifyTargetInput(raw: String): TargetInputKind {
    val trimmed = raw.trim()
    return when {
        trimmed.isEmpty() -> TargetInputKind.EMPTY
        IPV4_REGEX.matches(trimmed) -> TargetInputKind.IPV4
        BSSID_REGEX.matches(trimmed) -> TargetInputKind.BSSID
        else -> TargetInputKind.INVALID
    }
}

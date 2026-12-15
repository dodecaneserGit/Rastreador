package com.dodecaneser.rastreador.ui.screens

import android.content.Context
import android.content.Intent
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.dodecaneser.rastreador.sensors.WardrivingService
import com.dodecaneser.rastreador.ui.components.EmptyStateCard
import com.dodecaneser.rastreador.ui.components.ErrorBanner
import com.dodecaneser.rastreador.ui.components.SectionHeader
import com.dodecaneser.rastreador.ui.components.StatusBadge
import com.dodecaneser.rastreador.ui.components.TacticalCard
import com.dodecaneser.rastreador.ui.theme.CyberColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UiWifiBeacon(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val frequency: Int,
    val capabilities: String
)

private enum class BeaconFilter(val label: String) {
    ALL("Todas"),
    STRONG("Señal fuerte"),
    BAND_5GHZ("5 GHz"),
    BAND_24GHZ("2.4 GHz")
}

@Composable
fun WardrivingScreen(
    onTriangulateBssid: (String) -> Unit = {},
    onRequestPermissions: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isServiceRunning by WardrivingService.isServiceRunning.collectAsState()
    val lastLocation by WardrivingService.lastLocation.collectAsState()

    // Honest empty initial state — zero fake beacons!
    var wifiBeacons by remember { mutableStateOf<List<UiWifiBeacon>>(emptyList()) }
    var lastScanTime by remember { mutableStateOf<String?>(null) }
    var scanNotice by remember { mutableStateOf<String?>(null) }
    var permissionDenied by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(BeaconFilter.ALL) }

    fun refreshLiveScans(triggerActiveScan: Boolean = false) {
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wm == null) {
                scanNotice = "No se encontró adaptador Wi-Fi en este dispositivo."
                return
            }
            if (!wm.isWifiEnabled) {
                scanNotice = "El Wi-Fi está desactivado. Actívalo para detectar redes cercanas."
                wifiBeacons = emptyList()
                return
            }
            if (triggerActiveScan) {
                @Suppress("DEPRECATION")
                wm.startScan()
            }
            @Suppress("DEPRECATION")
            val results: List<ScanResult>? = wm.scanResults
            permissionDenied = false
            scanNotice = null
            val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            lastScanTime = formatter.format(Date())

            if (!results.isNullOrEmpty()) {
                wifiBeacons = results
                    .filter { !it.BSSID.isNullOrBlank() }
                    .distinctBy { it.BSSID.lowercase(Locale.US) }
                    .map { sr ->
                        @Suppress("DEPRECATION")
                        val rawSsid = sr.SSID
                        UiWifiBeacon(
                            ssid = if (rawSsid.isNullOrBlank()) "Red oculta" else rawSsid,
                            bssid = sr.BSSID.lowercase(Locale.US),
                            rssi = sr.level,
                            frequency = sr.frequency,
                            capabilities = sr.capabilities ?: ""
                        )
                    }
                    .sortedByDescending { it.rssi }
            } else {
                wifiBeacons = emptyList()
            }
        } catch (e: SecurityException) {
            permissionDenied = true
            scanNotice = "Faltan permisos de ubicación / Wi-Fi cercano para leer redes 802.11."
        }
    }

    DisposableEffect(Unit) {
        refreshLiveScans(triggerActiveScan = false)
        onDispose { }
    }

    val filteredBeacons = remember(wifiBeacons, selectedFilter) {
        when (selectedFilter) {
            BeaconFilter.ALL -> wifiBeacons
            BeaconFilter.STRONG -> wifiBeacons.filter { it.rssi >= -65 }
            BeaconFilter.BAND_5GHZ -> wifiBeacons.filter { it.frequency in 4900..5900 }
            BeaconFilter.BAND_24GHZ -> wifiBeacons.filter { it.frequency in 2400..2500 }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CyberColors.VoidBlack)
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
                    text = "Escáner Wi-Fi & Wardriving",
                    style = MaterialTheme.typography.displayMedium,
                    color = CyberColors.PureWhite
                )
                Text(
                    text = "Captura de balizas 802.11 y triangulación directa en mapa",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberColors.TextMuted
                )
            }
            StatusBadge(
                label = if (isServiceRunning) "GRABANDO" else "EN ESPERA",
                accentColor = if (isServiceRunning) CyberColors.TacticalRed else CyberColors.TextMuted
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Honest GPS / GNSS Card ---
        TacticalCard(
            borderColor = if (lastLocation != null) CyberColors.MatrixGreen.copy(alpha = 0.6f) else CyberColors.SurfaceBorder
        ) {
            SectionHeader(
                title = "Telemetría GPS / GNSS",
                subtitle = if (lastLocation != null) {
                    "Señal satelital fija para georreferenciar capturas."
                } else {
                    "Inicia el Wardriving en exteriores para fijar posición GPS."
                },
                accentColor = if (lastLocation != null) CyberColors.MatrixGreen else CyberColors.WarningAmber,
                trailing = {
                    StatusBadge(
                        label = if (lastLocation != null) "GPS FIJADO" else "SIN FIJACIÓN",
                        accentColor = if (lastLocation != null) CyberColors.MatrixGreen else CyberColors.WarningAmber
                    )
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            val loc = lastLocation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GpsStatPill(
                    label = "PRECISIÓN",
                    value = loc?.let { String.format(Locale.US, "± %.1f m", it.accuracy) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                GpsStatPill(
                    label = "VELOCIDAD",
                    value = loc?.let { String.format(Locale.US, "%.1f km/h", it.speed * 3.6f) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                GpsStatPill(
                    label = "RUMBO",
                    value = loc?.takeIf { it.hasBearing() }?.let { String.format(Locale.US, "%.0f°", it.bearing) } ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }

            if (loc != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = String.format(Locale.US, "Posición actual: %.5f, %.5f", loc.latitude, loc.longitude),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = CyberColors.TextSecondary,
                        fontSize = 11.sp
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // --- Prominent Wardriving & Scan Controls ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val intent = Intent(context, WardrivingService::class.java).apply {
                        action = if (isServiceRunning) WardrivingService.ACTION_STOP else WardrivingService.ACTION_START
                    }
                    if (isServiceRunning) {
                        context.startService(intent)
                    } else {
                        ContextCompat.startForegroundService(context, intent)
                    }
                },
                modifier = Modifier.weight(1.2f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isServiceRunning) CyberColors.AlertCrimson else CyberColors.TacticalRed,
                    contentColor = CyberColors.PureWhite
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 13.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = CyberColors.PureWhite,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isServiceRunning) "Detener Wardriving" else "Iniciar Wardriving",
                    style = MaterialTheme.typography.labelLarge.copy(color = CyberColors.PureWhite)
                )
            }

            OutlinedButton(
                onClick = { refreshLiveScans(triggerActiveScan = true) },
                modifier = Modifier.weight(0.9f),
                border = BorderStroke(1.dp, CyberColors.TacticalCrimson),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = CyberColors.SurfaceElevated,
                    contentColor = CyberColors.PureWhite
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(vertical = 13.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    tint = CyberColors.PureWhite,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Escanear",
                    style = MaterialTheme.typography.labelLarge.copy(color = CyberColors.PureWhite)
                )
            }
        }

        if (scanNotice != null) {
            Spacer(modifier = Modifier.height(10.dp))
            ErrorBanner(
                message = scanNotice!!,
                onRetry = if (permissionDenied) onRequestPermissions else ({ refreshLiveScans(true) })
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Section Title & Filter Chips ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Redes Wi-Fi detectadas (${filteredBeacons.size})",
                style = MaterialTheme.typography.titleMedium,
                color = CyberColors.PureWhite
            )
            if (lastScanTime != null) {
                Text(
                    text = "Último escaneo: $lastScanTime",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberColors.TextMuted
                )
            }
        }

        if (wifiBeacons.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(BeaconFilter.entries) { filter ->
                    val active = filter == selectedFilter
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) CyberColors.TacticalRed else CyberColors.SurfaceElevated)
                            .border(
                                1.dp,
                                if (active) CyberColors.TacticalCrimson else CyberColors.SurfaceBorder,
                                RoundedCornerShape(50)
                            )
                            .clickable { selectedFilter = filter }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = CyberColors.PureWhite,
                                fontSize = 11.sp
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // --- Honest Empty State or Live Beacons List ---
        if (filteredBeacons.isEmpty()) {
            EmptyStateCard(
                title = if (wifiBeacons.isEmpty()) "Sin balizas Wi-Fi en este momento" else "Sin resultados para este filtro",
                description = if (wifiBeacons.isEmpty()) {
                    "Pulsa «Escanear» o «Iniciar Wardriving» con el Wi-Fi y la ubicación activados. Al detectar redes, podrás pulsar cualquiera para triangular su BSSID directamente en el Mapa Radar."
                } else {
                    "Cambia el filtro superior a «Todas» para ver las ${wifiBeacons.size} redes capturadas."
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filteredBeacons, key = { it.bssid }) { beacon ->
                    WifiBeaconCard(
                        beacon = beacon,
                        onTriangulate = { onTriangulateBssid(beacon.bssid) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GpsStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(CyberColors.SurfaceElevated)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = CyberColors.TextMuted
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                color = CyberColors.PureWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            ),
            maxLines = 1
        )
    }
}

@Composable
fun WifiBeaconCard(
    beacon: UiWifiBeacon,
    onTriangulate: () -> Unit = {}
) {
    val (signalColor, signalLabel, signalFraction) = when {
        beacon.rssi >= -60 -> Triple(CyberColors.MatrixGreen, "Excelente", 0.92f)
        beacon.rssi >= -72 -> Triple(CyberColors.WarningAmber, "Media", 0.62f)
        else -> Triple(CyberColors.TacticalCrimson, "Débil", 0.30f)
    }

    val bandLabel = when {
        beacon.frequency >= 5925 -> "6 GHz"
        beacon.frequency >= 4900 -> "5 GHz"
        else -> "2.4 GHz"
    }

    val securityLabel = when {
        beacon.capabilities.contains("SAE", ignoreCase = true) || beacon.capabilities.contains("WPA3", ignoreCase = true) -> "WPA3"
        beacon.capabilities.contains("WPA2", ignoreCase = true) -> "WPA2"
        beacon.capabilities.contains("WPA", ignoreCase = true) -> "WPA"
        beacon.capabilities.contains("WEP", ignoreCase = true) -> "WEP"
        else -> "Abierta"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CyberColors.SurfaceDark)
            .border(1.dp, CyberColors.SurfaceBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onTriangulate)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = beacon.ssid,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = CyberColors.PureWhite,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = beacon.bssid,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = CyberColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${beacon.rssi} dBm",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = signalColor,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = signalLabel,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = signalColor,
                        fontSize = 10.sp
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LinearProgressIndicator(
            progress = { signalFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = signalColor,
            trackColor = CyberColors.SurfaceElevated
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetaTag("$bandLabel · ${beacon.frequency} MHz")
                MetaTag(securityLabel)
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(CyberColors.TacticalRed)
                    .clickable(onClick = onTriangulate)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = CyberColors.PureWhite,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Triangular en Mapa",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = CyberColors.PureWhite,
                        fontSize = 11.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun MetaTag(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(CyberColors.SurfaceElevated)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                color = CyberColors.TextSecondary,
                fontSize = 10.sp
            )
        )
    }
}

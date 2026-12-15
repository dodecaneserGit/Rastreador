package com.dodecaneser.rastreador.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.dodecaneser.rastreador.core.GoBridgeImpl
import com.dodecaneser.rastreador.core.RastreadorCoreEngine
import com.dodecaneser.rastreador.core.model.BgpAsnResult
import com.dodecaneser.rastreador.core.model.GeoSourceVote
import com.dodecaneser.rastreador.core.model.MultilaterationResult
import com.dodecaneser.rastreador.core.model.TriangulationResult
import com.dodecaneser.rastreador.core.model.WiFiBeaconScan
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint as OsmGeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

private data class QuickTargetPreset(
    val label: String,
    val target: String
)

private val DEFAULT_PRESETS = listOf(
    QuickTargetPreset("UPM Madrid", "138.100.1.1"),
    QuickTargetPreset("Telefónica ES", "2.139.25.3"),
    QuickTargetPreset("Cloudflare", "1.1.1.1"),
    QuickTargetPreset("Google DNS", "8.8.8.8")
)

@Composable
fun RadarMapScreen(
    engine: RastreadorCoreEngine = remember { GoBridgeImpl() },
    activeTarget: String = "",
    autoScanNonce: Int = 0,
    recentTargets: List<String> = emptyList(),
    onTargetCommitted: (String) -> Unit = {},
    onOpenNetworkIntel: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    // Ensure OsmDroid has a valid User-Agent so OpenStreetMap tiles load reliably.
    LaunchedEffect(Unit) {
        Configuration.getInstance().userAgentValue = context.packageName
    }

    var targetInput by remember { mutableStateOf(activeTarget) }
    var scannedTarget by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var bgpResult by remember { mutableStateOf<BgpAsnResult?>(null) }
    var multilatResult by remember { mutableStateOf<MultilaterationResult?>(null) }
    var wifiResult by remember { mutableStateOf<TriangulationResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var hasFix by remember { mutableStateOf(false) }
    var targetLat by remember { mutableStateOf(40.4168) }
    var targetLon by remember { mutableStateOf(-3.7038) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var evidenceExpanded by remember { mutableStateOf(false) }
    var copiedFeedback by remember { mutableStateOf(false) }

    val inputKind = remember(targetInput) { classifyTargetInput(targetInput) }

    fun zoomForConfidenceKm(km: Double): Double = when {
        km <= 0.0 -> 11.0
        km <= 1.0 -> 15.0
        km <= 5.0 -> 13.0
        km <= 20.0 -> 11.0
        km <= 60.0 -> 9.5
        km <= 150.0 -> 8.0
        else -> 6.5
    }

    fun executeTacticalScan(rawTarget: String) {
        val cleaned = rawTarget.trim()
        if (cleaned.isEmpty()) return
        val kind = classifyTargetInput(cleaned)
        if (kind == TargetInputKind.INVALID) {
            errorMessage = "Formato no válido. Introduce una IPv4 (ej. 8.8.8.8) o un BSSID Wi-Fi (ej. aa:bb:cc:dd:ee:ff)."
            return
        }

        keyboardController?.hide()
        targetInput = cleaned
        scannedTarget = cleaned
        onTargetCommitted(cleaned)

        isLoading = true
        errorMessage = null
        bgpResult = null
        multilatResult = null
        wifiResult = null

        coroutineScope.launch {
            try {
                if (kind == TargetInputKind.BSSID) {
                    val beacon = WiFiBeaconScan(
                        bssid = cleaned,
                        ssid = "Objetivo Wi-Fi",
                        rssi = -60,
                        frequency = 2437
                    )
                    engine.triangulateWiFi(listOf(beacon))
                        .onSuccess { tri ->
                            wifiResult = tri
                            if (tri.estimatedPoint.lat != 0.0 || tri.estimatedPoint.lon != 0.0) {
                                targetLat = tri.estimatedPoint.lat
                                targetLon = tri.estimatedPoint.lon
                                hasFix = true
                                multilatResult = MultilaterationResult(
                                    estimatedPoint = tri.estimatedPoint,
                                    confidenceKm = tri.confidenceKm
                                )
                                mapViewRef?.controller?.setZoom(zoomForConfidenceKm(tri.confidenceKm))
                                mapViewRef?.controller?.animateTo(OsmGeoPoint(targetLat, targetLon))
                            } else {
                                hasFix = false
                                errorMessage = "No se encontraron coordenadas públicas para el BSSID $cleaned."
                            }
                        }
                        .onFailure { err ->
                            hasFix = false
                            errorMessage = err.message ?: "No se pudo triangular el BSSID Wi-Fi."
                        }
                } else {
                    val bgpRes = engine.queryBgpAsn(cleaned)
                    bgpRes.onSuccess { bgp ->
                        bgpResult = bgp
                        val hasBgpCoords = bgp.latitude != 0.0 || bgp.longitude != 0.0
                        if (hasBgpCoords) {
                            targetLat = bgp.latitude
                            targetLon = bgp.longitude
                            hasFix = true
                        }

                        val mRes = engine.performMultilateration(cleaned)
                        mRes.onSuccess { multilat ->
                            multilatResult = multilat
                            if (multilat.estimatedPoint.lat != 0.0 || multilat.estimatedPoint.lon != 0.0) {
                                targetLat = multilat.estimatedPoint.lat
                                targetLon = multilat.estimatedPoint.lon
                                hasFix = true
                            }
                        }.onFailure { err ->
                            if (!hasBgpCoords) {
                                errorMessage = err.message ?: "No se pudo completar la multilateración RTT."
                            }
                        }

                        if (hasFix) {
                            val effectiveKm = multilatResult?.confidenceKm?.takeIf { it > 0.0 }
                                ?: bgp.precisionKm
                            mapViewRef?.controller?.setZoom(zoomForConfidenceKm(effectiveKm))
                            mapViewRef?.controller?.animateTo(OsmGeoPoint(targetLat, targetLon))
                        } else if (bgp.resolutionMethod == "local_network") {
                            errorMessage = "Dirección IP privada (red local). No dispone de geolocalización pública."
                        }
                    }.onFailure { err ->
                        hasFix = false
                        errorMessage = err.message ?: "Error al consultar las fuentes GeoIP y BGP/ASN."
                    }
                }
            } catch (e: Exception) {
                hasFix = false
                errorMessage = e.message ?: "Error inesperado al comunicarse con el motor de rastreo."
            } finally {
                isLoading = false
            }
        }
    }

    // Sync when another tab (e.g. Wardriving) sends a target to RadarMapScreen
    LaunchedEffect(activeTarget, autoScanNonce) {
        if (activeTarget.isNotBlank() && activeTarget != targetInput) {
            targetInput = activeTarget
        }
        if (autoScanNonce > 0 && activeTarget.isNotBlank()) {
            executeTacticalScan(activeTarget)
        }
    }

    // Cleanly manage OsmDroid MapView lifecycle
    DisposableEffect(Unit) {
        onDispose {
            mapViewRef?.onPause()
            mapViewRef?.onDetach()
            mapViewRef = null
        }
    }

    val effectiveConfidenceKm = remember(bgpResult, multilatResult, wifiResult) {
        multilatResult?.confidenceKm?.takeIf { it > 0.0 }
            ?: bgpResult?.precisionKm?.takeIf { it > 0.0 }
            ?: wifiResult?.confidenceKm?.takeIf { it > 0.0 }
            ?: 0.0
    }
    val precisionMeta = remember(bgpResult, effectiveConfidenceKm) {
        describePrecision(bgpResult, effectiveConfidenceKm)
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
                    text = "Radar Geoespacial",
                    style = MaterialTheme.typography.displayMedium,
                    color = CyberColors.PureWhite
                )
                Text(
                    text = "Localización multi-fuente de IPv4 y puntos Wi-Fi",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberColors.TextMuted
                )
            }
            val (statusText, statusColor) = when {
                isLoading -> "Rastreando" to CyberColors.WarningAmber
                errorMessage != null -> "Error" to CyberColors.AlertCrimson
                hasFix -> "Ubicado" to CyberColors.MatrixGreen
                else -> "Listo" to CyberColors.TacticalCrimson
            }
            StatusBadge(label = statusText, accentColor = statusColor)
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Search Bar ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = targetInput,
                onValueChange = {
                    targetInput = it
                    if (errorMessage != null) errorMessage = null
                },
                label = { Text("IPv4 o BSSID Wi-Fi", color = CyberColors.TextSecondary) },
                placeholder = {
                    Text(
                        "Ej. 138.100.1.1 o aa:bb:cc:dd:ee:ff",
                        color = CyberColors.TextMuted,
                        fontSize = 13.sp
                    )
                },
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
                    if (targetInput.isNotEmpty()) {
                        IconButton(onClick = { targetInput = "" }) {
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
                keyboardActions = KeyboardActions(onSearch = { executeTacticalScan(targetInput) })
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { executeTacticalScan(targetInput) },
                enabled = !isLoading && targetInput.isNotBlank(),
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
                        text = "Rastrear",
                        style = MaterialTheme.typography.labelLarge.copy(color = CyberColors.PureWhite)
                    )
                }
            }
        }

        // Auto-detected input type helper line
        if (targetInput.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            val (kindLabel, kindColor) = when (inputKind) {
                TargetInputKind.IPV4 -> "Detectado: Dirección IPv4 (GeoIP multi-fuente + BGP/PTR + RTT)" to CyberColors.MatrixGreen
                TargetInputKind.BSSID -> "Detectado: MAC Wi-Fi / BSSID (Triangulación 802.11)" to CyberColors.CyberCyan
                TargetInputKind.INVALID -> "Introduce una IPv4 válida (x.x.x.x) o BSSID (xx:xx:xx:xx:xx:xx)" to CyberColors.WarningAmber
                TargetInputKind.EMPTY -> "" to CyberColors.TextMuted
            }
            Text(
                text = kindLabel,
                style = MaterialTheme.typography.bodySmall.copy(color = kindColor),
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // --- Recent History & Quick Presets ---
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (recentTargets.isNotEmpty()) {
                items(recentTargets) { recent ->
                    TargetChip(
                        title = "Reciente",
                        value = recent,
                        isSelected = scannedTarget == recent,
                        accentColor = CyberColors.TacticalCrimson,
                        onClick = { executeTacticalScan(recent) }
                    )
                }
            }
            items(DEFAULT_PRESETS) { preset ->
                if (preset.target !in recentTargets) {
                    TargetChip(
                        title = preset.label,
                        value = preset.target,
                        isSelected = scannedTarget == preset.target,
                        accentColor = CyberColors.SurfaceBorder,
                        onClick = { executeTacticalScan(preset.target) }
                    )
                }
            }
        }

        if (errorMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            ErrorBanner(
                message = errorMessage!!,
                onRetry = if (targetInput.isNotBlank()) ({ executeTacticalScan(targetInput) }) else null
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Interactive OsmDroid Map with Controls ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = 1.5.dp,
                    color = if (hasFix) CyberColors.TacticalCrimson else CyberColors.SurfaceBorder,
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                        controller.setZoom(6.0)
                        controller.setCenter(OsmGeoPoint(targetLat, targetLon))
                        onResume()
                        mapViewRef = this
                    }
                },
                update = { mapView ->
                    mapView.overlays.clear()
                    if (hasFix) {
                        val centerPoint = OsmGeoPoint(targetLat, targetLon)

                        if (effectiveConfidenceKm > 0.0) {
                            val circleColor = precisionMeta.color
                            val circle = Polygon(mapView).apply {
                                val radiusMeters = (effectiveConfidenceKm * 1000.0).coerceAtLeast(150.0)
                                points = Polygon.pointsAsCircle(centerPoint, radiusMeters)
                                fillPaint.color = circleColor.copy(alpha = 0.16f).toArgb()
                                outlinePaint.color = circleColor.toArgb()
                                outlinePaint.strokeWidth = 3f
                            }
                            mapView.overlays.add(circle)
                        }

                        val marker = Marker(mapView).apply {
                            position = centerPoint
                            title = bgpResult?.facility?.ifBlank { null }
                                ?: bgpResult?.city?.ifBlank { null }
                                ?: wifiResult?.streetAddress?.ifBlank { null }
                                ?: "Objetivo: ${scannedTarget.orEmpty()}"
                            snippet = String.format(
                                Locale.US,
                                "%.5f, %.5f (±%.1f km)",
                                targetLat,
                                targetLon,
                                effectiveConfidenceKm
                            )
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                        mapView.overlays.add(marker)
                    }
                    mapView.invalidate()
                },
                modifier = Modifier.fillMaxSize()
            )

            // Top-left floating coordinate readout when a fix exists
            if (hasFix) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CyberColors.VoidBlack.copy(alpha = 0.85f))
                        .border(1.dp, CyberColors.SurfaceBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = precisionMeta.color,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = String.format(Locale.US, "%.4f, %.4f", targetLat, targetLon),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = CyberColors.PureWhite,
                            fontSize = 11.sp
                        )
                    )
                    if (effectiveConfidenceKm > 0.0) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = String.format(Locale.US, "±%.1f km", effectiveConfidenceKm),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = precisionMeta.color,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
            }

            // Right-side floating map controls (+, −, Recenter)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MapControlButton(
                    contentDescription = "Acercar mapa",
                    onClick = { mapViewRef?.controller?.zoomIn() }
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Acercar",
                        tint = CyberColors.PureWhite,
                        modifier = Modifier.size(18.dp)
                    )
                }
                MapControlButton(
                    contentDescription = "Alejar mapa",
                    onClick = { mapViewRef?.controller?.zoomOut() }
                ) {
                    Text(
                        text = "−",
                        color = CyberColors.PureWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (hasFix) {
                    MapControlButton(
                        contentDescription = "Centrar en objetivo",
                        borderColor = CyberColors.TacticalCrimson,
                        onClick = {
                            mapViewRef?.controller?.setZoom(zoomForConfidenceKm(effectiveConfidenceKm))
                            mapViewRef?.controller?.animateTo(OsmGeoPoint(targetLat, targetLon))
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = "Centrar",
                            tint = CyberColors.TacticalCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // --- Dynamic Result / Loading / Empty Section ---
        when {
            isLoading -> {
                LoadingStateCard(
                    title = "Analizando ${scannedTarget.orEmpty()}...",
                    subtitle = "Consultando consenso GeoIP multi-fuente, BGP/ASN, DNS inverso y latencia RTT."
                )
            }

            !hasFix && bgpResult == null && wifiResult == null -> {
                EmptyStateCard(
                    title = "Listo para localizar un objetivo",
                    description = "Introduce una IPv4 o una dirección MAC Wi-Fi (BSSID) arriba, o pulsa cualquiera de los ejemplos rápidos para ver su ubicación, central y consenso de fuentes."
                )
            }

            else -> {
                // --- Primary Location Summary Card ---
                TacticalCard(borderColor = CyberColors.TacticalCrimson.copy(alpha = 0.7f)) {
                    val locationHeadline = when {
                        wifiResult != null -> wifiResult!!.streetAddress.ifBlank { "Punto de acceso Wi-Fi localizado" }
                        bgpResult != null -> listOfNotNull(
                            bgpResult!!.city.ifBlank { null },
                            bgpResult!!.region.ifBlank { null },
                            bgpResult!!.country.ifBlank { bgpResult!!.countryCode.ifBlank { null } }
                        ).distinct().joinToString(", ").ifBlank { "Ubicación estimada" }
                        else -> "Objetivo localizado"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = locationHeadline,
                                style = MaterialTheme.typography.titleLarge,
                                color = CyberColors.PureWhite
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = precisionMeta.methodTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = CyberColors.TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusBadge(
                            label = precisionMeta.badgeLabel,
                            accentColor = precisionMeta.color
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = precisionMeta.explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = CyberColors.TextMuted
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = CyberColors.SurfaceBorder.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(6.dp))

                    // Coordinates & Quick Actions Bar
                    if (hasFix) {
                        val coordsString = String.format(Locale.US, "%.5f, %.5f", targetLat, targetLon)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(CyberColors.SurfaceElevated)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "COORDENADAS ESTIMADAS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberColors.TextMuted
                                )
                                Text(
                                    text = coordsString,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = CyberColors.PureWhite,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                            Text(
                                text = if (copiedFeedback) "✓ Copiado" else "Copiar",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = if (copiedFeedback) CyberColors.MatrixGreen else CyberColors.PureWhite,
                                    fontSize = 12.sp
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CyberColors.TacticalRed.copy(alpha = if (copiedFeedback) 0.2f else 0.9f))
                                    .clickable {
                                        clipboardManager.setText(AnnotatedString(coordsString))
                                        copiedFeedback = true
                                        coroutineScope.launch {
                                            delay(2000)
                                            copiedFeedback = false
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Key-Value Forensic Details (only real data!)
                    KeyValueRow("Objetivo", scannedTarget.orEmpty(), monospaceValue = true)

                    if (effectiveConfidenceKm > 0.0) {
                        KeyValueRow(
                            label = "Radio de precisión",
                            value = String.format(Locale.US, "± %.1f km", effectiveConfidenceKm),
                            monospaceValue = true,
                            valueColor = precisionMeta.color
                        )
                    }

                    bgpResult?.let { bgp ->
                        if (bgp.facility.isNotBlank()) {
                            KeyValueRow("Central / Instalación", bgp.facility)
                        }
                        val orgDisplay = bgp.asOrg.ifBlank { bgp.isp }.ifBlank { "No disponible" }
                        val asnDisplay = if (bgp.asn > 0) "AS${bgp.asn} · $orgDisplay" else orgDisplay
                        KeyValueRow("Operador / ASN", asnDisplay)

                        if (bgp.hostname.isNotBlank()) {
                            KeyValueRow("DNS inverso (PTR)", bgp.hostname, monospaceValue = true)
                        }
                        if (bgp.zip.isNotBlank()) {
                            KeyValueRow("Código postal", bgp.zip, monospaceValue = true)
                        }
                        if (bgp.sourcesAgreed > 0 || bgp.geoSources.isNotEmpty()) {
                            val totalSources = bgp.geoSources.size.coerceAtLeast(bgp.sourcesAgreed)
                            val spreadPart = if (bgp.sourceSpreadKm > 0.0) {
                                String.format(Locale.US, " · dispersión %.1f km", bgp.sourceSpreadKm)
                            } else ""
                            KeyValueRow(
                                label = "Consenso fuentes",
                                value = "${bgp.sourcesAgreed} de $totalSources fuentes$spreadPart"
                            )
                        }

                        val flags = buildList {
                            if (bgp.isAnycast) add("Anycast")
                            if (bgp.isVpn) add("VPN")
                            if (bgp.isProxy) add("Proxy")
                            if (bgp.isTorExit) add("Tor")
                            if (bgp.isCloud) add("Cloud/Hosting")
                        }
                        KeyValueRow(
                            label = "Tipo de conexión",
                            value = if (flags.isEmpty()) "Directa / Estándar" else flags.joinToString(" · "),
                            valueColor = if (bgp.isVpn || bgp.isProxy || bgp.isTorExit) CyberColors.WarningAmber else CyberColors.MatrixGreen,
                            showDivider = false
                        )
                    }

                    wifiResult?.let { tri ->
                        KeyValueRow(
                            label = "Balizas resueltas",
                            value = "${tri.resolvedCount} de ${tri.totalBeacons}",
                            monospaceValue = true,
                            showDivider = false
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Action Buttons Row: Google Maps + Share Report
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val uri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$targetLat,$targetLon")
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            },
                            enabled = hasFix,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberColors.TacticalRed,
                                contentColor = CyberColors.PureWhite
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Google Maps ↗",
                                style = MaterialTheme.typography.labelLarge.copy(color = CyberColors.PureWhite)
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val report = buildShareReport(
                                    target = scannedTarget.orEmpty(),
                                    lat = targetLat,
                                    lon = targetLon,
                                    confidenceKm = effectiveConfidenceKm,
                                    bgp = bgpResult,
                                    precisionLabel = precisionMeta.badgeLabel
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Informe Rastreador: ${scannedTarget.orEmpty()}")
                                    putExtra(Intent.EXTRA_TEXT, report)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Compartir informe"))
                            },
                            enabled = hasFix,
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, CyberColors.TacticalCrimson),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = CyberColors.SurfaceElevated,
                                contentColor = CyberColors.PureWhite
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = CyberColors.PureWhite,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Compartir",
                                style = MaterialTheme.typography.labelLarge.copy(color = CyberColors.PureWhite)
                            )
                        }
                    }

                    // Shortcut to Network Intel tab when target is an IPv4
                    if (bgpResult != null && scannedTarget != null && classifyTargetInput(scannedTarget!!) == TargetInputKind.IPV4) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onOpenNetworkIntel(scannedTarget!!) },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, CyberColors.SurfaceBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = CyberColors.VoidBlack,
                                contentColor = CyberColors.PureWhite
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Auditar BGP, VPN e IP-ID en Intel de Red →",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = CyberColors.PureWhite,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }
                }

                // --- Expandable Forensic Evidence & Multi-Source Transparency ---
                val sources = bgpResult?.geoSources.orEmpty()
                val indicators = bgpResult?.indicators.orEmpty()
                val landmarks = multilatResult?.usedLandmarks.orEmpty()
                val totalEvidence = sources.size + indicators.size + landmarks.size

                if (totalEvidence > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    TacticalCard(borderColor = CyberColors.SurfaceBorder) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { evidenceExpanded = !evidenceExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeader(
                                title = "Fuentes y Evidencia Forense",
                                subtitle = "${sources.size} fuentes GeoIP · ${indicators.size} indicadores · ${landmarks.size} nodos RTT",
                                accentColor = CyberColors.TacticalRuby,
                                trailing = {
                                    Icon(
                                        imageVector = if (evidenceExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (evidenceExpanded) "Contraer" else "Expandir",
                                        tint = CyberColors.PureWhite
                                    )
                                }
                            )
                        }

                        AnimatedVisibility(visible = evidenceExpanded) {
                            Column(modifier = Modifier.padding(top = 12.dp)) {
                                if (sources.isNotEmpty()) {
                                    Text(
                                        text = "FUENTES GEOIP CONSULTADAS",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberColors.TextSecondary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    sources.forEach { vote ->
                                        GeoSourceRow(vote)
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                }

                                if (indicators.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "INDICADORES FORENSES",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberColors.TextSecondary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    indicators.forEach { indicator ->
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
                                                text = indicator,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = CyberColors.TextPrimary
                                            )
                                        }
                                    }
                                }

                                if (landmarks.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "NODOS DE REFERENCIA RTT (MULTILATERACIÓN)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberColors.TextSecondary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    landmarks.forEach { lm ->
                                        KeyValueRow(
                                            label = "${lm.name} (${lm.city})",
                                            value = String.format(Locale.US, "%.1f ms · ≤ %.0f km", lm.minRttMs, lm.maxRadiusKm),
                                            monospaceValue = true
                                        )
                                    }
                                }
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
private fun TargetChip(
    title: String,
    value: String,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) CyberColors.TacticalRed else CyberColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (isSelected) CyberColors.TacticalCrimson else accentColor,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (isSelected) CyberColors.PureWhite.copy(alpha = 0.85f) else CyberColors.TextMuted,
                fontSize = 9.sp
            ),
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                color = CyberColors.PureWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun MapControlButton(
    contentDescription: String,
    borderColor: Color = CyberColors.SurfaceBorder,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(CyberColors.VoidBlack.copy(alpha = 0.88f))
            .border(1.dp, borderColor, CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun GeoSourceRow(vote: GeoSourceVote) {
    val badgeColor = if (vote.inlier) CyberColors.MatrixGreen else CyberColors.AlertCrimson
    val badgeText = if (vote.inlier) "ACUERDO" else "ATÍPICA"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CyberColors.SurfaceElevated)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = vote.source.ifBlank { "Fuente GeoIP" },
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = CyberColors.PureWhite,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val loc = listOfNotNull(vote.city.ifBlank { null }, vote.countryCode.ifBlank { null }).joinToString(", ")
            Text(
                text = String.format(
                    Locale.US,
                    "%s · %.3f, %.3f",
                    loc.ifBlank { "Sin ciudad" },
                    vote.lat,
                    vote.lon
                ),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    color = CyberColors.TextSecondary
                )
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        StatusBadge(label = badgeText, accentColor = badgeColor)
    }
}

private fun buildShareReport(
    target: String,
    lat: Double,
    lon: Double,
    confidenceKm: Double,
    bgp: BgpAsnResult?,
    precisionLabel: String
): String = buildString {
    appendLine("=== Informe Rastreador Mobile ===")
    appendLine("Objetivo: $target")
    appendLine(String.format(Locale.US, "Coordenadas: %.5f, %.5f (±%.1f km)", lat, lon, confidenceKm))
    appendLine("Precisión: $precisionLabel")
    bgp?.let {
        val loc = listOfNotNull(it.city.ifBlank { null }, it.region.ifBlank { null }, it.country.ifBlank { null }).joinToString(", ")
        if (loc.isNotBlank()) appendLine("Ubicación: $loc")
        if (it.facility.isNotBlank()) appendLine("Instalación / Central: ${it.facility}")
        if (it.asn > 0) appendLine("ASN: AS${it.asn} (${it.asOrg.ifBlank { it.isp }})")
        if (it.hostname.isNotBlank()) appendLine("PTR: ${it.hostname}")
        if (it.sourcesAgreed > 0) appendLine("Consenso: ${it.sourcesAgreed} fuentes")
    }
    appendLine("Google Maps: https://www.google.com/maps/search/?api=1&query=$lat,$lon")
}

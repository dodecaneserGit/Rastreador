package com.dodecaneser.rastreador.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.dodecaneser.rastreador.core.GoBridgeImpl
import com.dodecaneser.rastreador.core.RastreadorCoreEngine
import com.dodecaneser.rastreador.ui.components.TacticalBottomNavigationBar
import com.dodecaneser.rastreador.ui.components.TacticalTab
import com.dodecaneser.rastreador.ui.components.TargetInputKind
import com.dodecaneser.rastreador.ui.components.classifyTargetInput
import com.dodecaneser.rastreador.ui.screens.NetworkIntelScreen
import com.dodecaneser.rastreador.ui.screens.RadarMapScreen
import com.dodecaneser.rastreador.ui.screens.WardrivingScreen
import com.dodecaneser.rastreador.ui.theme.CyberColors

@Composable
fun MainTacticalApp(
    engine: RastreadorCoreEngine = remember { GoBridgeImpl() }
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(TacticalTab.RADAR_MAP) }

    // Shared cross-tab target state
    var activeTarget by remember { mutableStateOf("") }
    var activeIp by remember { mutableStateOf("") }
    var recentTargets by remember { mutableStateOf<List<String>>(emptyList()) }
    var radarScanNonce by remember { mutableIntStateOf(0) }
    var intelAuditNonce by remember { mutableIntStateOf(0) }

    fun recordTarget(target: String) {
        val cleaned = target.trim()
        if (cleaned.isEmpty()) return
        activeTarget = cleaned
        if (classifyTargetInput(cleaned) == TargetInputKind.IPV4) {
            activeIp = cleaned
        }
        recentTargets = (listOf(cleaned) + recentTargets.filterNot { it == cleaned }).take(6)
    }

    // Runtime permissions for Location, Wi-Fi & Notifications
    val permissionsToRequest = remember {
        mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        // Permission results handled gracefully in WardrivingScreen
    }

    fun requestRequiredPermissions() {
        val needsRequest = permissionsToRequest.any {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needsRequest) {
            permissionLauncher.launch(permissionsToRequest)
        }
    }

    LaunchedEffect(Unit) {
        requestRequiredPermissions()
    }

    Scaffold(
        bottomBar = {
            TacticalBottomNavigationBar(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it }
            )
        },
        containerColor = CyberColors.VoidBlack
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CyberColors.VoidBlack)
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            when (selectedTab) {
                TacticalTab.RADAR_MAP -> RadarMapScreen(
                    engine = engine,
                    activeTarget = activeTarget,
                    autoScanNonce = radarScanNonce,
                    recentTargets = recentTargets,
                    onTargetCommitted = { recordTarget(it) },
                    onOpenNetworkIntel = { ip ->
                        recordTarget(ip)
                        intelAuditNonce++
                        selectedTab = TacticalTab.INTEL
                    }
                )

                TacticalTab.WARDRIVING -> WardrivingScreen(
                    onTriangulateBssid = { bssid ->
                        recordTarget(bssid)
                        radarScanNonce++
                        selectedTab = TacticalTab.RADAR_MAP
                    },
                    onRequestPermissions = { requestRequiredPermissions() }
                )

                TacticalTab.INTEL -> NetworkIntelScreen(
                    engine = engine,
                    activeIp = activeIp,
                    autoAuditNonce = intelAuditNonce,
                    onIpCommitted = { recordTarget(it) },
                    onOpenInRadar = { ip ->
                        recordTarget(ip)
                        radarScanNonce++
                        selectedTab = TacticalTab.RADAR_MAP
                    }
                )
            }
        }
    }
}

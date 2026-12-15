package com.dodecaneser.rastreador.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dodecaneser.rastreador.ui.theme.CyberColors

enum class TacticalTab(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    RADAR_MAP("Mapa Radar", "IP · Wi-Fi", Icons.Default.Place),
    WARDRIVING("Escáner Wi-Fi", "Wardriving", Icons.Default.Search),
    INTEL("Intel de Red", "BGP · VPN", Icons.Default.Info)
}

@Composable
fun TacticalBottomNavigationBar(
    selectedTab: TacticalTab,
    onTabSelected: (TacticalTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CyberColors.SurfaceDark)
    ) {
        HorizontalDivider(color = CyberColors.SurfaceBorder, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TacticalTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val containerColor = if (isSelected) CyberColors.TacticalRed else Color.Transparent
                val contentColor = if (isSelected) CyberColors.PureWhite else CyberColors.TextSecondary
                val subColor = if (isSelected) CyberColors.PureWhite.copy(alpha = 0.85f) else CyberColors.TextMuted

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(containerColor)
                        .clickable { onTabSelected(tab) }
                        .padding(vertical = 8.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.title,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = contentColor,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = tab.subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = subColor,
                            fontSize = 9.sp
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

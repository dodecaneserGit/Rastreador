package com.dodecaneser.rastreador.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * CyberColors: High-contrast tactical dark palette with crisp red accents
 * and pure white primary text for optimal readability in field operations.
 */
object CyberColors {
    // Void & Surface Foundations
    val VoidBlack       = Color(0xFF070A10) // Deep dark void background
    val SurfaceDark     = Color(0xFF0F1624) // Primary panel / card surface
    val SurfaceElevated = Color(0xFF182236) // Elevated controls, chips & inputs
    val SurfaceBorder   = Color(0xFF2B3A54) // Crisp subtle card borders
    val SurfaceGrid     = Color(0x1AFF2A4B) // Holographic gridline overlay (10% red)

    // Tactical Red Accents (Primary Theme)
    val TacticalRed     = Color(0xFFE50914) // Primary action buttons (high-visibility red)
    val TacticalCrimson = Color(0xFFFF2A4B) // Active borders, accents, section titles
    val TacticalRuby    = Color(0xFFFF4D6D) // Secondary highlights, radar pulses
    val AlertCrimson    = Color(0xFFDC2626) // Errors, warnings & stop triggers

    // Semantic Status Indicators
    val MatrixGreen     = Color(0xFF10B981) // High accuracy, GPS lock, direct connection
    val CyberCyan       = Color(0xFF38BDF8) // Subtle secondary telemetry accent
    val WarningAmber    = Color(0xFFF59E0B) // Medium accuracy, Anycast, caution states
    val HazardPink      = Color(0xFFFF0055) // Critical alerts

    // Translucent Status Badge Backgrounds
    val BadgeRedBg      = Color(0x2EE50914)
    val BadgeGreenBg    = Color(0x2610B981)
    val BadgeAmberBg    = Color(0x26F59E0B)
    val BadgeNeutralBg  = Color(0xFF1E293B)

    // High-Contrast Text Hierarchy
    val PureWhite       = Color(0xFFFFFFFF) // Maximum contrast for buttons & primary data
    val TextPrimary     = Color(0xFFF8FAFC) // Primary readable text
    val TextSecondary   = Color(0xFFCBD5E1) // Metric labels & subtitles
    val TextMuted       = Color(0xFF8896AB) // Helper text & inactive labels
    val TextGreenGlow   = Color(0xFF10B981) // Positive status text
}

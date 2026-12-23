package com.spatialos.engine.diagnostics.overlay

/**
 * Visual configuration for the real-time on-screen diagnostics HUD overlay.
 */
data class DiagnosticsConfig(
    val enabled: Boolean = true,
    val showFps: Boolean = true,
    val showTrackingQuality: Boolean = true,
    val showSurfaceCounts: Boolean = true,
    val showHandTracking: Boolean = true,
    val textColor: Int = 0xFF00FF88.toInt(),
    val textSizePx: Float = 38f,
    val paddingPx: Float = 24f,
    val backgroundColor: Int = 0x88000000.toInt()
)

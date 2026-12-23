package com.spatialos.engine.diagnostics.overlay

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import com.spatialos.engine.diagnostics.metrics.MetricsSnapshot

/**
 * Renders a lightweight real-time diagnostic telemetry HUD directly onto an Android Canvas.
 */
class OverlayDiagnosticsRenderer(
    private val config: DiagnosticsConfig = DiagnosticsConfig()
) {
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = config.textColor
        textSize = config.textSizePx
        typeface = Typeface.MONOSPACE
        setShadowLayer(4f, 2f, 2f, 0xFF000000.toInt())
    }

    private val bgPaint = Paint().apply {
        color = config.backgroundColor
        style = Paint.Style.FILL
    }

    private val bgRect = Rect()

    /**
     * Draws the metrics HUD onto the target canvas.
     */
    fun draw(canvas: Canvas, metrics: MetricsSnapshot) {
        if (!config.enabled) return

        val lines = mutableListOf<String>()

        if (config.showFps) {
            val fpsFormatted = String.format(java.util.Locale.US, "%.1f", metrics.fps)
            val msFormatted = String.format(java.util.Locale.US, "%.1f", metrics.frameTimeMs)
            lines.add("FPS: $fpsFormatted ($msFormatted ms)")
        }

        if (config.showTrackingQuality) {
            lines.add("TRACKING: ${metrics.trackingQuality.name}")
        }

        if (config.showSurfaceCounts) {
            lines.add("PLANES: ${metrics.activePlaneCount} | ANCHORS: ${metrics.activeAnchorCount}")
        }

        if (config.showHandTracking) {
            val confFormatted = String.format(java.util.Locale.US, "%.2f", metrics.handTrackingConfidence)
            lines.add("HAND CONF: $confFormatted")
        }

        if (lines.isEmpty()) return

        val x = config.paddingPx
        var y = config.paddingPx + config.textSizePx
        val lineHeight = config.textSizePx * 1.35f

        // Calculate background dimensions
        var maxWidth = 0f
        for (line in lines) {
            val w = textPaint.measureText(line)
            if (w > maxWidth) maxWidth = w
        }

        val totalHeight = lines.size * lineHeight
        bgRect.set(
            (x - 12f).toInt(),
            (config.paddingPx - 8f).toInt(),
            (x + maxWidth + 16f).toInt(),
            (config.paddingPx + totalHeight + 12f).toInt()
        )

        canvas.drawRect(bgRect, bgPaint)

        for (line in lines) {
            canvas.drawText(line, x, y, textPaint)
            y += lineHeight
        }
    }
}

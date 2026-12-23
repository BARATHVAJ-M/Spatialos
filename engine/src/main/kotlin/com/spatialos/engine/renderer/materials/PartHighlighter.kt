package com.spatialos.engine.renderer.materials

import com.google.android.filament.MaterialInstance
import com.spatialos.engine.diagnostics.logging.EngineLogger

/**
 * Modifies Filament [MaterialInstance] parameters to render a glowing holographic
 * highlight effect on selected 3D model parts.
 */
class PartHighlighter {

    private val logTag = "PartHighlighter"

    /**
     * Applies an emissive color tint and glow intensity to [materialInstance].
     */
    fun highlightPart(
        materialInstance: MaterialInstance,
        colorRgb: FloatArray = floatArrayOf(0.0f, 0.8f, 1.0f),
        intensity: Float = 2.0f
    ) {
        try {
            val r = colorRgb.getOrElse(0) { 0.0f }
            val g = colorRgb.getOrElse(1) { 0.8f }
            val b = colorRgb.getOrElse(2) { 1.0f }

            materialInstance.setParameter("emissiveColor", r, g, b)
            materialInstance.setParameter("emissiveIntensity", intensity)
            EngineLogger.d(logTag) { "Applied highlight (r=$r, g=$g, b=$b, intensity=$intensity)" }
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Could not set highlight parameter on MaterialInstance", t)
        }
    }

    /**
     * Clears any emissive highlight from [materialInstance].
     */
    fun clearHighlight(materialInstance: MaterialInstance) {
        try {
            materialInstance.setParameter("emissiveColor", 0.0f, 0.0f, 0.0f)
            materialInstance.setParameter("emissiveIntensity", 0.0f)
            EngineLogger.d(logTag) { "Cleared highlight" }
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Could not reset highlight parameters", t)
        }
    }
}

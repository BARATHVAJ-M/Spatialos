package com.spatialos.engine.renderer.presentation

import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.core.types.PresentationMode
import com.spatialos.engine.diagnostics.logging.EngineLogger

/**
 * Manages the visual presentation mode (Handheld Phone AR vs. Dual-Eye Stereo Viewer)
 * and calculates exact viewport boundaries and optical eye offsets.
 *
 * @param defaultMode The initial boot mode (defaults to [PresentationMode.HANDHELD_PHONE]).
 * @param ipdMeters Standard Interpupillary Distance in meters for stereo mode (defaults to 0.064m / 64mm).
 */
class PresentationManager(
    defaultMode: PresentationMode = PresentationMode.HANDHELD_PHONE,
    var ipdMeters: Float = 0.064f
) {
    private val logTag = "PresentationManager"

    var mode: PresentationMode = defaultMode
        private set

    /** Listener callback invoked whenever the presentation mode transitions. */
    var onModeChanged: ((PresentationMode) -> Unit)? = null

    /**
     * Whether the engine is currently rendering in single-screen handheld AR mode.
     */
    val isHandheld: Boolean
        get() = mode == PresentationMode.HANDHELD_PHONE

    /**
     * Switches to the specified presentation mode.
     */
    fun setMode(newMode: PresentationMode) {
        if (mode == newMode) return
        EngineLogger.i(logTag, "Switching PresentationMode: $mode -> $newMode")
        mode = newMode
        onModeChanged?.invoke(newMode)
    }

    /**
     * Toggles between [PresentationMode.HANDHELD_PHONE] and [PresentationMode.STEREO_VIEWER].
     */
    fun toggleMode(): PresentationMode {
        val next = if (mode == PresentationMode.HANDHELD_PHONE) {
            PresentationMode.STEREO_VIEWER
        } else {
            PresentationMode.HANDHELD_PHONE
        }
        setMode(next)
        return next
    }

    /**
     * Viewport configuration representing pixel bounds (x, y, width, height).
     */
    data class ViewportRect(val x: Int, val y: Int, val width: Int, val height: Int)

    /**
     * Computes the viewport rectangle for the full display (Handheld mode).
     */
    fun getHandheldViewport(screenWidth: Int, screenHeight: Int): ViewportRect {
        return ViewportRect(0, 0, screenWidth, screenHeight)
    }

    /**
     * Computes the left-eye viewport rectangle (Stereo mode).
     */
    fun getLeftEyeViewport(screenWidth: Int, screenHeight: Int): ViewportRect {
        return ViewportRect(0, 0, screenWidth / 2, screenHeight)
    }

    /**
     * Computes the right-eye viewport rectangle (Stereo mode).
     */
    fun getRightEyeViewport(screenWidth: Int, screenHeight: Int): ViewportRect {
        val halfWidth = screenWidth / 2
        return ViewportRect(halfWidth, 0, halfWidth, screenHeight)
    }

    /**
     * Returns the horizontal eye translation offset in head coordinates.
     *
     * In [PresentationMode.HANDHELD_PHONE], both eyes sit at (0, 0, 0) so virtual 3D
     * content aligns perfectly with the single flat camera passthrough feed.
     * In [PresentationMode.STEREO_VIEWER], eyes are separated by half the IPD.
     */
    fun getEyeOffset(isLeftEye: Boolean): Vector3f {
        return when (mode) {
            PresentationMode.HANDHELD_PHONE -> Vector3f.ZERO
            PresentationMode.STEREO_VIEWER -> {
                val halfIpd = ipdMeters / 2.0f
                if (isLeftEye) Vector3f(-halfIpd, 0f, 0f) else Vector3f(halfIpd, 0f, 0f)
            }
        }
    }
}

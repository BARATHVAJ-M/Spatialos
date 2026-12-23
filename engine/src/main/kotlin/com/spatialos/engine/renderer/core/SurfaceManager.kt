package com.spatialos.engine.renderer.core

import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.spatialos.engine.diagnostics.logging.EngineLogger

/**
 * Manages the Android [SurfaceView] lifecycle, listening for surface creation,
 * dimensions changes, and destruction to synchronize the Filament SwapChain.
 */
class SurfaceManager(
    private val onSurfaceAvailable: (surface: Surface, width: Int, height: Int) -> Unit,
    private val onSurfaceResized: (width: Int, height: Int) -> Unit,
    private val onSurfaceDestroyed: () -> Unit
) : SurfaceHolder.Callback {

    private val logTag = "SurfaceManager"
    private var attachedView: SurfaceView? = null

    /**
     * Attaches this manager as the callback handler for [surfaceView].
     */
    fun attach(surfaceView: SurfaceView) {
        attachedView = surfaceView
        surfaceView.holder.addCallback(this)
        EngineLogger.d(logTag) { "Attached to SurfaceView" }
    }

    /**
     * Detaches this manager from the current SurfaceView.
     */
    fun detach() {
        attachedView?.holder?.removeCallback(this)
        attachedView = null
        EngineLogger.d(logTag) { "Detached from SurfaceView" }
    }

    private var isSurfaceCreated = false

    override fun surfaceCreated(holder: SurfaceHolder) {
        EngineLogger.i(logTag, "Surface created")
        isSurfaceCreated = true
        val surface = holder.surface
        if (surface.isValid) {
            val rect = holder.surfaceFrame
            val width = rect.width()
            val height = rect.height()
            if (width > 0 && height > 0) {
                onSurfaceAvailable(surface, width, height)
            } else {
                EngineLogger.d(logTag) { "Surface dimensions not yet measured; waiting for surfaceChanged" }
            }
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        EngineLogger.d(logTag) { "Surface resized: width=$width, height=$height, format=$format" }
        val surface = holder.surface
        if (surface.isValid && width > 0 && height > 0) {
            onSurfaceAvailable(surface, width, height)
            onSurfaceResized(width, height)
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        EngineLogger.i(logTag, "Surface destroyed; releasing GPU swapchain")
        isSurfaceCreated = false
        onSurfaceDestroyed()
    }
}

package com.spatialos.engine.bridge.engine

import com.spatialos.engine.core.error.EngineResult

/**
 * Standard lifecycle interface governing engine initialization, execution, pause,
 * surface resizing, and final destruction.
 */
interface EngineLifecycle {

    /**
     * Initializes hardware sensors, 3D rendering context, and vision pipelines
     * on the provided display surface.
     *
     * @param surface Android Surface or SurfaceView host.
     * @param width Initial viewport width in pixels.
     * @param height Initial viewport height in pixels.
     */
    fun init(surface: Any, width: Int, height: Int): EngineResult<Unit>

    /**
     * Resumes sensor tracking and starts the continuous 60 FPS rendering ticker.
     */
    fun resume(): EngineResult<Unit>

    /**
     * Pauses the render loop and sensor updates to conserve power when backgrounded.
     */
    fun pause(): EngineResult<Unit>

    /**
     * Releases all native C++ heap buffers, GPU swapchains, and session allocations.
     */
    fun destroy()

    /**
     * Updates viewport dimensions on screen orientation or layout resize.
     */
    fun onSurfaceResized(width: Int, height: Int)
}

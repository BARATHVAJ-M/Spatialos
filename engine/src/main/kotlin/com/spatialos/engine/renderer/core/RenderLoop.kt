package com.spatialos.engine.renderer.core

import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 60 Hz frame ticker driven by Android [Choreographer].
 * Thread-safe: can be started and stopped from any background or main thread.
 * Orchestrates continuous frame updates with zero heap allocation per tick.
 */
class RenderLoop(
    private val onRenderTick: (frameTimeNanos: Long) -> Unit
) : Choreographer.FrameCallback {

    private val logTag = "RenderLoop"
    private val isRunning = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    val running: Boolean
        get() = isRunning.get()

    /**
     * Starts the continuous frame render loop (thread-safe).
     */
    fun start() {
        if (isRunning.compareAndSet(false, true)) {
            EngineLogger.i(logTag, "Starting RenderLoop on main looper")
            if (Looper.myLooper() == Looper.getMainLooper()) {
                Choreographer.getInstance().postFrameCallback(this)
            } else {
                mainHandler.post {
                    if (isRunning.get()) {
                        Choreographer.getInstance().postFrameCallback(this)
                    }
                }
            }
        }
    }

    /**
     * Halts the frame render loop (thread-safe).
     */
    fun stop() {
        if (isRunning.compareAndSet(true, false)) {
            EngineLogger.i(logTag, "Stopping RenderLoop")
            if (Looper.myLooper() == Looper.getMainLooper()) {
                Choreographer.getInstance().removeFrameCallback(this)
            } else {
                mainHandler.post {
                    Choreographer.getInstance().removeFrameCallback(this)
                }
            }
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isRunning.get()) return

        try {
            onRenderTick(frameTimeNanos)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Uncaught exception in render tick", t)
        } finally {
            if (isRunning.get()) {
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }
}

package com.spatialos.engine.sensing.depth

import android.media.Image
import com.google.ar.core.Frame
import com.google.ar.core.exceptions.DeadlineExceededException
import com.google.ar.core.exceptions.NotYetAvailableException
import com.google.ar.core.exceptions.ResourceExhaustedException
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.util.concurrent.atomic.AtomicReference

/**
 * Ingests 16-bit millimeter depth maps and confidence buffers from ARCore.
 * Provides safe fallback for hardware profiles without ToF sensors (e.g. Realme Narzo 50).
 */
class DepthFrameProvider(private val config: DepthConfig = DepthConfig()) {

    private val logTag = "DepthFrameProvider"
    private val activeDepthImage = AtomicReference<Image?>(null)
    private val activeConfidenceImage = AtomicReference<Image?>(null)

    /**
     * Safely acquires the latest depth frame from the active ARCore [frame].
     * If depth sensing is not supported on this device, returns [EngineResult.failure].
     */
    fun acquireDepthFrame(frame: Frame, isDepthSupported: Boolean): EngineResult<DepthFrame> {
        if (!isDepthSupported || config.mode == DepthMode.DISABLED) {
            EngineLogger.d(logTag) { "Depth acquisition skipped: isSupported=$isDepthSupported, mode=${config.mode}" }
            return EngineResult.failure(EngineError.CameraFrameUnavailable())
        }

        return try {
            val depthImage = if (config.mode == DepthMode.RAW) {
                frame.acquireRawDepthImage16Bits()
            } else {
                frame.acquireDepthImage16Bits()
            }

            val oldDepth = activeDepthImage.getAndSet(depthImage)
            try {
                oldDepth?.close()
            } catch (_: Throwable) {
            }

            val confidenceImage = if (config.mode == DepthMode.RAW) {
                try {
                    frame.acquireRawDepthConfidenceImage()
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }

            val oldConf = activeConfidenceImage.getAndSet(confidenceImage)
            try {
                oldConf?.close()
            } catch (_: Throwable) {
            }

            val shortBuffer = depthImage.planes[0].buffer.asShortBuffer()
            val confBuffer = confidenceImage?.planes?.get(0)?.buffer

            val depthFrame = DepthFrame(
                depthBuffer = shortBuffer,
                confidenceBuffer = confBuffer,
                width = depthImage.width,
                height = depthImage.height,
                timestampNs = depthImage.timestamp
            )

            EngineResult.success(depthFrame)
        } catch (_: NotYetAvailableException) {
            EngineLogger.d(logTag) { "Depth frame not yet available" }
            EngineResult.failure(EngineError.CameraFrameUnavailable())
        } catch (e: ResourceExhaustedException) {
            EngineLogger.e(logTag, "Depth image buffer pool exhausted", e)
            EngineResult.failure(EngineError.OutOfMemory("DepthImagePool"))
        } catch (_: DeadlineExceededException) {
            EngineLogger.d(logTag) { "Depth frame deadline exceeded" }
            EngineResult.failure(EngineError.CameraFrameUnavailable())
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Depth acquisition failed", t)
            EngineResult.failure(EngineError.CameraFrameUnavailable())
        }
    }

    /**
     * Releases any depth image buffers currently retained.
     */
    fun release() {
        val depth = activeDepthImage.getAndSet(null)
        try {
            depth?.close()
        } catch (_: Throwable) {
        }

        val conf = activeConfidenceImage.getAndSet(null)
        try {
            conf?.close()
        } catch (_: Throwable) {
        }
    }
}

package com.spatialos.engine.sensing.camera

import android.media.Image
import com.google.ar.core.Frame
import com.google.ar.core.exceptions.DeadlineExceededException
import com.google.ar.core.exceptions.NotYetAvailableException
import com.google.ar.core.exceptions.ResourceExhaustedException
import com.spatialos.engine.core.contracts.ISensingModule
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.util.concurrent.atomic.AtomicReference

/**
 * Ingests CPU camera image buffers (YUV_420_888) from ARCore Frame.
 * Manages zero-copy frame lifecycle to prevent native buffer leaks and GC stalls.
 */
class CameraFrameProvider : ISensingModule {

    private val logTag = "CameraFrameProvider"
    private val activeImage = AtomicReference<Image?>(null)

    /**
     * Safely acquires the latest camera image buffer from the active ARCore [frame].
     * Releases any previously held image before capturing a new buffer.
     */
    fun acquireCameraImage(frame: Frame): EngineResult<Image> {
        return try {
            val image = frame.acquireCameraImage()
            val old = activeImage.getAndSet(image)
            try {
                old?.close()
            } catch (_: Throwable) {
            }
            EngineResult.success(image)
        } catch (_: NotYetAvailableException) {
            EngineLogger.d(logTag) { "Camera frame not yet available" }
            EngineResult.failure(EngineError.CameraFrameUnavailable())
        } catch (e: ResourceExhaustedException) {
            EngineLogger.e(logTag, "Camera image buffer pool exhausted", e)
            EngineResult.failure(EngineError.OutOfMemory("CameraImagePool"))
        } catch (_: DeadlineExceededException) {
            EngineLogger.d(logTag) { "Camera frame deadline exceeded" }
            EngineResult.failure(EngineError.CameraFrameUnavailable())
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Camera image acquisition failed", t)
            EngineResult.failure(EngineError.CameraFrameUnavailable())
        }
    }

    /**
     * Extracts frame timing and exposure metadata from the active ARCore [frame].
     */
    fun extractMetadata(frame: Frame): FrameMetadata {
        return FrameMetadata(
            timestampNs = frame.timestamp,
            displayRotationDegrees = 0,
            exposureDurationNs = 0L,
            sensorSensitivityIso = 0,
            lensAperture = 0f
        )
    }

    /**
     * Extracts geometric pinhole intrinsics from the ARCore [frame] camera image.
     */
    fun extractIntrinsics(frame: Frame): CameraIntrinsics {
        val intrinsics = frame.camera.imageIntrinsics
        val focalLength = intrinsics.focalLength
        val principalPoint = intrinsics.principalPoint
        val dimensions = intrinsics.imageDimensions

        return CameraIntrinsics(
            focalLengthX = focalLength[0],
            focalLengthY = focalLength[1],
            principalPointX = principalPoint[0],
            principalPointY = principalPoint[1],
            imageWidth = dimensions[0],
            imageHeight = dimensions[1]
        )
    }

    override fun acquireLatestCameraFrame(): Any? {
        return activeImage.get()
    }

    override fun releaseFrame(frame: Any) {
        if (frame is Image) {
            if (activeImage.compareAndSet(frame, null)) {
                try {
                    frame.close()
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Releases all native buffers held by this provider.
     */
    fun release() {
        val image = activeImage.getAndSet(null)
        try {
            image?.close()
        } catch (_: Throwable) {
        }
    }
}

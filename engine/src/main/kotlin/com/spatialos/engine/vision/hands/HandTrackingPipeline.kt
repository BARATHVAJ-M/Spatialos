package com.spatialos.engine.vision.hands

import android.content.Context
import android.graphics.Bitmap
import android.media.Image
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.framework.image.MediaImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.ImageProcessingOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult as MpResult
import com.spatialos.engine.core.contracts.IVisionModule
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Executes asynchronous hand tracking and 21-landmark extraction using Google MediaPipe Tasks Vision.
 *
 * Runs inference on a dedicated background [HandlerThread] in [RunningMode.LIVE_STREAM].
 * Uses a drop-oldest frame throttling mechanism so neural processing never stalls the 60 FPS render loop.
 *
 * @param context Android Application or Activity context.
 * @param initialConfig Configuration tuning thresholds and model path.
 */
class HandTrackingPipeline(
    private val context: Context,
    initialConfig: HandTrackingConfig = HandTrackingConfig()
) : IVisionModule {

    private val logTag = "HandTrackingPipeline"

    var config: HandTrackingConfig = initialConfig
        private set

    private var handLandmarker: HandLandmarker? = null
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null

    private val isBusy = AtomicBoolean(false)
    private var currentInFlightImage: Image? = null
    private var lastSubmittedTimestampMs: Long = -1L

    @Volatile
    private var trackingEnabled: Boolean = true

    /** Callback invoked whenever new hand landmarks are extracted. */
    var onHandsDetected: ((List<HandLandmarkResult>) -> Unit)? = null

    /**
     * Initializes the background worker thread and loads the MediaPipe neural task graph.
     */
    override fun init(config: Any): EngineResult<Unit> {
        if (config is HandTrackingConfig) {
            this.config = config
        }

        return try {
            EngineLogger.i(logTag, "Starting VisionWorkerThread for MediaPipe hand tracking")
            val thread = HandlerThread("VisionWorkerThread", Process.THREAD_PRIORITY_MORE_FAVORABLE)
            thread.start()
            workerThread = thread
            val handler = Handler(thread.looper)
            workerHandler = handler

            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(this.config.modelAssetPath)
                .build()

            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setMinHandDetectionConfidence(this.config.minHandDetectionConfidence)
                .setMinHandPresenceConfidence(this.config.minHandPresenceConfidence)
                .setMinTrackingConfidence(this.config.minTrackingConfidence)
                .setNumHands(this.config.maxHands)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setResultListener { mpResult: MpResult, _: MPImage ->
                    try {
                        handleMediaPipeResult(mpResult)
                    } finally {
                        currentInFlightImage?.close()
                        currentInFlightImage = null
                        isBusy.set(false)
                    }
                }
                .setErrorListener { error: RuntimeException ->
                    try {
                        EngineLogger.w(logTag, "MediaPipe inference error", error)
                    } finally {
                        currentInFlightImage?.close()
                        currentInFlightImage = null
                        isBusy.set(false)
                    }
                }
                .build()

            handLandmarker = HandLandmarker.createFromOptions(context, options)
            EngineLogger.i(logTag, "MediaPipe HandLandmarker initialized successfully (${this.config.modelAssetPath})")
            EngineResult.success(Unit)
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Failed to initialize MediaPipe HandLandmarker", t)
            destroy()
            EngineResult.failure(EngineError.MediaPipeInitializationFailed(t))
        }
    }

    /**
     * True when the neural worker thread is completely idle and ready to ingest the next camera frame.
     * Guaranteed to prevent ARCore camera buffer pool starvation.
     */
    fun isReadyForFrame(): Boolean {
        return trackingEnabled && handLandmarker != null && !isBusy.get()
    }

    /**
     * Ingests a direct ARCore camera [Image] using the Gated Acquisition Protocol.
     * Applies [rotationDegrees] (defaults to 90° for standard Android portrait camera sensor orientation)
     * so MediaPipe receives an upright hand image tensor.
     */
    fun processCameraImage(image: Image, timestampNs: Long, rotationDegrees: Int = 90) {
        if (!trackingEnabled || handLandmarker == null) {
            image.close()
            return
        }

        if (!isBusy.compareAndSet(false, true)) {
            image.close()
            return
        }

        val handler = workerHandler ?: run {
            image.close()
            isBusy.set(false)
            return
        }

        currentInFlightImage = image
        val rawTimestampMs = timestampNs / 1_000_000L
        val timestampMs = maxOf(rawTimestampMs, lastSubmittedTimestampMs + 1)
        lastSubmittedTimestampMs = timestampMs

        handler.post {
            try {
                val mpImage = MediaImageBuilder(image).build()
                val imageProcessingOptions = ImageProcessingOptions.builder()
                    .setRotationDegrees(rotationDegrees)
                    .build()
                handLandmarker?.detectAsync(mpImage, imageProcessingOptions, timestampMs)
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error submitting image to HandLandmarker", t)
                currentInFlightImage?.close()
                currentInFlightImage = null
                isBusy.set(false)
            }
        }
    }

    /**
     * Submits [frameBuffer] for asynchronous inference.
     *
     * Drops frames if the neural inference worker is currently busy, ensuring zero queue latency.
     *
     * @param frameBuffer Must be [Image], [Bitmap], or [MPImage].
     * @param timestampNs Capture timestamp in nanoseconds.
     */
    override fun processFrame(frameBuffer: Any, timestampNs: Long) {
        if (frameBuffer is Image) {
            processCameraImage(frameBuffer, timestampNs)
            return
        }

        if (!trackingEnabled || handLandmarker == null) return

        // Drop-oldest rate limiter: skip frame if worker is busy processing previous frame
        if (!isBusy.compareAndSet(false, true)) {
            return
        }

        val handler = workerHandler ?: run {
            isBusy.set(false)
            return
        }

        val rawTimestampMs = timestampNs / 1_000_000L
        val timestampMs = maxOf(rawTimestampMs, lastSubmittedTimestampMs + 1)
        lastSubmittedTimestampMs = timestampMs

        handler.post {
            try {
                val mpImage: MPImage? = when (frameBuffer) {
                    is Bitmap -> BitmapImageBuilder(frameBuffer).build()
                    is MPImage -> frameBuffer
                    else -> null
                }

                if (mpImage != null && handLandmarker != null) {
                    handLandmarker?.detectAsync(mpImage, timestampMs)
                } else {
                    isBusy.set(false)
                }
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error submitting frame to HandLandmarker", t)
                isBusy.set(false)
            }
        }
    }

    override fun setTrackingEnabled(enabled: Boolean) {
        trackingEnabled = enabled
        if (!enabled) {
            isBusy.set(false)
        }
        EngineLogger.d(logTag) { "Hand tracking enabled: $enabled" }
    }

    private fun handleMediaPipeResult(mpResult: MpResult) {
        val allHandLandmarks = mpResult.landmarks()
        val allHandedness = mpResult.handedness()
        val allWorldLandmarks = if (mpResult.worldLandmarks().isNotEmpty()) mpResult.worldLandmarks() else null

        if (allHandLandmarks.isEmpty()) {
            onHandsDetected?.invoke(emptyList())
            return
        }

        val parsedResults = ArrayList<HandLandmarkResult>(allHandLandmarks.size)

        for (handIdx in allHandLandmarks.indices) {
            val rawLandmarks = allHandLandmarks[handIdx]
            if (rawLandmarks.size != 21) continue

            val landmarkList = ArrayList<Vector3f>(21)
            for (i in 0 until 21) {
                val lm = rawLandmarks[i]
                landmarkList.add(Vector3f(lm.x(), lm.y(), lm.z()))
            }

            var isRight = true
            var confidence = 0.8f
            if (handIdx < allHandedness.size && allHandedness[handIdx].isNotEmpty()) {
                val cat = allHandedness[handIdx][0]
                isRight = cat.categoryName().equals("Right", ignoreCase = true)
                confidence = cat.score()
            }

            var worldList: List<Vector3f>? = null
            if (allWorldLandmarks != null && handIdx < allWorldLandmarks.size) {
                val rawWorld = allWorldLandmarks[handIdx]
                if (rawWorld.size == 21) {
                    val wList = ArrayList<Vector3f>(21)
                    for (i in 0 until 21) {
                        val wlm = rawWorld[i]
                        wList.add(Vector3f(wlm.x(), wlm.y(), wlm.z()))
                    }
                    worldList = wList
                }
            }

            parsedResults.add(
                HandLandmarkResult(
                    handIndex = handIdx,
                    isRightHand = isRight,
                    confidence = confidence,
                    landmarks = landmarkList,
                    worldLandmarks = worldList
                )
            )
        }

        onHandsDetected?.invoke(parsedResults)
    }

    /**
     * Unloads MediaPipe neural weights and terminates the background worker thread.
     */
    override fun destroy() {
        EngineLogger.i(logTag, "Destroying HandTrackingPipeline")
        trackingEnabled = false

        try {
            currentInFlightImage?.close()
        } catch (_: Throwable) {
        } finally {
            currentInFlightImage = null
        }

        try {
            handLandmarker?.close()
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Error closing HandLandmarker", t)
        } finally {
            handLandmarker = null
        }

        workerThread?.quitSafely()
        workerThread = null
        workerHandler = null
        isBusy.set(false)
    }
}

package com.spatialos.engine.tracking.slam

import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.LightEstimate
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState as ArTrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.SessionPausedException
import com.spatialos.engine.core.contracts.ITrackingModule
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Quaternionf
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.core.types.TrackingQuality
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.platform.session.ArSessionManager
import com.spatialos.engine.tracking.anchors.AnchorManager

/**
 * Primary implementation of [ITrackingModule] managing 6-DoF Visual-Inertial Odometry (VIO).
 *
 * Responsibilities:
 * - Coordinates ARCore session update tick
 * - Extracts optical camera pose and converts to engine metric coordinates
 * - Extracts environmental lighting estimates
 * - Delegates world anchor lifecycle to [AnchorManager] (Single Responsibility Rule)
 * - Exposes raycast surface hit testing
 */
class ArTrackingEngine(
    private val sessionManager: ArSessionManager,
    val anchorManager: AnchorManager = AnchorManager(),
    val posePredictor: PosePredictor = PosePredictor()
) : ITrackingModule {

    private val logTag = "ArTrackingEngine"

    @Volatile
    var lastFrame: Frame? = null
        private set

    @Volatile
    var latestTrackingState: TrackingState = TrackingState()
        private set

    override fun init(sessionContext: Any): EngineResult<Unit> {
        if (sessionManager.session == null) {
            EngineLogger.e(logTag, "Initialization failed: ARCore session is null")
            return EngineResult.failure(
                EngineError.SessionInitializationFailed(IllegalStateException("ARCore session not created"))
            )
        }
        EngineLogger.i(logTag, "Tracking engine initialized successfully")
        return EngineResult.success(Unit)
    }

    override fun update(): EngineResult<Pose> {
        val result = updateFrame()
        return when (result) {
            is EngineResult.Success -> EngineResult.success(result.data.second.cameraPose)
            is EngineResult.Failure -> EngineResult.failure(result.error)
        }
    }

    /**
     * Executes the main SLAM frame update tick:
     * 1. Updates ARCore session and captures latest camera frame
     * 2. Extracts 6-DoF optical camera pose
     * 3. Classifies tracking confidence quality
     * 4. Extracts ambient lighting and color correction
     * 5. Synchronizes all active world anchors to eliminate drift
     */
    fun updateFrame(): EngineResult<Pair<Frame, TrackingState>> {
        val session = sessionManager.session
            ?: return EngineResult.failure(
                EngineError.SessionInitializationFailed(IllegalStateException("ARCore session is null"))
            )

        return try {
            val frame = session.update()
            lastFrame = frame

            // 1. Extract metric camera pose
            val camera = frame.camera
            val arPose = camera.pose
            val t = arPose.translation
            val q = arPose.rotationQuaternion

            val enginePose = Pose(
                translation = Vector3f(t[0], t[1], t[2]),
                rotation = Quaternionf(q[0], q[1], q[2], q[3])
            )

            // 2. Classify SLAM tracking quality
            val quality = when (camera.trackingState) {
                ArTrackingState.TRACKING -> TrackingQuality.NORMAL
                ArTrackingState.PAUSED -> {
                    when (camera.trackingFailureReason) {
                        TrackingFailureReason.NONE -> TrackingQuality.LIMITED
                        TrackingFailureReason.EXCESSIVE_MOTION,
                        TrackingFailureReason.INSUFFICIENT_FEATURES,
                        TrackingFailureReason.INSUFFICIENT_LIGHT -> TrackingQuality.LIMITED
                        else -> TrackingQuality.NONE
                    }
                }
                ArTrackingState.STOPPED -> TrackingQuality.NONE
            }

            // 3. Extract ambient light estimation
            var ambientIntensity = 1.0f
            var colorCorrection: FloatArray? = null

            val lightEstimate = frame.lightEstimate
            if (lightEstimate.state == LightEstimate.State.VALID) {
                ambientIntensity = lightEstimate.pixelIntensity
                val cc = FloatArray(4)
                lightEstimate.getColorCorrection(cc, 0)
                colorCorrection = cc
            }

            val predictedPose = if (quality == TrackingQuality.NORMAL) {
                posePredictor.updateAndPredict(enginePose, frame.timestamp)
            } else {
                posePredictor.reset()
                enginePose
            }

            val state = TrackingState(
                cameraPose = enginePose,
                predictedCameraPose = predictedPose,
                quality = quality,
                timestampNs = frame.timestamp,
                ambientIntensity = ambientIntensity,
                lightColorCorrection = colorCorrection
            )
            latestTrackingState = state

            // 4. Synchronize world anchors directly via AnchorManager
            anchorManager.updateAnchors()

            EngineResult.success(Pair(frame, state))
        } catch (e: CameraNotAvailableException) {
            EngineLogger.e(logTag, "Camera not available during SLAM update", e)
            EngineResult.failure(EngineError.CameraPermissionDenied(e))
        } catch (e: SessionPausedException) {
            EngineLogger.w(logTag, "Session is paused during SLAM update")
            EngineResult.failure(EngineError.TrackingLost("Session is paused"))
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "SLAM update failure", t)
            EngineResult.failure(EngineError.TrackingLost(t.message ?: "SLAM update failure"))
        }
    }

    override fun getTrackingQuality(): TrackingQuality = latestTrackingState.quality

    /**
     * Delegates anchor creation to [anchorManager].
     */
    override fun createAnchor(pose: Pose): EngineResult<String> {
        val session = sessionManager.session
            ?: return EngineResult.failure(
                EngineError.AnchorCreationFailed("Session is null")
            )

        val result = anchorManager.createAnchor(session, pose)
        return when (result) {
            is EngineResult.Success -> {
                EngineLogger.d(logTag) { "Anchor created successfully: ${result.data.id}" }
                EngineResult.success(result.data.id)
            }
            is EngineResult.Failure -> {
                EngineLogger.w(logTag, "Anchor creation failed", result.error)
                EngineResult.failure(result.error)
            }
        }
    }

    /**
     * Delegates anchor removal to [anchorManager].
     */
    override fun removeAnchor(anchorId: String): EngineResult<Unit> {
        EngineLogger.d(logTag) { "Removing anchor: $anchorId" }
        return anchorManager.detachAnchor(anchorId)
    }

    /**
     * Performs standard raycast hit testing against tracked planes and depth geometry.
     */
    fun hitTest(screenX: Float, screenY: Float): List<HitResult> {
        val frame = lastFrame ?: return emptyList()
        return try {
            frame.hitTest(screenX, screenY)
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Hit-test failed", t)
            emptyList()
        }
    }

    /**
     * Performs instant placement hit testing allowing fast anchor creation before full plane detection.
     */
    fun hitTestInstantPlacement(
        screenX: Float,
        screenY: Float,
        approximateDistanceMeters: Float = 1.5f
    ): List<HitResult> {
        val frame = lastFrame ?: return emptyList()
        return try {
            frame.hitTestInstantPlacement(screenX, screenY, approximateDistanceMeters)
        } catch (t: Throwable) {
            EngineLogger.w(logTag, "Instant placement hit-test failed", t)
            emptyList()
        }
    }

    override fun destroy() {
        EngineLogger.i(logTag, "Destroying tracking engine and clearing anchors")
        posePredictor.reset()
        anchorManager.clearAll()
        lastFrame = null
        latestTrackingState = TrackingState()
    }
}

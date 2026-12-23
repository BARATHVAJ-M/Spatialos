package com.spatialos.engine.bridge.flutter

import android.os.Handler
import android.os.Looper
import com.spatialos.engine.core.error.EngineCallbacks
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.types.EngineState
import com.spatialos.engine.core.types.PlaneType
import com.spatialos.engine.core.types.TrackingQuality
import com.spatialos.engine.diagnostics.logging.EngineLogger
import io.flutter.plugin.common.EventChannel

/**
 * Bridges asynchronous engine domain events and metrics snapshots to Dart listeners
 * via Flutter's [EventChannel.EventSink].
 *
 * Guarantees that all events dispatched to the sink execute safely on the Android Main Looper.
 */
class EventChannelEmitter : EventChannel.StreamHandler, EngineCallbacks {

    private val logTag = "EventChannelEmitter"
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var eventSink: EventChannel.EventSink? = null

    override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
        EngineLogger.i(logTag, "Flutter listener subscribed to EventChannel stream")
        eventSink = events
    }

    override fun onCancel(arguments: Any?) {
        EngineLogger.i(logTag, "Flutter listener unsubscribed from EventChannel stream")
        eventSink = null
    }

    override fun onStateChanged(state: EngineState) {
        sendEvent(
            mapOf(
                "event" to "stateChanged",
                "state" to state.name
            )
        )
    }

    override fun onTrackingQualityChanged(quality: TrackingQuality) {
        sendEvent(
            mapOf(
                "event" to "trackingQualityChanged",
                "quality" to quality.name
            )
        )
    }

    override fun onPlaneDetected(planeId: String, centerPose: Pose, type: PlaneType) {
        sendEvent(
            mapOf(
                "event" to "planeDetected",
                "planeId" to planeId,
                "planeType" to type.name,
                "tx" to centerPose.translation.x.toDouble(),
                "ty" to centerPose.translation.y.toDouble(),
                "tz" to centerPose.translation.z.toDouble()
            )
        )
    }

    override fun onFloorDetected(floorY: Float) {
        sendEvent(
            mapOf(
                "event" to "floorDetected",
                "floorY" to floorY.toDouble()
            )
        )
    }

    override fun onWorkflowStepChanged(stepNumber: Int, titleEn: String, titleTa: String, targetPart: String) {
        sendEvent(
            mapOf(
                "event" to "workflowStepChanged",
                "stepNumber" to stepNumber,
                "titleEn" to titleEn,
                "titleTa" to titleTa,
                "targetPart" to targetPart
            )
        )
    }

    override fun onModelPlaced(instanceId: String, worldPose: Pose) {
        sendEvent(
            mapOf(
                "event" to "modelPlaced",
                "modelId" to instanceId,
                "tx" to worldPose.translation.x.toDouble(),
                "ty" to worldPose.translation.y.toDouble(),
                "tz" to worldPose.translation.z.toDouble()
            )
        )
    }

    override fun onModelRemoved(instanceId: String) {
        sendEvent(
            mapOf(
                "event" to "modelRemoved",
                "modelId" to instanceId
            )
        )
    }

    override fun onPartSelected(instanceId: String, partName: String) {
        sendEvent(
            mapOf(
                "event" to "partSelected",
                "modelId" to instanceId,
                "partName" to partName
            )
        )
    }

    override fun onEngineError(error: EngineError) {
        sendEvent(
            mapOf(
                "event" to "engineError",
                "code" to error.code,
                "message" to error.message
            )
        )
    }

    override fun onMetricsUpdate(fps: Float, frameTimeMs: Float, trackingQuality: TrackingQuality) {
        sendEvent(
            mapOf(
                "event" to "metricsUpdate",
                "fps" to fps.toDouble(),
                "frameTimeMs" to frameTimeMs.toDouble(),
                "trackingQuality" to trackingQuality.name
            )
        )
    }

    private fun sendEvent(data: Map<String, Any?>) {
        val sink = eventSink ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                sink.success(data)
            } catch (t: Throwable) {
                EngineLogger.w(logTag, "Error emitting event directly to EventSink", t)
            }
        } else {
            mainHandler.post {
                try {
                    eventSink?.success(data)
                } catch (t: Throwable) {
                    EngineLogger.w(logTag, "Error emitting event via main handler to EventSink", t)
                }
            }
        }
    }
}

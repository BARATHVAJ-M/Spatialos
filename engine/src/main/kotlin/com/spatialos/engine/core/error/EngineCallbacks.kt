package com.spatialos.engine.core.error

import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.types.EngineState
import com.spatialos.engine.core.types.PlaneType
import com.spatialos.engine.core.types.TrackingQuality

/**
 * Primary observer interface through which the engine delivers asynchronous events,
 * spatial updates, user interaction results, and error notifications.
 */
interface EngineCallbacks {

    /** Fired when engine operational state changes. */
    fun onStateChanged(state: EngineState) {}

    /** Fired when SLAM spatial tracking quality changes (e.g. NORMAL -> LIMITED). */
    fun onTrackingQualityChanged(quality: TrackingQuality) {}

    /** Fired when a physical plane is newly detected or updated in geometry. */
    fun onPlaneDetected(planeId: String, centerPose: Pose, type: PlaneType) {}

    /** Fired when the ground/floor plane has been identified and leveled. */
    fun onFloorDetected(floorY: Float) {}

    /** Fired when the active disassembly workflow step changes. */
    fun onWorkflowStepChanged(stepNumber: Int, titleEn: String, titleTa: String, targetPart: String) {}

    /** Fired when a 3D model instance is successfully placed and anchored in real space. */
    fun onModelPlaced(instanceId: String, worldPose: Pose) {}

    /** Fired when a 3D model instance is scaled via multi-hand gestures. */
    fun onModelScaled(instanceId: String, newScale: Float) {}

    /** Fired when a 3D model instance is removed from the room. */
    fun onModelRemoved(instanceId: String) {}

    /** Fired when an individual sub-part of an assembly is selected by touch or gesture. */
    fun onPartSelected(instanceId: String, partName: String) {}

    /** Fired whenever a recoverable or fatal error occurs across any engine subsystem. */
    fun onEngineError(error: EngineError) {}

    /** Fired each frame with updated performance metrics (FPS, frame time, tracking status). */
    fun onMetricsUpdate(fps: Float, frameTimeMs: Float, trackingQuality: TrackingQuality) {}

    /** Fired each frame with updated 2D screen projected annotation pins. */
    fun onAnnotationsUpdated(annotations: List<AnnotationPinDto>) {}

    /** Fired each frame with updated in-AR spatial menu and hand laser pointer states. */
    fun onSpatialHudUpdate(
        menuManager: com.spatialos.engine.interaction.ui.SpatialMenuManager,
        laserPointer: com.spatialos.engine.interaction.ui.HandLaserPointer
    ) {}

    /** Fired when an in-AR spatial menu action is triggered via air-pinch or laser selection. */
    fun onSpatialMenuAction(action: com.spatialos.engine.interaction.ui.SpatialMenuAction) {}
}

/**
 * Data transfer object representing a 2D screen-projected mechanical annotation pin.
 */
data class AnnotationPinDto(
    val partName: String,
    val displayNameEn: String,
    val displayNameTa: String,
    val torqueSpec: String,
    val screenX: Float,
    val screenY: Float,
    val distanceMeters: Float,
    val isVisible: Boolean
) {
    fun toMap(): Map<String, Any> = mapOf(
        "partName" to partName,
        "displayNameEn" to displayNameEn,
        "displayNameTa" to displayNameTa,
        "torqueSpec" to torqueSpec,
        "screenX" to screenX.toDouble(),
        "screenY" to screenY.toDouble(),
        "distanceMeters" to distanceMeters.toDouble(),
        "isVisible" to isVisible
    )
}

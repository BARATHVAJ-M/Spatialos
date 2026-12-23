package com.spatialos.engine.scenegraph.state

import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.scenegraph.animation.AnimationState

/**
 * Strongly-typed domain event hierarchy emitted by the scene graph subsystem.
 *
 * Delivered to Flutter UI observers and system callbacks when models are anchored,
 * parts are selected, or mechanical disassembly transitions progress.
 */
sealed class SceneEvent {

    /**
     * Fired when a 3D model instance is successfully placed and bound to a spatial anchor.
     */
    data class ModelPlaced(
        val modelId: String,
        val anchorId: String,
        val worldPose: Pose
    ) : SceneEvent()

    /**
     * Fired when a 3D model instance is removed from the room.
     */
    data class ModelRemoved(
        val modelId: String
    ) : SceneEvent()

    /**
     * Fired when an individual mechanical sub-part is selected by touch or hand gesture.
     */
    data class PartSelected(
        val modelId: String,
        val partName: String
    ) : SceneEvent()

    /**
     * Fired when all active part selections are cleared.
     */
    data class SelectionCleared(
        val modelId: String? = null
    ) : SceneEvent()

    /**
     * Fired frame-by-frame during active mechanical exploded-view animations.
     */
    data class DisassemblyProgress(
        val modelId: String,
        val progress: Float,
        val state: AnimationState
    ) : SceneEvent()

    /**
     * Fired when mechanical disassembly reaches its endpoint (either fully exploded or fully assembled).
     */
    data class DisassemblyCompleted(
        val modelId: String,
        val state: AnimationState
    ) : SceneEvent()

    /**
     * Fired when the metric scale of a placed model changes.
     */
    data class ModelScaleChanged(
        val modelId: String,
        val scale: Float
    ) : SceneEvent()
}

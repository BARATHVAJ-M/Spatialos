package com.spatialos.engine.interaction.events

import com.spatialos.engine.core.math.Ray3D
import com.spatialos.engine.core.math.Vector2f
import com.spatialos.engine.core.math.Vector3f

/**
 * Strongly-typed domain event hierarchy emitted by the spatial interaction subsystem.
 *
 * Dispatched to Flutter bridge channels, audio feedback systems, and scene graph manipulators.
 */
sealed class InteractionEvent {

    /**
     * Fired when the user performs a discrete tap on the screen or fingertip air-tap.
     */
    data class Tap(
        val screenPoint: Vector2f,
        val worldRay: Ray3D,
        val hitModelId: String? = null,
        val hitPartName: String? = null
    ) : InteractionEvent()

    /**
     * Fired when a thumb-to-index pinch gesture begins.
     */
    data class PinchStart(
        val handIndex: Int,
        val position: Vector3f
    ) : InteractionEvent()

    /**
     * Fired continuously while a pinch is actively moving across 3D space.
     */
    data class PinchUpdate(
        val handIndex: Int,
        val delta: Vector3f
    ) : InteractionEvent()

    /**
     * Fired when a pinch gesture is released.
     */
    data class PinchEnd(
        val handIndex: Int
    ) : InteractionEvent()

    /**
     * Fired during two-handed pinch-to-scale gestures.
     *
     * @param scaleMultiplier Ratio of current distance over previous frame distance.
     */
    data class TwoHandScale(
        val scaleMultiplier: Float
    ) : InteractionEvent()

    /**
     * Fired when orbital rotational drag is performed around a placed model.
     */
    data class OrbitRotate(
        val deltaYawDegrees: Float,
        val deltaPitchDegrees: Float
    ) : InteractionEvent()

    /**
     * Fired when a specific mechanical sub-part of an assembly is selected.
     */
    data class PartSelected(
        val modelId: String,
        val partName: String
    ) : InteractionEvent()
}

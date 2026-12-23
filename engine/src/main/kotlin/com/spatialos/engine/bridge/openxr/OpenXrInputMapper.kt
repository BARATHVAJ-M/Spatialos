package com.spatialos.engine.bridge.openxr

import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.interaction.events.InteractionEvent

/**
 * Phase B Hardware Abstraction Layer for mapping OpenXR action sets (`xrSyncActions`)
 * and smart glasses controller / optical hand tracking into engine domain [InteractionEvent]s.
 *
 * Provides complete behavioral compatibility with Phase A touch gestures and MediaPipe hand tracking.
 */
class OpenXrInputMapper {

    private val logTag = "OpenXrInputMapper"

    private val isPinching = BooleanArray(2)
    private val lastPositions = arrayOf(Vector3f.ZERO, Vector3f.ZERO)
    private var lastTwoHandDistance = 0.0f
    private var isTwoHandScaling = false

    /**
     * Ingests single-hand action input and returns a list of resulting interaction events.
     *
     * @param handIndex 0 for left hand/controller, 1 for right hand/controller.
     * @param pinching True if thumb-to-index pinch or controller analog trigger is active.
     * @param position 3D world coordinates of the hand/controller anchor.
     */
    fun updateHandInput(
        handIndex: Int,
        pinching: Boolean,
        position: Vector3f
    ): List<InteractionEvent> {
        val idx = handIndex.coerceIn(0, 1)
        val wasPinching = isPinching[idx]
        val events = ArrayList<InteractionEvent>(2)

        if (!wasPinching && pinching) {
            // Pinch Engagement
            isPinching[idx] = true
            lastPositions[idx] = position
            events.add(InteractionEvent.PinchStart(idx, position))
            EngineLogger.d(logTag) { "OpenXR PinchStart on hand $idx at $position" }
        } else if (wasPinching && pinching) {
            // Sustained Pinch Movement
            val delta = position - lastPositions[idx]
            lastPositions[idx] = position
            if (delta.lengthSquared() > 0.000001f) {
                events.add(InteractionEvent.PinchUpdate(idx, delta))
            }
        } else if (wasPinching && !pinching) {
            // Pinch Release
            isPinching[idx] = false
            events.add(InteractionEvent.PinchEnd(idx))
            EngineLogger.d(logTag) { "OpenXR PinchEnd on hand $idx" }
        }

        return events
    }

    /**
     * Ingests dual-hand spatial input for uniform two-handed pinch-to-scale manipulation.
     */
    fun updateTwoHandInput(
        hand0Pos: Vector3f,
        hand1Pos: Vector3f,
        bothPinching: Boolean
    ): List<InteractionEvent> {
        val events = ArrayList<InteractionEvent>(1)

        if (bothPinching) {
            val currentDistance = hand0Pos.distanceTo(hand1Pos)
            if (!isTwoHandScaling) {
                isTwoHandScaling = true
                lastTwoHandDistance = currentDistance
            } else {
                if (lastTwoHandDistance > 0.001f) {
                    val scaleMultiplier = currentDistance / lastTwoHandDistance
                    events.add(InteractionEvent.TwoHandScale(scaleMultiplier))
                }
                lastTwoHandDistance = currentDistance
            }
        } else {
            isTwoHandScaling = false
            lastTwoHandDistance = 0.0f
        }

        return events
    }

    /**
     * Resets internal tracking states to idle.
     */
    fun reset() {
        isPinching[0] = false
        isPinching[1] = false
        lastPositions[0] = Vector3f.ZERO
        lastPositions[1] = Vector3f.ZERO
        lastTwoHandDistance = 0.0f
        isTwoHandScaling = false
    }
}

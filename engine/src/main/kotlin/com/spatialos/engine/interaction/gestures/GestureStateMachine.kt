package com.spatialos.engine.interaction.gestures

import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.vision.hands.HandLandmarkResult

/**
 * Finite State Machine (FSM) governing spatial gesture transitions.
 *
 * State flow:
 *   IDLE <-> HOVERING <-> PINCHED <-> DRAGGING <-> TWO_HAND_SCALING
 *
 * Emits transition events for single-hand pinch manipulation and two-hand metric scaling.
 *
 * @param detector Underlying normalized landmark gesture detector.
 */
class GestureStateMachine(
    val detector: GestureDetector = GestureDetector()
) {

    private val logTag = "GestureStateMachine"

    enum class State {
        /** No hands present in the tracking field. */
        IDLE,

        /** One or more open hands tracked without active pinching. */
        HOVERING,

        /** Single hand has actively engaged a thumb-to-index pinch. */
        PINCHED,

        /** Pinch sustained beyond hold duration, enabling model translation/rotation. */
        DRAGGING,

        /** Both hands simultaneously pinching to scale 3D models uniformly. */
        TWO_HAND_SCALING
    }

    var currentState: State = State.IDLE
        private set

    private var pinchHoldDurationMs: Float = 0f
    private var lastPinchPosition: Vector3f = Vector3f.ZERO
    private var lastTwoHandDistance: Float = 0f

    // Observer hooks
    var onStateChanged: ((oldState: State, newState: State) -> Unit)? = null
    var onPinchStarted: ((handIndex: Int, position: Vector3f) -> Unit)? = null
    var onPinchUpdated: ((handIndex: Int, delta: Vector3f) -> Unit)? = null
    var onPinchEnded: ((handIndex: Int) -> Unit)? = null
    var onScaleUpdated: ((scaleMultiplier: Float) -> Unit)? = null

    /**
     * Ticks the state machine with the latest [hands] detected in the current frame.
     */
    fun update(hands: List<HandLandmarkResult>, deltaTimeSeconds: Float): State {
        if (hands.isEmpty()) {
            if (currentState == State.PINCHED || currentState == State.DRAGGING) {
                onPinchEnded?.invoke(0)
            }
            transitionTo(State.IDLE)
            pinchHoldDurationMs = 0f
            return currentState
        }

        // Two-handed pinch-to-scale detection
        if (hands.size >= 2 && detector.isPinching(hands[0]) && detector.isPinching(hands[1])) {
            val dist = detector.getTwoHandDistance(hands[0], hands[1])
            if (currentState != State.TWO_HAND_SCALING) {
                lastTwoHandDistance = dist
                transitionTo(State.TWO_HAND_SCALING)
            } else {
                if (lastTwoHandDistance > 0.001f) {
                    val scaleMultiplier = dist / lastTwoHandDistance
                    onScaleUpdated?.invoke(scaleMultiplier)
                }
                lastTwoHandDistance = dist
            }
            return currentState
        }

        // Single-hand pinch interaction
        val primaryHand = hands[0]
        val isPinching = detector.isPinching(primaryHand)
        val currentPinchPos = detector.getPinchCenter(primaryHand)

        when (currentState) {
            State.IDLE, State.HOVERING, State.TWO_HAND_SCALING -> {
                if (isPinching) {
                    pinchHoldDurationMs = 0f
                    lastPinchPosition = currentPinchPos
                    transitionTo(State.PINCHED)
                    onPinchStarted?.invoke(primaryHand.handIndex, currentPinchPos)
                } else {
                    transitionTo(State.HOVERING)
                }
            }
            State.PINCHED -> {
                if (!isPinching) {
                    onPinchEnded?.invoke(primaryHand.handIndex)
                    transitionTo(State.HOVERING)
                } else {
                    pinchHoldDurationMs += deltaTimeSeconds * 1000f
                    if (pinchHoldDurationMs >= detector.config.holdDurationMs) {
                        transitionTo(State.DRAGGING)
                    }
                }
            }
            State.DRAGGING -> {
                if (!isPinching) {
                    onPinchEnded?.invoke(primaryHand.handIndex)
                    transitionTo(State.HOVERING)
                } else {
                    val delta = currentPinchPos - lastPinchPosition
                    lastPinchPosition = currentPinchPos
                    onPinchUpdated?.invoke(primaryHand.handIndex, delta)
                }
            }
        }

        return currentState
    }

    /**
     * Resets the gesture state machine to [State.IDLE].
     */
    fun reset() {
        detector.reset()
        transitionTo(State.IDLE)
        pinchHoldDurationMs = 0f
        lastPinchPosition = Vector3f.ZERO
        lastTwoHandDistance = 0f
    }

    private fun transitionTo(newState: State) {
        if (currentState != newState) {
            val old = currentState
            currentState = newState
            EngineLogger.d(logTag) { "Gesture state transition: $old -> $newState" }
            onStateChanged?.invoke(old, newState)
        }
    }
}

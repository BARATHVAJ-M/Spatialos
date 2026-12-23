package com.spatialos.engine.interaction.gestures

import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.vision.hands.HandLandmarkResult

/**
 * Analyzes 21 3D hand landmarks to detect pinches, palm centers, and multi-hand spans.
 *
 * Employs palm-length normalization to achieve scale-invariant gesture detection across
 * near and far camera distances.
 *
 * @param config Gesture detection sensitivity thresholds and hysteresis margins.
 */
class GestureDetector(
    val config: GestureConfig = GestureConfig()
) {

    // Tracks pinch state per hand index to enforce hysteresis thresholds
    private val pinchingHands = BooleanArray(2)

    /**
     * Determines whether [hand] is performing a pinch gesture (thumb tip meeting index tip).
     */
    fun isPinching(hand: HandLandmarkResult): Boolean {
        val handIdx = hand.handIndex.coerceIn(0, 1)

        val thumbTip = hand.getThumbTip()
        val indexTip = hand.getIndexTip()
        val wrist = hand.getWrist()
        val middleMcp = hand.getMiddleMcp()

        // Palm reference length (distance from wrist to middle MCP knuckle)
        val palmLength = (middleMcp - wrist).length().coerceAtLeast(0.001f)
        val pinchDistance = (indexTip - thumbTip).length()
        val ratio = pinchDistance / palmLength

        val currentlyPinching = pinchingHands[handIdx]
        val newState = if (currentlyPinching) {
            // Stay pinching until exceeding release threshold (hysteresis)
            ratio < config.pinchReleaseRatioThreshold
        } else {
            // Trigger pinch when falling below engage threshold
            ratio < config.pinchDistanceRatioThreshold
        }

        pinchingHands[handIdx] = newState
        return newState
    }

    /**
     * Calculates the 3D midpoint between thumb tip and index finger tip in landmark coordinates.
     */
    fun getPinchCenter(hand: HandLandmarkResult): Vector3f {
        return (hand.getThumbTip() + hand.getIndexTip()) * 0.5f
    }

    /**
     * Calculates the estimated center of the palm.
     */
    fun getPalmCenter(hand: HandLandmarkResult): Vector3f {
        val wrist = hand.getWrist()
        val indexMcp = hand.landmarks[5]
        val pinkyMcp = hand.landmarks[17]
        return (wrist + indexMcp + pinkyMcp) * (1.0f / 3.0f)
    }

    /**
     * Measures the metric 3D distance between two hands for two-handed scaling.
     */
    fun getTwoHandDistance(handA: HandLandmarkResult, handB: HandLandmarkResult): Float {
        val centerA = getPinchCenter(handA)
        val centerB = getPinchCenter(handB)
        return (centerB - centerA).length()
    }

    /**
     * Clears internal pinch tracking states.
     */
    fun reset() {
        pinchingHands[0] = false
        pinchingHands[1] = false
    }
}

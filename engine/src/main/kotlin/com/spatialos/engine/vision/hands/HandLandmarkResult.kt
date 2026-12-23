package com.spatialos.engine.vision.hands

import com.spatialos.engine.core.math.Vector3f

/**
 * Encapsulates the 21 3D anatomical keypoints and classification metadata
 * for a single detected human hand.
 *
 * @param handIndex Numerical index of this hand in the current frame (0 or 1).
 * @param isRightHand True if classified as a right hand, false if left hand.
 * @param confidence Model detection/presence confidence score between 0.0 and 1.0.
 * @param landmarks Normalized 3D coordinates (x in [0, 1], y in [0, 1], z relative depth).
 * @param worldLandmarks Optional metric 3D coordinates in meters in camera coordinate space.
 * @param timestampNs Monotonic frame capture timestamp.
 */
data class HandLandmarkResult(
    val handIndex: Int,
    val isRightHand: Boolean,
    val confidence: Float,
    val landmarks: List<Vector3f>,
    val worldLandmarks: List<Vector3f>? = null,
    val timestampNs: Long = System.nanoTime()
) {
    init {
        require(landmarks.size == 21) {
            "HandLandmarkResult requires exactly 21 anatomical landmarks (received ${landmarks.size})"
        }
    }

    /** Wrist keypoint (Landmark 0). */
    fun getWrist(): Vector3f = landmarks[0]

    /** Thumb tip keypoint (Landmark 4). */
    fun getThumbTip(): Vector3f = landmarks[4]

    /** Index finger tip keypoint (Landmark 8). */
    fun getIndexTip(): Vector3f = landmarks[8]

    /** Middle finger base knuckle / MCP joint (Landmark 9). */
    fun getMiddleMcp(): Vector3f = landmarks[9]

    /** Middle finger tip keypoint (Landmark 12). */
    fun getMiddleTip(): Vector3f = landmarks[12]

    /** Ring finger tip keypoint (Landmark 16). */
    fun getRingTip(): Vector3f = landmarks[16]

    /** Pinky finger tip keypoint (Landmark 20). */
    fun getPinkyTip(): Vector3f = landmarks[20]
}

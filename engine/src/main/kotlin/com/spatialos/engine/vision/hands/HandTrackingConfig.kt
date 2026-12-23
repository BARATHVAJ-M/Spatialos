package com.spatialos.engine.vision.hands

/**
 * Configuration parameters for the MediaPipe Hand Landmarker neural vision pipeline.
 *
 * @param maxHands Maximum number of hands to detect and track simultaneously (defaults to 2 for two-handed scaling).
 * @param minHandDetectionConfidence Minimum confidence score for the hand detection model to consider a detection successful.
 * @param minHandPresenceConfidence Minimum confidence score for the hand presence model.
 * @param minTrackingConfidence Minimum confidence score for the hand landmark tracking model to track hand landmarks successfully.
 * @param modelAssetPath Android asset file path to the compiled MediaPipe Hand Landmarker task model.
 * @param enableAsyncProcessing Whether inference runs asynchronously on a dedicated background worker thread.
 */
data class HandTrackingConfig(
    val maxHands: Int = 2,
    val minHandDetectionConfidence: Float = 0.65f,
    val minHandPresenceConfidence: Float = 0.65f,
    val minTrackingConfidence: Float = 0.65f,
    val modelAssetPath: String = "mediapipe/hand_landmarker.task",
    val enableAsyncProcessing: Boolean = true
)

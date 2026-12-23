package com.spatialos.engine.bridge.engine

/**
 * Top-level configuration container for boot and operational settings of the engine.
 *
 * @param enableHandTracking Enables 21-landmark neural hand tracking pipeline.
 * @param enableDepthSensing Enables hardware or monocular depth sensing if available.
 * @param enableDebugOverlay Enables visual HUD telemetry overlay.
 * @param defaultModelAssetPath Optional 3D asset path (.glb) to automatically stage upon boot.
 * @param handTrackingConfidence Minimum detection confidence threshold for MediaPipe hand tracking.
 * @param disassemblyDurationSeconds Duration in seconds for mechanical explosion animation transitions.
 * @param instantPlacementDistanceMeters Default metric distance for instant placement raycasting.
 */
data class EngineConfig(
    val enableHandTracking: Boolean = true,
    val enableDepthSensing: Boolean = false,
    val enableDebugOverlay: Boolean = false,
    val defaultModelAssetPath: String? = null,
    val handTrackingConfidence: Float = 0.65f,
    val disassemblyDurationSeconds: Float = 1.5f,
    val instantPlacementDistanceMeters: Float = 1.5f
)

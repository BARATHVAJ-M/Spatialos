package com.spatialos.engine.platform.capability

/**
 * Execution degradation tiers supported by the engine based on device hardware capability.
 */
enum class FallbackMode {
    /** Full 6-DoF SLAM tracking, surface planes, and depth sensing with Vulkan/OpenGL. */
    FULL_AR,

    /** 6-DoF spatial tracking enabled, but hardware depth sensing is disabled. */
    LIMITED_AR,

    /** ARCore unsupported on this device; fall back to 3-DoF orientation/compass model inspection. */
    NO_AR_ROTATION_ONLY
}

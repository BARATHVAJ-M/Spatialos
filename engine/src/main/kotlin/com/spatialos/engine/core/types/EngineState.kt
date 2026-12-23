package com.spatialos.engine.core.types

/**
 * High-level operational lifecycle states of the Spatial XR Engine.
 */
enum class EngineState {
    /** Fresh instance; hardware, camera, and native resources untouched. */
    UNINITIALIZED,

    /** Inspecting capabilities, acquiring permissions, creating session. */
    INITIALIZING,

    /** Active real-time 60 FPS spatial tracking, sensing, and rendering loop. */
    RUNNING,

    /** Application backgrounded; camera paused, GPU swapchain released. */
    PAUSED,

    /** Session terminated, native resources and GPU allocations released. */
    STOPPED,

    /** Unrecoverable hardware, sensor, or lifecycle failure. */
    ERROR
}

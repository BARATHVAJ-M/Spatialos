package com.spatialos.engine.core.contracts

import com.spatialos.engine.core.error.EngineResult

/**
 * Architectural contract governing background computer vision and hand landmark tracking.
 */
interface IVisionModule {

    /** Initializes the ML vision pipeline with configuration and model assets. */
    fun init(config: Any): EngineResult<Unit>

    /** Ingests a raw camera frame buffer for asynchronous inference. */
    fun processFrame(frameBuffer: Any, timestampNs: Long)

    /** Enables or pauses hand landmark extraction. */
    fun setTrackingEnabled(enabled: Boolean)

    /** Terminates background worker threads and unloads model weights. */
    fun destroy()
}

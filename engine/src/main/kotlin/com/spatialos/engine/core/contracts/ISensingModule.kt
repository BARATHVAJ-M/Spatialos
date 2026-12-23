package com.spatialos.engine.core.contracts

/**
 * Architectural contract governing raw hardware sensor ingestion (camera pixels, depth buffers, IMU).
 */
interface ISensingModule {

    /** Acquires the latest CPU camera image buffer (e.g. YUV_420_888). */
    fun acquireLatestCameraFrame(): Any?

    /** Returns an acquired frame buffer to the zero-copy buffer pool. */
    fun releaseFrame(frame: Any)
}

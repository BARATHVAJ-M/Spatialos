package com.spatialos.engine.core.error

/**
 * Exhaustive, strongly-typed error hierarchy for the Spatial XR Engine.
 * Every recoverable or unrecoverable engine failure must map to an [EngineError].
 */
sealed class EngineError(
    val code: String,
    override val message: String,
    override val cause: Throwable? = null
) : Exception(message, cause) {

    // ----------------------------------------------------
    // AR & Platform Failures
    // ----------------------------------------------------
    class ArCoreNotInstalled(cause: Throwable? = null) :
        EngineError("AR_ERR_NOT_INSTALLED", "Google Play Services for AR (ARCore) is not installed on this device.", cause)

    class ArCoreUnsupported(val deviceModel: String) :
        EngineError("AR_ERR_UNSUPPORTED", "Device '$deviceModel' is not certified for ARCore 6-DoF spatial tracking.")

    class UserDeclinedInstallation(cause: Throwable? = null) :
        EngineError("AR_ERR_USER_DECLINED", "The user declined to install or update Google Play Services for AR.", cause)

    class CameraPermissionDenied(cause: Throwable? = null) :
        EngineError("CAM_ERR_PERMISSION_DENIED", "Camera hardware permission was denied by the user.", cause)

    class SessionInitializationFailed(cause: Throwable) :
        EngineError("SES_ERR_INIT_FAILED", "Failed to initialize native ARCore session.", cause)

    // ----------------------------------------------------
    // Spatial SLAM & Tracking Failures
    // ----------------------------------------------------
    class TrackingLost(val reason: String) :
        EngineError("TRK_ERR_LOST", "Spatial SLAM tracking lost: $reason")

    class AnchorCreationFailed(val reason: String, cause: Throwable? = null) :
        EngineError("ANC_ERR_CREATE_FAILED", "Failed to create spatial world anchor: $reason", cause)

    // ----------------------------------------------------
    // Rendering & 3D Asset Failures
    // ----------------------------------------------------
    class RendererInitializationFailed(cause: Throwable) :
        EngineError("RND_ERR_INIT_FAILED", "Failed to initialize Filament 3D rendering context.", cause)

    class ModelLoadFailed(val assetPath: String, cause: Throwable) :
        EngineError("MOD_ERR_LOAD_FAILED", "Failed to ingest or decode 3D model asset at '$assetPath'.", cause)

    class MaterialNotFound(val materialName: String) :
        EngineError("MAT_ERR_NOT_FOUND", "Compiled Filament material '$materialName' not found in assets.")

    // ----------------------------------------------------
    // Computer Vision & Sensing Failures
    // ----------------------------------------------------
    class MediaPipeInitializationFailed(cause: Throwable) :
        EngineError("VIS_ERR_INIT_FAILED", "Failed to load MediaPipe hand tracking model.", cause)

    class CameraFrameUnavailable :
        EngineError("CAM_ERR_FRAME_UNAVAILABLE", "Latest camera CPU buffer is not yet available or frame was dropped.")

    // ----------------------------------------------------
    // System & Resource Failures
    // ----------------------------------------------------
    class OutOfMemory(val subsystem: String) :
        EngineError("SYS_ERR_OOM", "Native out-of-memory error encountered in subsystem '$subsystem'.")
}

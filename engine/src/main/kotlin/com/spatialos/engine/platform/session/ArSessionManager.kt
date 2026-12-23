package com.spatialos.engine.platform.session

import android.content.Context
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableSdkTooOldException
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult

/**
 * Manages the native ARCore Session lifecycle, hardware configuration, and error recovery.
 */
class ArSessionManager(private val context: Context) {

    var session: Session? = null
        private set

    var currentConfig: SessionConfig = SessionConfig()
        private set

    /**
     * Instantiates the native ARCore Session with designated feature flags.
     */
    fun createSession(features: Set<Session.Feature> = emptySet()): EngineResult<Session> {
        if (session != null) {
            return EngineResult.success(session!!)
        }

        return try {
            val newSession = if (features.isEmpty()) {
                Session(context)
            } else {
                Session(context, features)
            }

            val config = Config(newSession)
            currentConfig.applyTo(config)
            if (!newSession.isDepthModeSupported(config.depthMode)) {
                config.depthMode = Config.DepthMode.DISABLED
            }
            newSession.configure(config)

            session = newSession
            EngineResult.success(newSession)
        } catch (e: SecurityException) {
            EngineResult.failure(EngineError.CameraPermissionDenied(e))
        } catch (e: UnavailableArcoreNotInstalledException) {
            EngineResult.failure(EngineError.ArCoreNotInstalled(e))
        } catch (e: UnavailableDeviceNotCompatibleException) {
            EngineResult.failure(EngineError.ArCoreUnsupported(android.os.Build.MODEL ?: "Unknown"))
        } catch (e: UnavailableApkTooOldException) {
            EngineResult.failure(EngineError.ArCoreNotInstalled(e))
        } catch (e: UnavailableSdkTooOldException) {
            EngineResult.failure(EngineError.SessionInitializationFailed(e))
        } catch (t: Throwable) {
            EngineResult.failure(EngineError.SessionInitializationFailed(t))
        }
    }

    /**
     * Applies new configuration settings to the active session.
     */
    fun configure(config: SessionConfig): EngineResult<Unit> {
        val s = session ?: return EngineResult.failure(
            EngineError.SessionInitializationFailed(IllegalStateException("Session is not initialized"))
        )

        return try {
            val arConfig = s.config
            config.applyTo(arConfig)
            if (!s.isDepthModeSupported(arConfig.depthMode)) {
                arConfig.depthMode = Config.DepthMode.DISABLED
            }
            s.configure(arConfig)
            currentConfig = config
            EngineResult.success(Unit)
        } catch (t: Throwable) {
            EngineResult.failure(EngineError.SessionInitializationFailed(t))
        }
    }

    /**
     * Resumes the ARCore session and starts the physical camera sensor.
     */
    fun resume(): EngineResult<Unit> {
        val s = session ?: return EngineResult.failure(
            EngineError.SessionInitializationFailed(IllegalStateException("Session is not initialized"))
        )

        return try {
            s.resume()
            EngineResult.success(Unit)
        } catch (e: CameraNotAvailableException) {
            EngineResult.failure(EngineError.CameraPermissionDenied(e))
        } catch (e: SecurityException) {
            EngineResult.failure(EngineError.CameraPermissionDenied(e))
        } catch (t: Throwable) {
            EngineResult.failure(EngineError.SessionInitializationFailed(t))
        }
    }

    /**
     * Pauses the ARCore session and turns off the camera sensor to save power.
     */
    fun pause(): EngineResult<Unit> {
        return try {
            session?.pause()
            EngineResult.success(Unit)
        } catch (t: Throwable) {
            EngineResult.failure(EngineError.SessionInitializationFailed(t))
        }
    }

    /**
     * Terminates the session and destroys native C++ heap allocations.
     */
    fun destroy() {
        try {
            session?.close()
        } finally {
            session = null
        }
    }
}

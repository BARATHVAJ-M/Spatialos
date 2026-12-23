package com.spatialos.engine.platform.session

import android.app.Activity
import com.google.ar.core.ArCoreApk
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult

/**
 * State machine managing ARCore runtime APK installation prompts and verification.
 */
class ArInstallFlow {

    private var userRequestedInstall = true

    /**
     * Verifies if Google Play Services for AR is installed; prompts installation if missing.
     * Returns true if ARCore is installed and ready, or false if installation prompt was launched.
     */
    fun requestInstallIfNeeded(activity: Activity): EngineResult<Boolean> {
        return try {
            val installStatus = ArCoreApk.getInstance().requestInstall(activity, userRequestedInstall)
            when (installStatus) {
                ArCoreApk.InstallStatus.INSTALLED -> EngineResult.success(true)
                ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                    // Installation initiated in Google Play Store; will resume after install
                    userRequestedInstall = false
                    EngineResult.success(false)
                }
            }
        } catch (e: UnavailableUserDeclinedInstallationException) {
            EngineResult.failure(EngineError.UserDeclinedInstallation(e))
        } catch (e: UnavailableDeviceNotCompatibleException) {
            EngineResult.failure(EngineError.ArCoreUnsupported(android.os.Build.MODEL ?: "Unknown"))
        } catch (e: UnavailableException) {
            EngineResult.failure(EngineError.ArCoreNotInstalled(e))
        } catch (t: Throwable) {
            EngineResult.failure(EngineError.ArCoreNotInstalled(t))
        }
    }
}

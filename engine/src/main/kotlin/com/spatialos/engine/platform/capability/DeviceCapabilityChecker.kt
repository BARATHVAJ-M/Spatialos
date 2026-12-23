package com.spatialos.engine.platform.capability

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.ar.core.ArCoreApk
import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult

/**
 * Inspects device hardware and software compatibility prior to initializing native AR systems.
 */
class DeviceCapabilityChecker(private val context: Context) {

    /**
     * Checks if Google Play Services for AR (ARCore) is supported and installed.
     * Handles transient checking states by polling up to [maxRetries] times.
     */
    fun checkArCoreSupport(maxRetries: Int = 10, retryDelayMs: Long = 150L): EngineResult<Boolean> {
        return try {
            var availability = ArCoreApk.getInstance().checkAvailability(context)
            var attempts = 0
            while (availability.isTransient && attempts < maxRetries) {
                Thread.sleep(retryDelayMs)
                availability = ArCoreApk.getInstance().checkAvailability(context)
                attempts++
            }

            when {
                availability.isSupported -> EngineResult.success(true)
                availability.isTransient -> {
                    // Transient state timed out
                    EngineResult.success(false)
                }
                else -> EngineResult.failure(EngineError.ArCoreUnsupported(Build.MODEL ?: "Unknown"))
            }
        } catch (t: Throwable) {
            EngineResult.failure(EngineError.ArCoreUnsupported(Build.MODEL ?: "Unknown"))
        }
    }

    /**
     * Verifies if hardware Vulkan 1.1+ is available on this GPU.
     */
    fun isVulkanSupported(): Boolean {
        val packageManager = context.packageManager
        return packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION, 0x401000)
    }

    /**
     * Determines the optimal execution mode for this hardware.
     */
    fun determineFallbackMode(): FallbackMode {
        val arCheck = checkArCoreSupport()
        if (arCheck is EngineResult.Failure || (arCheck is EngineResult.Success && !arCheck.data)) {
            return FallbackMode.NO_AR_ROTATION_ONLY
        }
        return if (isVulkanSupported()) {
            FallbackMode.FULL_AR
        } else {
            FallbackMode.LIMITED_AR
        }
    }
}

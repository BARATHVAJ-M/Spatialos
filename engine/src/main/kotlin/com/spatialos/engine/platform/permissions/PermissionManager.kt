package com.spatialos.engine.platform.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Encapsulates camera hardware permission verification without coupling to external AndroidX UI helpers.
 */
class PermissionManager(private val context: Context) {

    /**
     * Returns true if camera permission is currently granted.
     */
    fun hasCameraPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Determines the detailed permission state for the given Activity.
     */
    fun getPermissionState(activity: Activity): PermissionState {
        return when {
            hasCameraPermission() -> PermissionState.Granted
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) ->
                PermissionState.NeedsRationale
            else -> PermissionState.Denied
        }
    }

    companion object {
        const val CAMERA_PERMISSION_REQUEST_CODE = 0xCA31
    }
}

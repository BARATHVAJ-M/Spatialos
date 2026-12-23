package com.spatialos.engine.platform.permissions

/**
 * Android runtime permission status representation.
 */
sealed class PermissionState {
    object Granted : PermissionState()
    object Denied : PermissionState()
    object NeedsRationale : PermissionState()
}

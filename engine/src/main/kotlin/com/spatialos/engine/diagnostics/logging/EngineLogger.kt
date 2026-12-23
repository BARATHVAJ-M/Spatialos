package com.spatialos.engine.diagnostics.logging

import android.util.Log

/**
 * Subsystem-tagged, structured diagnostic logger for the Spatial XR Engine.
 */
object EngineLogger {

    var minimumLevel: LogLevel = LogLevel.DEBUG

    private const val PREFIX = "SpatialXR"

    fun v(subsystem: String, message: String) {
        if (minimumLevel.priority <= LogLevel.VERBOSE.priority) {
            Log.v("$PREFIX:$subsystem", message)
        }
    }

    inline fun v(subsystem: String, message: () -> String) {
        if (minimumLevel.priority <= LogLevel.VERBOSE.priority) {
            v(subsystem, message())
        }
    }

    fun d(subsystem: String, message: String) {
        if (minimumLevel.priority <= LogLevel.DEBUG.priority) {
            Log.d("$PREFIX:$subsystem", message)
        }
    }

    inline fun d(subsystem: String, message: () -> String) {
        if (minimumLevel.priority <= LogLevel.DEBUG.priority) {
            d(subsystem, message())
        }
    }

    fun i(subsystem: String, message: String) {
        if (minimumLevel.priority <= LogLevel.INFO.priority) {
            Log.i("$PREFIX:$subsystem", message)
        }
    }

    inline fun i(subsystem: String, message: () -> String) {
        if (minimumLevel.priority <= LogLevel.INFO.priority) {
            i(subsystem, message())
        }
    }

    fun w(subsystem: String, message: String, cause: Throwable? = null) {
        if (minimumLevel.priority <= LogLevel.WARN.priority) {
            if (cause != null) {
                Log.w("$PREFIX:$subsystem", message, cause)
            } else {
                Log.w("$PREFIX:$subsystem", message)
            }
        }
    }

    inline fun w(subsystem: String, cause: Throwable? = null, message: () -> String) {
        if (minimumLevel.priority <= LogLevel.WARN.priority) {
            w(subsystem, message(), cause)
        }
    }

    fun e(subsystem: String, message: String, cause: Throwable? = null) {
        if (minimumLevel.priority <= LogLevel.ERROR.priority) {
            if (cause != null) {
                Log.e("$PREFIX:$subsystem", message, cause)
            } else {
                Log.e("$PREFIX:$subsystem", message)
            }
        }
    }

    inline fun e(subsystem: String, cause: Throwable? = null, message: () -> String) {
        if (minimumLevel.priority <= LogLevel.ERROR.priority) {
            e(subsystem, message(), cause)
        }
    }
}

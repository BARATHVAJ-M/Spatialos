package com.spatialos.engine.diagnostics.logging

/**
 * Log severity levels for structured engine diagnostics.
 */
enum class LogLevel(val priority: Int) {
    VERBOSE(2),
    DEBUG(3),
    INFO(4),
    WARN(5),
    ERROR(6),
    NONE(7)
}

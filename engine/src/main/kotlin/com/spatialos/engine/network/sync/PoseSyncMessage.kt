package com.spatialos.engine.network.sync

import com.spatialos.engine.core.math.Pose

/**
 * Domain packet representing a 6-DoF spatial pose broadcast across multi-user sessions.
 *
 * @param userId Unique identifier of the participant or device publishing the pose.
 * @param modelId Target 3D model instance or anchor UUID being transformed.
 * @param pose Metric 6-DoF world pose (translation + quaternion rotation).
 * @param timestampMs Client UTC epoch timestamp in milliseconds for latency compensation.
 * @param sequenceNumber Monotonically increasing packet sequence counter to detect out-of-order packets.
 */
data class PoseSyncMessage(
    val userId: String,
    val modelId: String,
    val pose: Pose,
    val timestampMs: Long,
    val sequenceNumber: Long = 0L
)

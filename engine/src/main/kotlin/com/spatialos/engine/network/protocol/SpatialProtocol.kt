package com.spatialos.engine.network.protocol

/**
 * Binary wire protocol specification for real-time spatial pose replication.
 *
 * Binary Packet Layout (Fixed 40 Bytes payload for pose updates):
 * - Byte 0-1: Magic bytes 0x53 0x50 ("SP")
 * - Byte 2: Protocol Version (1)
 * - Byte 3: Message Type (0x01 = POSE_UPDATE, 0x02 = HEARTBEAT)
 * - Byte 4-11: Timestamp Milliseconds (Long, 8 bytes)
 * - Byte 12-23: Translation Vector3f (3x Float, 12 bytes: x, y, z)
 * - Byte 24-39: Rotation Quaternionf (4x Float, 16 bytes: x, y, z, w)
 */
object SpatialProtocol {

    /** Magic short identifier (ASCII 'S' and 'P'). */
    const val MAGIC: Short = 0x5350

    /** Wire protocol specification version. */
    const val VERSION: Byte = 1

    // Message Types
    const val TYPE_POSE_UPDATE: Byte = 0x01
    const val TYPE_HEARTBEAT: Byte = 0x02

    /** Fixed payload byte size for zero-allocation pose packets. */
    const val POSE_PACKET_SIZE: Int = 40
}

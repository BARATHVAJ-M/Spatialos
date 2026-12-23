package com.spatialos.engine.network.protocol

import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Quaternionf
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.network.sync.PoseSyncMessage
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * High-performance, zero-allocation binary byte serializer for spatial network replication.
 *
 * Encodes and decodes [PoseSyncMessage] instances to and from compact 40-byte binary packets.
 */
object MessageSerializer {

    private const val LOG_TAG = "MessageSerializer"

    /**
     * Serializes [message] into a compact 40-byte binary payload.
     */
    fun serialize(message: PoseSyncMessage): ByteArray {
        val buffer = ByteBuffer.allocate(SpatialProtocol.POSE_PACKET_SIZE)
        buffer.order(ByteOrder.BIG_ENDIAN)

        // 1. Header (4 bytes)
        buffer.putShort(SpatialProtocol.MAGIC)
        buffer.put(SpatialProtocol.VERSION)
        buffer.put(SpatialProtocol.TYPE_POSE_UPDATE)

        // 2. Timestamp (8 bytes)
        buffer.putLong(message.timestampMs)

        // 3. Translation (12 bytes)
        val t = message.pose.translation
        buffer.putFloat(t.x)
        buffer.putFloat(t.y)
        buffer.putFloat(t.z)

        // 4. Rotation (16 bytes)
        val q = message.pose.rotation
        buffer.putFloat(q.x)
        buffer.putFloat(q.y)
        buffer.putFloat(q.z)
        buffer.putFloat(q.w)

        return buffer.array()
    }

    /**
     * Deserializes a binary payload into a [PoseSyncMessage].
     * Returns null if magic bytes, version, or length are invalid.
     */
    fun deserialize(
        bytes: ByteArray,
        userId: String = "remote_peer",
        modelId: String = "shared_model"
    ): PoseSyncMessage? {
        if (bytes.size < SpatialProtocol.POSE_PACKET_SIZE) {
            EngineLogger.w(LOG_TAG, "Packet rejected: size ${bytes.size} < ${SpatialProtocol.POSE_PACKET_SIZE}")
            return null
        }

        return try {
            val buffer = ByteBuffer.wrap(bytes)
            buffer.order(ByteOrder.BIG_ENDIAN)

            val magic = buffer.short
            if (magic != SpatialProtocol.MAGIC) {
                EngineLogger.w(LOG_TAG, "Packet rejected: invalid magic header 0x${Integer.toHexString(magic.toInt())}")
                return null
            }

            val version = buffer.get()
            if (version != SpatialProtocol.VERSION) {
                EngineLogger.w(LOG_TAG, "Packet rejected: unsupported protocol version $version")
                return null
            }

            val type = buffer.get()
            if (type != SpatialProtocol.TYPE_POSE_UPDATE) {
                EngineLogger.w(LOG_TAG, "Packet rejected: unexpected message type $type")
                return null
            }

            val timestampMs = buffer.long

            val tx = buffer.float
            val ty = buffer.float
            val tz = buffer.float
            val translation = Vector3f(tx, ty, tz)

            val qx = buffer.float
            val qy = buffer.float
            val qz = buffer.float
            val qw = buffer.float
            val rotation = Quaternionf(qx, qy, qz, qw)

            PoseSyncMessage(
                userId = userId,
                modelId = modelId,
                pose = Pose(translation = translation, rotation = rotation),
                timestampMs = timestampMs
            )
        } catch (t: Throwable) {
            EngineLogger.e(LOG_TAG, "Error deserializing spatial packet", t)
            null
        }
    }
}

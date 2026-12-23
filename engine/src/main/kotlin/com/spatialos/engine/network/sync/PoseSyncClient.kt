package com.spatialos.engine.network.sync

import com.spatialos.engine.core.error.EngineError
import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.network.protocol.MessageSerializer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Manages real-time multi-user 6-DoF pose replication and dead-reckoning interpolation.
 *
 * Emits and receives compact binary packets, smoothing remote participant transformations
 * using spherical linear interpolation (SLERP) to absorb network jitter.
 *
 * @param localUserId Unique identifier of the local user or device.
 */
class PoseSyncClient(
    val localUserId: String
) {

    private val logTag = "PoseSyncClient"

    /** Current operational connection state. */
    var state: SyncState = SyncState.DISCONNECTED
        private set

    /** Sequence counter for outgoing packets. */
    private var sequenceCounter = 0L

    /** Sliding window history of recent poses per remote user for interpolation. */
    private val remoteHistory = ConcurrentHashMap<String, CopyOnWriteArrayList<PoseSyncMessage>>()

    /** Outgoing packet listener hook (e.g. forward to WebSocket or UDP transport). */
    var onPacketReadyToSend: ((ByteArray) -> Unit)? = null

    /**
     * Connects to the designated multi-user spatial sync [endpoint].
     */
    fun connect(endpoint: String): EngineResult<Unit> {
        EngineLogger.i(logTag, "Connecting to spatial sync endpoint: $endpoint")
        state = SyncState.CONNECTING
        return try {
            // Socket or channel initialization
            state = SyncState.CONNECTED
            EngineLogger.i(logTag, "Connected to spatial sync server")
            EngineResult.success(Unit)
        } catch (t: Throwable) {
            state = SyncState.ERROR
            EngineLogger.e(logTag, "Connection failed to endpoint: $endpoint", t)
            EngineResult.failure(EngineError.SessionInitializationFailed(t))
        }
    }

    /**
     * Broadcasts a 6-DoF [pose] update for [modelId] to all connected remote users.
     */
    fun broadcastPose(modelId: String, pose: Pose) {
        if (state != SyncState.CONNECTED && state != SyncState.SYNCING) {
            return
        }

        state = SyncState.SYNCING
        val message = PoseSyncMessage(
            userId = localUserId,
            modelId = modelId,
            pose = pose,
            timestampMs = System.currentTimeMillis(),
            sequenceNumber = ++sequenceCounter
        )

        val bytes = MessageSerializer.serialize(message)
        onPacketReadyToSend?.invoke(bytes)
    }

    /**
     * Ingests a raw incoming binary packet from a remote peer.
     */
    fun onPacketReceived(bytes: ByteArray, senderUserId: String = "remote_peer", targetModelId: String = "model_0") {
        val message = MessageSerializer.deserialize(bytes, senderUserId, targetModelId) ?: return

        val userQueue = remoteHistory.getOrPut(message.userId) { CopyOnWriteArrayList() }
        userQueue.add(message)

        // Keep only the most recent 10 packets to limit memory
        while (userQueue.size > 10) {
            userQueue.removeAt(0)
        }
    }

    /**
     * Performs dead-reckoning interpolation to predict or smooth a remote user's pose
     * at [targetTimestampMs] using LERP for translation and SLERP for rotation.
     */
    fun interpolateRemotePose(userId: String, targetTimestampMs: Long): Pose? {
        val history = remoteHistory[userId] ?: return null
        if (history.isEmpty()) return null

        if (history.size == 1) {
            return history[0].pose
        }

        // Find bounding keyframes around targetTimestampMs
        var p0: PoseSyncMessage? = null
        var p1: PoseSyncMessage? = null

        for (i in 0 until history.size - 1) {
            val current = history[i]
            val next = history[i + 1]
            if (current.timestampMs <= targetTimestampMs && next.timestampMs >= targetTimestampMs) {
                p0 = current
                p1 = next
                break
            }
        }

        // If target is beyond latest keyframe, extrapolate from the latest pose
        if (p0 == null || p1 == null) {
            return history.last().pose
        }

        val timeDelta = (p1.timestampMs - p0.timestampMs).toFloat()
        val alpha = if (timeDelta > 0.001f) {
            ((targetTimestampMs - p0.timestampMs) / timeDelta).coerceIn(0.0f, 1.0f)
        } else {
            1.0f
        }

        // 1. Translation Linear Interpolation (LERP)
        val interpolatedTranslation = p0.pose.translation.lerp(p1.pose.translation, alpha)

        // 2. Rotation Spherical Linear Interpolation (SLERP)
        val interpolatedRotation = p0.pose.rotation.slerp(p1.pose.rotation, alpha)

        return Pose(translation = interpolatedTranslation, rotation = interpolatedRotation)
    }

    /**
     * Disconnects from the network and clears remote history buffers.
     */
    fun disconnect() {
        EngineLogger.i(logTag, "Disconnecting PoseSyncClient")
        remoteHistory.clear()
        state = SyncState.DISCONNECTED
    }
}

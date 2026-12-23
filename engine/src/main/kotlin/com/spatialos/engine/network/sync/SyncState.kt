package com.spatialos.engine.network.sync

/**
 * Operational state machine for multi-user network synchronization.
 */
enum class SyncState {
    /** Client is offline; network socket is closed. */
    DISCONNECTED,

    /** Establishing network connection or handshake. */
    CONNECTING,

    /** Network connection established; ready to exchange spatial packets. */
    CONNECTED,

    /** Actively streaming and receiving 60 Hz spatial pose updates. */
    SYNCING,

    /** Unrecoverable network transport, timeout, or protocol error. */
    ERROR
}

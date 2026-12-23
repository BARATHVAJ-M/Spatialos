package com.spatialos.engine.renderer.assets

import android.util.LruCache
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.nio.ByteBuffer

/**
 * In-memory LRU byte buffer cache for decoded 3D model assets (.glb / .gltf).
 * Prevents redundant flash storage I/O during repetitive asset instantiations.
 */
class ModelCache(maxBytes: Int = 64 * 1024 * 1024) {

    private val logTag = "ModelCache"

    private val cache = object : LruCache<String, ByteBuffer>(maxBytes) {
        override fun sizeOf(key: String, value: ByteBuffer): Int {
            return value.capacity()
        }

        override fun entryRemoved(evicted: Boolean, key: String, oldValue: ByteBuffer, newValue: ByteBuffer?) {
            if (evicted) {
                EngineLogger.d(logTag) { "Evicted cached model buffer: $key" }
            }
        }
    }

    /**
     * Retrieves a cached model [ByteBuffer] by [assetPath], or null if not cached.
     */
    fun get(assetPath: String): ByteBuffer? {
        val buffer = cache.get(assetPath)
        if (buffer != null) {
            EngineLogger.d(logTag) { "ModelCache hit: $assetPath" }
            return buffer.duplicate().apply { position(0) }
        }
        return null
    }

    /**
     * Stores a model [buffer] in the cache indexed by [assetPath].
     */
    fun put(assetPath: String, buffer: ByteBuffer) {
        cache.put(assetPath, buffer)
        EngineLogger.d(logTag) { "ModelCache stored: $assetPath (${buffer.capacity()} bytes)" }
    }

    /**
     * Removes an entry from the cache.
     */
    fun remove(assetPath: String): ByteBuffer? {
        return cache.remove(assetPath)
    }

    /**
     * Clears all cached buffers.
     */
    fun clear() {
        cache.evictAll()
        EngineLogger.i(logTag, "ModelCache cleared")
    }
}

package com.spatialos.engine.audio.player

import android.content.Context
import android.media.SoundPool
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads, decodes, and caches audio sample assets from the Android APK [assets/] directory
 * into memory via native [SoundPool].
 */
class AudioAssetLoader(private val context: Context) {

    private val logTag = "AudioAssetLoader"
    private val soundCache = ConcurrentHashMap<String, Int>()

    /**
     * Loads the designated audio [assetPath] into [soundPool] and returns its cached sound ID.
     * Returns 0 if loading failed.
     */
    fun loadSound(soundPool: SoundPool, assetPath: String): Int {
        val cached = soundCache[assetPath]
        if (cached != null) {
            return cached
        }

        return try {
            val afd = context.assets.openFd(assetPath)
            val soundId = soundPool.load(afd, 1)
            afd.close()
            soundCache[assetPath] = soundId
            EngineLogger.d(logTag) { "Loaded audio asset '$assetPath' (soundId=$soundId)" }
            soundId
        } catch (e: IOException) {
            EngineLogger.e(logTag, "Failed to load audio asset from '$assetPath'", e)
            0
        } catch (t: Throwable) {
            EngineLogger.e(logTag, "Unexpected error loading audio asset '$assetPath'", t)
            0
        }
    }

    /**
     * Checks if [assetPath] has already been loaded into memory.
     */
    fun isLoaded(assetPath: String): Boolean = soundCache.containsKey(assetPath)

    /**
     * Clears internal cached asset identifiers.
     */
    fun release() {
        soundCache.clear()
        EngineLogger.i(logTag, "AudioAssetLoader cache cleared")
    }
}

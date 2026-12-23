package com.spatialos.engine.audio.player

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.spatialos.engine.diagnostics.logging.EngineLogger

/**
 * Manages low-latency multi-stream spatialized audio playback using Android's native [SoundPool].
 *
 * Supports real-time independent left and right volume channel manipulation for binaural stereo panning.
 *
 * @param context Android Application or Activity context.
 * @param maxStreams Maximum simultaneous concurrent hardware audio mixing streams (defaults to 8).
 */
class AudioPlayer(
    private val context: Context,
    private val maxStreams: Int = 8
) {

    private val logTag = "AudioPlayer"

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(maxStreams)
        .setAudioAttributes(audioAttributes)
        .build()

    val assetLoader: AudioAssetLoader = AudioAssetLoader(context)

    /**
     * Plays an audio sample specified by [assetPath] with independent [leftVolume] and [rightVolume].
     *
     * @param assetPath APK asset path to audio sample (.wav, .ogg).
     * @param leftVolume Left ear gain factor [0.0, 1.0].
     * @param rightVolume Right ear gain factor [0.0, 1.0].
     * @param loop When true, streams infinitely until stopped.
     * @return Stream ID identifier for subsequent volume/pause manipulation, or 0 if playback failed.
     */
    fun playSound(
        assetPath: String,
        leftVolume: Float,
        rightVolume: Float,
        loop: Boolean = false
    ): Int {
        val soundId = assetLoader.loadSound(soundPool, assetPath)
        if (soundId == 0) {
            EngineLogger.w(logTag, "Cannot play audio: asset '$assetPath' failed to load")
            return 0
        }

        val clampedLeft = leftVolume.coerceIn(0.0f, 1.0f)
        val clampedRight = rightVolume.coerceIn(0.0f, 1.0f)
        val loopMode = if (loop) -1 else 0

        val streamId = soundPool.play(soundId, clampedLeft, clampedRight, 1, loopMode, 1.0f)
        if (streamId == 0) {
            EngineLogger.w(logTag, "SoundPool.play failed for asset '$assetPath'")
        }
        return streamId
    }

    /**
     * Updates stereo channel volumes of an active playing [streamId].
     */
    fun setVolume(streamId: Int, leftVolume: Float, rightVolume: Float) {
        if (streamId <= 0) return
        val clampedLeft = leftVolume.coerceIn(0.0f, 1.0f)
        val clampedRight = rightVolume.coerceIn(0.0f, 1.0f)
        soundPool.setVolume(streamId, clampedLeft, clampedRight)
    }

    /**
     * Pauses an active audio stream.
     */
    fun pause(streamId: Int) {
        if (streamId <= 0) return
        soundPool.pause(streamId)
    }

    /**
     * Resumes a previously paused audio stream.
     */
    fun resume(streamId: Int) {
        if (streamId <= 0) return
        soundPool.resume(streamId)
    }

    /**
     * Stops an active audio stream and frees its mixer slot.
     */
    fun stop(streamId: Int) {
        if (streamId <= 0) return
        soundPool.stop(streamId)
    }

    /**
     * Halts all active audio streams across the application.
     */
    fun stopAll() {
        soundPool.autoPause()
        EngineLogger.d(logTag) { "Stopped all active sound streams" }
    }

    /**
     * Releases native C++ audio resources and caches.
     */
    fun release() {
        EngineLogger.i(logTag, "Releasing native SoundPool allocations")
        soundPool.release()
        assetLoader.release()
    }
}

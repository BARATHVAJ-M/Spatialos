package com.spatialos.engine.audio.spatial

import android.content.Context
import com.spatialos.engine.audio.player.AudioPlayer
import com.spatialos.engine.core.contracts.IAudioModule
import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import java.util.concurrent.ConcurrentHashMap

/**
 * Primary implementation of the architectural [IAudioModule] contract.
 *
 * Coordinates 3D spatialized binaural audio rendering, listener orientation tracking,
 * and low-latency acoustic playback for spatial interactions and mechanical animations.
 *
 * @param context Android Application or Activity context.
 */
class SpatialAudioEngine(
    private val context: Context
) : IAudioModule {

    private val logTag = "SpatialAudioEngine"

    val listener: AudioListener = AudioListener()
    val audioPlayer: AudioPlayer = AudioPlayer(context)

    private val activeSources = ConcurrentHashMap<String, SpatialAudioSource>()

    /**
     * Synchronizes the virtual audio listener with current optical camera 6-DoF pose.
     */
    override fun updateListenerPose(headPose: Pose) {
        listener.updatePose(headPose)
    }

    /**
     * Emits a spatialized 3D acoustic event anchored at [worldPosition].
     *
     * Computes distance attenuation and azimuth ear gains, then dispatches playback
     * to the hardware mixer.
     *
     * @param soundAsset APK asset path to audio sample (.wav, .ogg).
     * @param worldPosition Real-world 3D metric coordinates of the acoustic source.
     */
    override fun playSpatialSound(soundAsset: String, worldPosition: Vector3f) {
        val source = SpatialAudioSource(position = worldPosition)
        val (leftVolume, rightVolume) = source.calculateSpatialGain(listener)

        val streamId = audioPlayer.playSound(soundAsset, leftVolume, rightVolume, loop = false)
        EngineLogger.d(logTag) {
            "Played spatial sound '$soundAsset' at $worldPosition (L=$leftVolume, R=$rightVolume, streamId=$streamId)"
        }
    }

    /**
     * Registers or updates a persistent 3D spatial audio source (e.g. for continuous hum or loop).
     */
    fun setSourcePosition(sourceId: String, position: Vector3f) {
        val source = activeSources.getOrPut(sourceId) { SpatialAudioSource(position) }
        source.position = position
    }

    /**
     * Removes an active spatial audio source.
     */
    fun removeSource(sourceId: String) {
        activeSources.remove(sourceId)
    }

    /**
     * Halts all active audio streams across the engine.
     */
    override fun stopAll() {
        audioPlayer.stopAll()
        EngineLogger.i(logTag, "Stopped all active spatial audio playback")
    }

    /**
     * Terminates audio subsystems and releases native C++ sound pool buffers.
     */
    fun destroy() {
        EngineLogger.i(logTag, "Destroying SpatialAudioEngine")
        activeSources.clear()
        audioPlayer.release()
    }
}

package com.spatialos.engine.audio.spatial

import com.spatialos.engine.core.math.Vector3f
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 3D spatial sound emitter anchored at a physical 3D world position.
 *
 * Implements physics-based inverse distance falloff and binaural constant-power stereo panning.
 *
 * @param position Physical metric world coordinates where the sound source is located.
 * @param rolloffFactor Steepness of acoustic attenuation with distance (default 1.0).
 * @param referenceDistanceMeters Distance threshold in meters before attenuation begins (default 1.0m).
 * @param maxDistanceMeters Cutoff distance beyond which acoustic volume is zero (default 20.0m).
 * @param baseVolume Base emitted acoustic volume factor [0.0, 1.0].
 */
class SpatialAudioSource(
    var position: Vector3f = Vector3f.ZERO,
    var rolloffFactor: Float = 1.0f,
    var referenceDistanceMeters: Float = 1.0f,
    var maxDistanceMeters: Float = 20.0f,
    var baseVolume: Float = 1.0f
) {

    /**
     * Calculates independent left and right ear gain multipliers relative to [listener].
     *
     * @param listener Current head pose and inter-aural axis orientation.
     * @return Pair containing normalized (leftVolume, rightVolume) in range [0.0, 1.0].
     */
    fun calculateSpatialGain(listener: AudioListener): Pair<Float, Float> {
        val listenerPos = listener.headPose.translation
        val toSource = position - listenerPos
        val distance = toSource.length()

        // 1. Distance Cutoff
        if (distance >= maxDistanceMeters) {
            return Pair(0.0f, 0.0f)
        }

        // 2. Inverse Distance Attenuation: A = 1 / (1 + rolloff * (d - dRef))
        val excessDist = max(0.0f, distance - referenceDistanceMeters)
        val attenuation = 1.0f / (1.0f + rolloffFactor * excessDist)

        // 3. Binaural Stereo Azimuth Panning via inter-aural right axis
        val rightDir = listener.getRightVector()
        val dirToSource = if (distance > 0.001f) toSource * (1.0f / distance) else Vector3f.ZERO
        val pan = rightDir.dot(dirToSource).coerceIn(-1.0f, 1.0f)

        // Constant-power panning law: L^2 + R^2 = 1
        val leftGain = sqrt(((1.0f - pan) * 0.5f).coerceAtLeast(0.0f))
        val rightGain = sqrt(((1.0f + pan) * 0.5f).coerceAtLeast(0.0f))

        val leftVolume = (baseVolume * attenuation * leftGain).coerceIn(0.0f, 1.0f)
        val rightVolume = (baseVolume * attenuation * rightGain).coerceIn(0.0f, 1.0f)

        return Pair(leftVolume, rightVolume)
    }
}

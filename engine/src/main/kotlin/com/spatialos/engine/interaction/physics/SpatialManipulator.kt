package com.spatialos.engine.interaction.physics

import com.spatialos.engine.core.math.Pose
import com.spatialos.engine.core.math.Ray3D
import com.spatialos.engine.core.math.Vector3f
import com.spatialos.engine.diagnostics.logging.EngineLogger
import com.spatialos.engine.scenegraph.model.ModelRegistry
import kotlin.math.abs

/**
 * Handles real-time 3D spatial grabbing, translation, momentum throwing,
 * anti-drop mid-air freeze, and floor boundary collisions.
 *
 * Anti-Drop Protection:
 * If hand tracking is momentarily lost or occluded (e.g., mechanic reaches around an engine part),
 * the held object transitions to [GrabState.FROZEN], pinning it in mid-air instead of dropping
 * it through the floor or into infinity. As soon as the user's hand re-enters the field of view,
 * interaction resumes seamlessly.
 *
 * @param modelRegistry Registry of active 3D models in the scene.
 * @param gravity World gravity acceleration vector in m/s² (default -9.81 m/s² on Y).
 * @param floorBounceRestitution Coefficient of restitution on floor impact (0.0 = no bounce, 1.0 = elastic).
 */
class SpatialManipulator(
    private val modelRegistry: ModelRegistry,
    val gravity: Vector3f = Vector3f(0f, -9.81f, 0f),
    val floorBounceRestitution: Float = 0.2f
) {
    private val logTag = "SpatialManipulator"

    enum class GrabState {
        IDLE,
        HOLDING,
        FROZEN,   // Anti-drop mid-air hold when hand tracking is lost
        RELEASED  // Free-falling under momentum and gravity
    }

    /** Current manipulation and physical state. */
    var state: GrabState = GrabState.IDLE
        private set

    /** Identifier of the currently grabbed 3D model instance, if any. */
    var grabbedModelId: String? = null
        private set

    /** Metric distance from optical camera/reticle to held object center. */
    var grabDistanceMeters: Float = 1.2f
        private set

    private var linearVelocity: Vector3f = Vector3f.ZERO
    private var lastGrabbedPosition: Vector3f = Vector3f.ZERO

    /** True when an object is actively held or frozen in mid-air. */
    val isHolding: Boolean
        get() = state == GrabState.HOLDING || state == GrabState.FROZEN

    /**
     * Grabs a model instance identified by [modelId] along the targeting [aimRay].
     */
    fun grab(modelId: String, aimRay: Ray3D, hitDistance: Float) {
        val model = modelRegistry.getModel(modelId) ?: return
        grabbedModelId = modelId
        grabDistanceMeters = hitDistance.coerceIn(0.2f, 5.0f)
        state = GrabState.HOLDING
        linearVelocity = Vector3f.ZERO
        lastGrabbedPosition = aimRay.getPoint(grabDistanceMeters)

        // Detach spatial anchor while actively dragging to permit free user movement
        model.detachAnchor()
        EngineLogger.i(logTag, "Grabbed model '$modelId' at distance $grabDistanceMeters m")
    }

    /**
     * Advances spatial manipulation and physical dynamics.
     *
     * @param aimRay Active gaze or hand reticle ray in world space.
     * @param hasValidHandTracking Whether neural hand tracking currently detects a confident hand pose.
     * @param floorY Current ground elevation coordinate (from FloorLeveler).
     * @param deltaTimeSec Frame delta time in seconds.
     */
    fun update(
        aimRay: Ray3D?,
        hasValidHandTracking: Boolean,
        floorY: Float,
        deltaTimeSec: Float
    ) {
        val modelId = grabbedModelId ?: return
        val model = modelRegistry.getModel(modelId) ?: run {
            reset()
            return
        }

        val dt = deltaTimeSec.coerceIn(0.001f, 0.1f)

        when (state) {
            GrabState.HOLDING -> {
                if (!hasValidHandTracking) {
                    // Anti-Drop Protection: Hand lost -> freeze mid-air immediately
                    state = GrabState.FROZEN
                    linearVelocity = Vector3f.ZERO
                    EngineLogger.d(logTag) { "Hand tracking lost while holding: entered FROZEN anti-drop state" }
                } else if (aimRay != null) {
                    val targetPos = aimRay.getPoint(grabDistanceMeters)
                    val rawVel = (targetPos - lastGrabbedPosition) / dt

                    // Clamp extreme velocity spikes from sensor jitter
                    val speed = rawVel.length()
                    val clampedVel = if (speed > 8.0f) rawVel * (8.0f / speed) else rawVel
                    linearVelocity = linearVelocity * 0.3f + clampedVel * 0.7f

                    lastGrabbedPosition = targetPos
                    val currentPose = model.getRootPose()
                    model.updateTransforms(Pose(targetPos, currentPose.rotation))
                }
            }

            GrabState.FROZEN -> {
                if (hasValidHandTracking && aimRay != null) {
                    // Hand returned: resume active holding
                    state = GrabState.HOLDING
                    lastGrabbedPosition = aimRay.getPoint(grabDistanceMeters)
                    linearVelocity = Vector3f.ZERO
                    EngineLogger.d(logTag) { "Hand tracking regained: resumed HOLDING state" }
                }
                // While frozen, object position remains rock-solid in mid-air
            }

            GrabState.RELEASED -> {
                // Apply gravity and aerodynamic drag
                linearVelocity = linearVelocity + gravity * dt
                linearVelocity = linearVelocity * (1.0f - 0.2f * dt)

                var newPos = lastGrabbedPosition + linearVelocity * dt

                // Floor collision detection against FloorLeveler elevation
                val floorContactY = floorY + 0.05f
                if (newPos.y <= floorContactY) {
                    newPos = Vector3f(newPos.x, floorContactY, newPos.z)

                    if (abs(linearVelocity.y) > 0.4f) {
                        // Inelastic bounce off ground
                        linearVelocity = Vector3f(
                            linearVelocity.x * 0.7f,
                            -linearVelocity.y * floorBounceRestitution,
                            linearVelocity.z * 0.7f
                        )
                    } else {
                        // Friction brings object to resting stop
                        linearVelocity = Vector3f.ZERO
                        state = GrabState.IDLE
                        grabbedModelId = null
                        EngineLogger.d(logTag) { "Model '$modelId' rested on floor at Y=$floorContactY m" }
                    }
                }

                lastGrabbedPosition = newPos
                val currentPose = model.getRootPose()
                model.updateTransforms(Pose(newPos, currentPose.rotation))
            }

            GrabState.IDLE -> {
                // Nothing to update
            }
        }
    }

    /**
     * Releases the currently held object.
     *
     * @param withMomentum If true, imparts release velocity so the object follows a physics trajectory.
     */
    fun release(withMomentum: Boolean = true) {
        if (state == GrabState.HOLDING || state == GrabState.FROZEN) {
            val modelId = grabbedModelId
            if (withMomentum) {
                // Clamp release speed to safe bounds (max 6 m/s)
                val speed = linearVelocity.length()
                if (speed > 6.0f) {
                    linearVelocity = linearVelocity * (6.0f / speed)
                }
                state = GrabState.RELEASED
                EngineLogger.i(logTag, "Released model '$modelId' with momentum (${linearVelocity.length()} m/s)")
            } else {
                state = GrabState.IDLE
                grabbedModelId = null
                linearVelocity = Vector3f.ZERO
                EngineLogger.i(logTag, "Released model '$modelId' statically")
            }
        }
    }

    /**
     * Resets manipulator state and clears held references.
     */
    fun reset() {
        state = GrabState.IDLE
        grabbedModelId = null
        linearVelocity = Vector3f.ZERO
        lastGrabbedPosition = Vector3f.ZERO
    }
}

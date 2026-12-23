package com.spatialos.engine.scenegraph.state

import com.spatialos.engine.scenegraph.animation.AnimationState
import com.spatialos.engine.scenegraph.model.ModelInstance

/**
 * Immutable snapshot of the current 3D spatial scene state.
 *
 * Utilized by the diagnostic telemetry layer, HUD overlay renderer, and Flutter bridge
 * to display real-time scene statistics without mutating or locking internal engine data structures.
 *
 * @param activeModelCount Total number of 3D models currently anchored in the scene.
 * @param activeModelIds List of UUIDs of all currently placed models.
 * @param selectedModelId Identifier of the actively selected model, or null if none.
 * @param selectedPartName Name of the actively selected mechanical part, or null if none.
 * @param animationState Current exploded-view animation state.
 * @param animationProgress Normalized disassembly progress (0.0 to 1.0).
 * @param timestampNs Monotonic system timestamp when this snapshot was captured.
 */
data class SceneState(
    val activeModelCount: Int,
    val activeModelIds: List<String>,
    val selectedModelId: String? = null,
    val selectedPartName: String? = null,
    val animationState: AnimationState = AnimationState.IDLE,
    val animationProgress: Float = 0.0f,
    val timestampNs: Long = System.nanoTime()
) {
    companion object {
        /** Default empty scene state before any models are loaded. */
        val EMPTY = SceneState(
            activeModelCount = 0,
            activeModelIds = emptyList(),
            selectedModelId = null,
            selectedPartName = null,
            animationState = AnimationState.IDLE,
            animationProgress = 0.0f
        )

        /**
         * Captures a point-in-time [SceneState] snapshot from active engine components.
         */
        fun capture(
            models: List<ModelInstance>,
            selectedModelId: String?,
            selectedPartName: String?,
            animationState: AnimationState,
            animationProgress: Float
        ): SceneState {
            val ids = ArrayList<String>(models.size)
            for (i in models.indices) {
                ids.add(models[i].modelId)
            }
            return SceneState(
                activeModelCount = models.size,
                activeModelIds = ids,
                selectedModelId = selectedModelId,
                selectedPartName = selectedPartName,
                animationState = animationState,
                animationProgress = animationProgress
            )
        }
    }
}

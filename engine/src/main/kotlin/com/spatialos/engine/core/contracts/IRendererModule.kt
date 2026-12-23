package com.spatialos.engine.core.contracts

import com.spatialos.engine.core.error.EngineResult
import com.spatialos.engine.core.math.Matrix4f
import com.spatialos.engine.core.math.Pose

/**
 * Architectural contract governing hardware-accelerated 3D PBR rendering.
 */
interface IRendererModule {

    /** Initializes the rendering engine and associates it with the display surface. */
    fun init(surface: Any, width: Int, height: Int): EngineResult<Unit>

    /** Handles viewport resizing (e.g. device rotation, window resize). */
    fun onSurfaceResized(width: Int, height: Int)

    /** Renders a single 3D frame synchronized with camera optics and lighting. */
    fun renderFrame(cameraPose: Pose, viewMatrix: Matrix4f, projMatrix: Matrix4f)

    /** Ingests and prepares a 3D asset (.glb/.gltf) for rendering. */
    fun loadModel(modelId: String, assetPath: String): EngineResult<Unit>

    /** Unloads a 3D model and frees its GPU vertex/index buffers. */
    fun removeModel(modelId: String): EngineResult<Unit>

    /** Cleans up the rendering context and releases the GPU swapchain. */
    fun destroy()
}

package com.spatialos.engine.core.types

/**
 * 3D asset file formats supported for hardware ingestion by the engine.
 */
enum class ModelFormat {
    /** Binary glTF 2.0 (.glb) container containing embedded buffers and textures. */
    GLB,

    /** Text glTF 2.0 (.gltf) with external JSON descriptors and separate buffers. */
    GLTF
}

package com.spatialos.engine.renderer.materials

/**
 * Supported PBR and unlit shading variants in the rendering subsystem.
 */
enum class MaterialVariant(val assetFileName: String) {
    PBR_OPAQUE("materials/pbr_opaque.filamat"),
    PBR_TRANSPARENT("materials/pbr_transparent.filamat"),
    UNLIT("materials/unlit.filamat"),
    RETICLE("materials/reticle.filamat")
}

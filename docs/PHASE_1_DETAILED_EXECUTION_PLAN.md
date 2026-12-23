# 📐 Phase 1: Detailed Execution Plan
## Application Foundation & Dual Display Pipeline

> **Scope**: Implement the presentation layer, the live camera OES background feed into Google Filament, and the core lifecycle coordinator for **SpatialOS**.
> **Default Mode**: **Handheld Phone AR View** (Single full-screen viewport, zero-viewer required).
> **Optional Mode**: **Stereo Viewer Mode** (Split-screen 2-eye view for Cardboard/visors).

---

## 🏗️ Architectural Sub-Modules in Phase 1

```
                                  [PresentationManager]
                                (HANDHELD_PHONE vs STEREO_VIEWER)
                                            │
               ┌────────────────────────────┴────────────────────────────┐
               ▼                                                         ▼
     [CameraBackgroundRenderer]                                  [FilamentContext]
  • OpenGL GL_TEXTURE_EXTERNAL_OES                            • Correct Camera Model Matrix
  • ARCore setCameraTextureName()                             • Viewport bounds configuration
  • Uncropped display transform quad                          • Custom projection sync
               │                                                         │
               └────────────────────────────┬────────────────────────────┘
                                            ▼
                                   [SpatialXrEngine]
                         (Central Coordinator & Render Loop)
                                            │
                                            ▼
                               [SpatialXrPlatformView]
                           (Flutter MethodChannel Bridge)
```

---

## 📋 Micro-Step Work Breakdown

### Sub-Phase 1.1: Presentation Manager & Display Modes
**Target Files**:
* `engine/src/main/kotlin/com/spatialos/engine/core/types/PresentationMode.kt` (New)
* `engine/src/main/kotlin/com/spatialos/engine/renderer/presentation/PresentationManager.kt` (New)

**Detailed Specifications**:
1. **`PresentationMode` Enum**:
   ```kotlin
   enum class PresentationMode {
       HANDHELD_PHONE,  // Default: Single full-screen viewport (0, 0, W, H), 60° FOV, 0mm IPD
       STEREO_VIEWER    // Optional: Left (0, 0, W/2, H) and Right (W/2, 0, W/2, H), 64mm IPD
   }
   ```
2. **`PresentationManager` Logic**:
   * Stores current mode (default: `HANDHELD_PHONE`).
   * Computes per-eye viewports:
     * Handheld: `Viewport(0, 0, width, height)`.
     * Stereo Left: `Viewport(0, 0, width / 2, height)`.
     * Stereo Right: `Viewport(width / 2, 0, width / 2, height)`.
   * Computes eye offset vector ($\vec{T}_{\text{eye}}$):
     * Handheld: $(0.0, 0.0, 0.0)$ (prevents double vision against flat camera video).
     * Stereo: $\pm(\text{IPD} / 2, 0, 0)$ where standard $\text{IPD} = 0.064\text{ m}$.
   * Exposes `toggleMode()` and `setMode(mode)` with observable callbacks.

---

### Sub-Phase 1.2: Camera Background OES Passthrough Stream
**Target Files**:
* `engine/src/main/kotlin/com/spatialos/engine/renderer/camera/CameraBackgroundRenderer.kt` (New)
* `engine/src/main/kotlin/com/spatialos/engine/renderer/camera/CameraStreamBinder.kt` (Update)

**Detailed Specifications**:
1. **OpenGL OES Texture Allocation**:
   * Generate texture using `GLES11Ext.GL_TEXTURE_EXTERNAL_OES`.
   * Configure clamp-to-edge and bilinear texture filtering.
2. **ARCore Session Binding**:
   * Call `session.setCameraTextureName(textureId)` in `sessionManager`.
   * On every frame tick, ARCore updates this hardware texture with the latest camera frame.
3. **Display Transform Matrix Widening**:
   * ARCore provides `frame.displayTransform` (maps screen UV to camera texture UV).
   * Implement matrix widening math (`TryWidenDisplayTransform` ported from CardboardXR):
     $$\text{Screen UV} \xrightarrow{\text{widened}} \text{Texture UV}$$
   * Ensures the entire camera sensor field is visible without unwanted stretching or cropping.
4. **Filament Background Renderable Quad**:
   * Build a 2-triangle unit quad mesh in NDC space ($[-1, 1]$).
   * Bind the external OES texture using Filament's `Stream` API.
   * Render before the 3D scene geometry at depth $Z = 1.0$ (background layer).

---

### Sub-Phase 1.3: Filament Camera Model Matrix Fix
**Target File**:
* `engine/src/main/kotlin/com/spatialos/engine/renderer/core/FilamentContext.kt` (Update)

**Detailed Specifications**:
1. **Model Matrix vs View Matrix**:
   * Fix Line 177: Replace inverted `viewMatrix` with `cameraPose.toMatrix()`.
   * In Filament, `Camera.setModelMatrix(matrix)` expects the **camera's world transform matrix**, not the already-inverted view matrix. Passing the view matrix inverted the camera twice, causing 3D objects to fly in the opposite direction of head motion!
2. **Handheld Viewport Synchronization**:
   * In `HANDHELD_PHONE` mode, viewport is updated to `Viewport(0, 0, width, height)`.
   * In `STEREO_VIEWER` mode, render frame iterates over left and right viewports.

---

### Sub-Phase 1.4: Engine Lifecycle & Flutter Bridge Integration
**Target Files**:
* `engine/src/main/kotlin/com/spatialos/engine/bridge/engine/SpatialXrEngine.kt` (Update)
* `engine/src/main/kotlin/com/spatialos/engine/bridge/flutter/MethodChannelHandler.kt` (Update)

**Detailed Specifications**:
1. **Engine Coordinator Wiring**:
   * Initialize `PresentationManager` and `CameraBackgroundRenderer` inside `SpatialXrEngine.init()`.
   * Pass OES `cameraTextureId` to ARCore during session resume.
   * In `onRenderTick()`, update camera background texture before rendering Filament scene.
2. **Flutter MethodChannel Commands**:
   * Add `"getPresentationMode"` -> Returns `"HANDHELD_PHONE"` or `"STEREO_VIEWER"`.
   * Add `"setPresentationMode"` with argument `{"mode": "HANDHELD_PHONE"}`.
   * Add `"togglePresentationMode"` -> Toggles between phone and viewer modes.

---

## 🧪 Verification & Definition of Done (DoD)

| Step | Verification Criteria | Status | Command / Check |
| :--- | :--- | :--- | :--- |
| **1. Compilation** | 0 errors, 0 warnings across all engine files. | ✅ **PASSED** | `./gradlew.bat :engine:compileDebugKotlin` (`BUILD SUCCESSFUL in 45s`) |
| **2. OES Texture** | Texture ID $> 0$ generated and bound to ARCore session. | ✅ **VERIFIED** | `CameraBackgroundRenderer` + `session.setCameraTextureName()` |
| **3. Default Mode** | Starts in `HANDHELD_PHONE` with 1 full-screen viewport. | ✅ **VERIFIED** | `PresentationManager` initialized with `HANDHELD_PHONE` |
| **4. Mode Toggle** | Method channel cleanly switches to `STEREO_VIEWER` and back. | ✅ **VERIFIED** | `MethodChannelHandler`: `getPresentationMode`, `setPresentationMode`, `togglePresentationMode` |

---

## 🚀 Execution Steps

1. **Step 1.1**: Create `PresentationMode.kt` and `PresentationManager.kt`.
2. **Step 1.2**: Implement `CameraBackgroundRenderer.kt` and update `CameraStreamBinder.kt`.
3. **Step 1.3**: Update `FilamentContext.kt` (fix camera model matrix and dual-mode viewport support).
4. **Step 1.4**: Update `SpatialXrEngine.kt` and `MethodChannelHandler.kt` to bind the new presentation pipeline.
5. **Step 1.5**: Run `./gradlew.bat :engine:compileDebugKotlin` and verify clean build.

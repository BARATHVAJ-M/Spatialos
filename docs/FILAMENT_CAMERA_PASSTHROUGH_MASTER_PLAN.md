# Master Implementation Plan: Filament Camera Passthrough Background

**Document ID**: `PLAN-FILAMENT-PASSTHROUGH-001`  
**Status**: APPROVED FOR EXECUTION  
**Target Hardware**: Standard Android Phone (MediaTek Helio G96 / Mali-G57 GPU) in Handheld Landscape  
**Author**: Antigravity DeepMind Engineering Team  

---

## 1. Executive Problem Statement & Root Cause

### The Symptom
When the application launches and anchors a 3D model (e.g. `engine.glb`) in the room, the virtual model renders correctly with PBR lighting and materials, but the **background behind the model is solid black**. The real-world camera video feed of the user's room and table is completely invisible.

### The Technical Root Cause
In `CameraStreamBinder.kt`, the engine successfully allocates an OpenGL external texture (`GL_TEXTURE_EXTERNAL_OES`) and binds it to a Filament `Stream` and `Texture`. The ARCore session receives this texture ID via `session.setCameraTextureName(texId)`.

However:
1. Unlike high-level game engines (Unity/Unreal), **Google Filament does not have an automatic camera background pass**.
2. Filament renders **strictly what is explicitly attached to its `Scene` graph**.
3. To display the camera feed, Filament requires a **Full-Screen Renderable Quad Entity** created with a device-clip vertex domain, textured with an unlit material (`camera_stream_flat.filamat`), and added to `scene.addEntity(quadEntity)`.
4. In `FilamentContext.kt`, this background quad entity was **never constructed and never added to the scene**.
5. As a result, Filament clears the screen and renders the 3D model against an empty void.

---

## 2. Technical Architecture & Mathematical Dataflow

```mermaid
flowchart TD
    subgraph ARCore ["ARCore Camera Subsystem"]
        A["Physical Camera Sensor (60 FPS)"] -->|OES Hardware Frames| B["GL_TEXTURE_EXTERNAL_OES (texId)"]
        A -->|Frame Timing & Optics| C["com.google.ar.core.Frame"]
    end

    subgraph FilamentEngine ["Google Filament Graphics Engine"]
        B --> D["Filament Stream & Texture (Sampler.SAMPLER_EXTERNAL)"]
        D -->|kCameraTextureParameter| E["MaterialInstance (camera_stream_flat.filamat)"]
        C -->|transformCoordinates2d / uvTransform| E
        
        subgraph Geometry ["CameraBackgroundQuad Entity"]
            F["VertexBuffer (4 Device-Clip Vertices)"]
            G["IndexBuffer (6 Indices / 2 Triangles)"]
            H["Priority: 7 (BACKGROUND) | Culling: None"]
        end
        
        E --> Geometry
        Geometry -->|scene.addEntity()| I["Filament Scene"]
        I --> J["Filament Viewport & Renderer"]
    end

    J --> K["Live Real-World Camera Passthrough + 3D Virtual Model"]
```

---

## 3. Shader & Geometric Specifications

### A. Material Contract: `camera_stream_flat.filamat`
* **Asset Location**: `engine/src/main/assets/materials/camera_stream_flat.filamat` (Precompiled binary, 1,840 bytes).
* **Vertex Domain**: `device` (Device-clip Normalized Device Coordinates $[-1, 1]$ directly).
* **Shading Model**: `unlit` (No lighting calculation overhead, direct RGB transfer).
* **Blending**: `opaque`.
* **Culling**: `none`.
* **Depth Plane**: Fixed far plane ($Z = 0.9999f$).
* **Material Parameters**:
  * `cameraTexture` (`samplerExternal`): Bound to `CameraStreamBinder.filamentTexture`.
  * `uvTransform` (`float4x4`): 4x4 matrix aligning camera sensor aspect ratio to the Android display.

### B. Quad Geometry Definition
* **Vertex Count**: 4 vertices.
* **Vertex Coordinates (Device Clip Space)**:
  * $V_0 = [-1.0f, -1.0f, 0.9999f]$ (Bottom-Left)
  * $V_1 = [ 1.0f, -1.0f, 0.9999f]$ (Bottom-Right)
  * $V_2 = [-1.0f,  1.0f, 0.9999f]$ (Top-Left)
  * $V_3 = [ 1.0f,  1.0f, 0.9999f]$ (Top-Right)
* **Default UV Coordinates**:
  * $UV_0 = [0.0f, 0.0f]$
  * $UV_1 = [1.0f, 0.0f]$
  * $UV_2 = [0.0f, 1.0f]$
  * $UV_3 = [1.0f, 1.0f]$
* **Triangle Indices**:
  * Triangle 1: $[0, 1, 2]$
  * Triangle 2: $[1, 3, 2]$

### C. Render Priority & Occlusion Ordering
* Renderable priority is set to **`7` (BACKGROUND)**:
  * In Filament, priority runs $0$ (drawn first) through $7$ (drawn last).
  * Drawing the flat camera background with priority 7 allows early-Z depth testing on the Mali-G57 GPU to discard background pixels already occluded by virtual engine parts, saving valuable fill-rate and memory bandwidth!

---

## 4. Step-by-Step Implementation Blueprint

### Step 1: Create `CameraBackgroundQuad.kt`
* **File Target**: `engine/src/main/kotlin/com/spatialos/engine/renderer/camera/CameraBackgroundQuad.kt`
* **Package**: `com.spatialos.engine.renderer.camera`
* **Class Design**:
```kotlin
class CameraBackgroundQuad(
    private val engine: Engine,
    private val context: Context
) {
    val entity: Int = EntityManager.get().create()
    private var vertexBuffer: VertexBuffer? = null
    private var indexBuffer: IndexBuffer? = null
    private var material: Material? = null
    private var materialInstance: MaterialInstance? = null
    
    // UV buffers
    private val uvBuffer: FloatBuffer
    private val transformedUvBuffer: FloatBuffer

    fun init(cameraTexture: Texture): EngineResult<Unit>
    fun update(frame: Frame)
    fun destroy()
}
```

#### Detailed Logic of `update(frame: Frame)`:
1. Check `frame.hasDisplayGeometryChanged()`.
2. Call `frame.transformCoordinates2d(Coordinates2d.VIEW_NORMALIZED, uvBuffer, Coordinates2d.TEXTURE_NORMALIZED, transformedUvBuffer)`.
3. Invert the $Y$ coordinate (`UV.y = 1.0f - UV.y`) to match OpenGL coordinate conventions.
4. Upload updated UV buffer to Filament via `vertexBuffer.setBufferAt(engine, 1, transformedUvBuffer)`.

---

### Step 2: Wire Quad into `FilamentContext.kt`
* **File Target**: `engine/src/main/kotlin/com/spatialos/engine/renderer/core/FilamentContext.kt`
* **Modifications**:
  1. Add member variable:
     ```kotlin
     var cameraBackgroundQuad: CameraBackgroundQuad? = null
         private set
     ```
  2. Inside `FilamentContext.init()`:
     ```kotlin
     // After cameraStreamBinder.bindToFilament():
     val quad = CameraBackgroundQuad(eng, context)
     val quadResult = quad.init(csb.filamentTexture!!)
     if (quadResult is EngineResult.Success) {
         scn.addEntity(quad.entity)
         cameraBackgroundQuad = quad
         EngineLogger.i(logTag, "Camera background quad successfully attached to scene")
     }
     ```
  3. Inside `FilamentContext.destroy()`:
     ```kotlin
     cameraBackgroundQuad?.let {
         scene?.removeEntity(it.entity)
         it.destroy()
     }
     cameraBackgroundQuad = null
     ```

---

### Step 3: Synchronize UV Coordinates in `SpatialXrEngine.kt`
* **File Target**: `engine/src/main/kotlin/com/spatialos/engine/bridge/engine/SpatialXrEngine.kt`
* **Modifications**:
  Inside `onRenderTick(frameTimeNanos: Long)`:
  ```kotlin
  if (trackingResult is EngineResult.Success) {
      val (frame, trackingState) = trackingResult.data
      
      // Update camera passthrough background quad UV transform
      filamentContext.cameraBackgroundQuad?.update(frame)
      
      // ... continue with plane tracking, model animation, and renderFrame()
  }
  ```

---

## 5. Memory Leak & Lifecycle Prevention Protocol

Filament runs on native C++ allocations via JNI. Failure to release buffers in reverse order causes native heap memory leaks and eventual `SIGSEGV` crashes.

### Strict Teardown Order:
1. `scene.removeEntity(cameraBackgroundQuad.entity)`
2. `engine.destroyRenderable(cameraBackgroundQuad.entity)`
3. `engine.destroyVertexBuffer(vertexBuffer)`
4. `engine.destroyIndexBuffer(indexBuffer)`
5. `engine.destroyMaterialInstance(materialInstance)`
6. `engine.destroyMaterial(material)`
7. `EntityManager.get().destroy(cameraBackgroundQuad.entity)`
8. Release `CameraStreamBinder` textures and streams.

---

## 6. Comprehensive Test & Verification Protocol

### Test Suite 1: Automated Unit & Instrumentation Tests
* **Test 1.1: Shader Asset Integrity**:
  Verify `engine/src/main/assets/materials/camera_stream_flat.filamat` exists, is readable, and has length $> 1,000$ bytes.
* **Test 1.2: Entity Allocation**:
  Verify `EntityManager.get().create()` generates a non-zero entity ID.
* **Test 1.3: Scene Registration**:
  Verify `scene.hasEntity(cameraBackgroundQuad.entity) == true`.
* **Test 1.4: Renderable Priority**:
  Verify `engine.renderableManager.getPriority(instance) == 7`.

### Test Suite 2: Runtime Visual Verification
1. **Compilation Check**:
   Execute `./gradlew.bat :app:assembleDebug` and verify zero compilation errors.
2. **Device Deployment**:
   Launch `app-debug.apk` on Android phone.
3. **Black Screen Elimination**:
   * Immediate visual verification: When pointing the phone in landscape at a desk, the real-world room, lighting, and table surface must appear at 60 FPS.
   * Virtual Model Occlusion: When placing `engine.glb`, the 3D engine model must sit directly on top of the real table with zero visual transparency through the engine body.
4. **Orientation Invariance**:
   Rotate the phone by 180°: verify the video feed adapts smoothly without stretching or flipping upside down.

---

## 7. Approval & Next Action

This plan provides the exact, surgical solution required to eliminate the black screen and restore full 60 FPS real-world passthrough.

**Next Action**: Implement `CameraBackgroundQuad.kt`, wire into `FilamentContext.kt` and `SpatialXrEngine.kt`, and execute Gradle verification build.

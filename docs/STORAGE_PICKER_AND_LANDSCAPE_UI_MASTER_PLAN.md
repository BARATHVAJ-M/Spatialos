# Master Implementation Plan: Subsystem 8 2D Storage Picker & Landscape UI

**Document ID**: `PLAN-STORAGE-PICKER-LANDSCAPE-UI-001`  
**Status**: DRAFT FOR ARCHITECTURAL APPROVAL  
**Target Hardware**: Standard Android Phone (MediaTek Helio G96 / Mali-G57 GPU) in Handheld Landscape  
**Author**: Antigravity DeepMind Engineering Team (Staff Mobile Architecture & XR Design)  

---

## 1. Executive Summary & Problem Statement

### The Missing Subsystem 8 Capabilities
In our comprehensive engine audit, Subsystem 8 scored **30% completion**. The engine has the mathematical capability to load binary glTF (`.glb`) files from storage (`ModelLoader.loadModelFromFile`), but:
1. **Orphaned File Loader**: `FilamentContext` and `SpatialXrEngine` only expose `loadModel(modelId, assetPath: String)` for hardcoded Android APK assets. There is no API to anchor or place a `.glb` file selected from the phone's local storage (Downloads, SD card, Documents).
2. **Missing 2D Storage Picker**: Users cannot choose between models or browse phone files; the application is hardcoded to spawn only `models/engine.glb`.
3. **Outdated Boxy UI Layout**: The current UI uses sharp-cornered rectangular boxes, deprecated glassmorphism/blurs, and lack the handheld landscape ergonomics required by the design specification.
4. **Missing Help & Guidance System**:
   * No auto-dismissing onboarding guidance toast on startup.
   * No persistent `[ ? ]` Help/Guide modal explaining gestures and inspection tools.
   * No 3-button bottom dock for the 3 MVP features (`[ LABELS ]`, `[ HIDE ]`, `[ CUT ]`).

---

## 2. Handheld Landscape Ergonomics & Design Standards

### A. Physical Form Factor & Two-Handed Ergonomics
* **Strict Fixed Landscape Mode**: Locked via `android:screenOrientation="landscape"`.
* **Hand 1 (Holding Hand)**: Firmly grasps the smartphone, pointing the rear camera at the desk/table or floor.
* **Hand 2 (Interaction Hand)**: Moves freely in front of the camera (30 cm – 70 cm away) to perform **Index-Thumb Pinch gestures** and aim raycasts.
* **Thumb Touch Fallback**: The holding thumb can directly tap on-screen UI buttons at any time.

```
┌────────────────────────────────────────────────────────────────────────┐
│                   TWO-HANDED LANDSCAPE USAGE MODEL                     │
├────────────────────────────────────────────────────────────────────────┤
│ • Hand 1 (Left): Grips phone, aims camera at tabletop, thumb on dock  │
│ • Hand 2 (Right): Free hand in front of camera, pinching & pointing   │
│ • No VR headset needed. 100% everyday Android smartphone experience.   │
└────────────────────────────────────────────────────────────────────────┘
```

### B. Visual Styling & Branding Standard
* **Strict Dual-Tone Palette**:
  * **Primary Accent**: `#1D4ED8` (Royal Blue)
  * **Void / Background**: `#000000` (Pure Black)
  * **Contrast & Typography**: `#FFFFFF` (Pure White)
  * **Secondary / Badges**: `#94A3B8` (Slate Silver)
* **Universal Typography**: `GoogleFonts.nunito()` / `Nunito` font universally across all titles, badges, and labels.
* **Strict Modern Rounded Corners**:
  * **Windows & Dialogs**: `rounded-2xl` (20px to 24px corner radius).
  * **Cards & Model List Rows**: `rounded-xl` (14px to 16px corner radius).
  * **Buttons & Badges**: `rounded-full` (Capsule Pills) or 12px smooth radius.
  * ❌ Absolutely **NO boxy 90° sharp corners**.
* **Zero Visual Clutter**:
  * Flat, solid opaque surfaces with crisp 1.5px – 2px solid `#1D4ED8` borders.
  * ❌ NO glassmorphism / background blurs (which lag Mali-G57 GPU).
  * ❌ NO drop shadows or heavy glows.
  * ❌ NO hover delays; instantaneous state toggles.

---

## 3. UI/UX Architecture & The 4 Landscape States

```mermaid
flowchart TD
    A["App Launch (Fixed Landscape)"] --> B["State 1: Camera Passthrough Active
    • 5s Auto-Dismiss Guidance Toast
    • Persistent [ ? ] Help Button (Top Right)
    • Top Bar: [ 📁 Models ] & [ Mode: Handheld ]"]

    B -->|Tap / Pinch '[ 📁 Models ]'| C["State 2: 2D Storage Picker Window (rounded-2xl)
    • Built-in Models (Engine V4, Sci-Fi Helmet)
    • [ + Open .GLB from Phone Storage... ]
    • Model Metadata & Thumbnail"]

    C -->|Select .GLB Model| D["State 3: Surface Placement
    • Tabletop Surface Detection Active
    • Tap / Pinch Table to Anchor"]

    D -->|Model Placed| E["State 4: 3D Model Inspection Workspace
    • 3D Model Anchored on Table (60 FPS PBR)
    • Bottom 4-Button Capsule Dock:
      [ (🏷️) LABELS ]  [ (👁️) HIDE ]  [ (✂️) CUT ]  [ (💥) EXPLODE ]
    • 3D Leader Lines & Floating Nunito Badges"]
```

---

## 4. Deep Technical Specification of Subsystem 8 Components

```
┌────────────────────────────────────────────────────────────────────────┐
│                   SUBSYSTEM 8 TECHNICAL PILLARS                        │
├────────────────────────────────────────────────────────────────────────┤
│ 1. Storage File Engine     : Native File -> ByteBuffer -> Filament GPU│
│ 2. 2D Storage Picker Modal : Built-in glB + Android SAF Document Picker│
│ 3. Onboarding Guidance     : 5-Second Auto-Dismissing Landscape Toast  │
│ 4. Persistent Help Modal   : Top-Right Round Button -> Guidance Card   │
│ 5. Bottom 4-Button Dock    : Rounded Capsule Pill for 3 MVP Features   │
│ 6. 2D Leader Line Overlay  : Hardware-Accelerated Projection Canvas     │
└────────────────────────────────────────────────────────────────────────┘
```

---

### Component 1: Storage File Loading Pipeline

#### The Current Missing Link
In `FilamentContext.kt`:
```kotlin
// Currently only supports APK assets:
override fun loadModel(modelId: String, assetPath: String): EngineResult<Unit>
```
However, in `ModelLoader.kt`, the method `loadModelFromFile(file: File)` already exists:
```kotlin
fun loadModelFromFile(file: File): EngineResult<FilamentAsset>
```

#### The Architecture Fix
1. **In `FilamentContext.kt`**:
   Add `loadModelFromFile(modelId: String, file: File): EngineResult<Unit>`:
   ```kotlin
   fun loadModelFromFile(modelId: String, file: File): EngineResult<Unit> {
       val ldr = modelLoader ?: return EngineResult.failure(...)
       val reg = assetRegistry ?: return EngineResult.failure(...)
       val result = ldr.loadModelFromFile(file)
       return when (result) {
           is EngineResult.Success -> {
               reg.registerAsset(modelId, result.data)
               EngineResult.success(Unit)
           }
           is EngineResult.Failure -> EngineResult.failure(result.error)
       }
   }
   ```
2. **In `SpatialXrEngine.kt`**:
   Add `placeModelFromFile(file: File, screenX: Float, screenY: Float): EngineResult<String>`:
   * Performs raycast against detected tabletop plane at `(screenX, screenY)`.
   * Creates an ARCore real-world `SpatialAnchor`.
   * Loads the model file into Filament via `filamentContext.loadModelFromFile(modelId, file)`.
   * Builds the `SceneNodeTree`, caches initial resting local transforms, and binds to `modelRegistry`.
   * Returns `EngineResult.success(modelId)`.

3. **Android SAF (Storage Access Framework) Integration**:
   When the user taps `[ + Open .GLB from Phone Storage... ]`:
   * Invokes Android `ActivityResultContracts.GetContent()` with MIME type `*/*` or `.glb`.
   * Copies the chosen input stream to app private cache: `cacheDir/imported_model.glb`.
   * Passes the cached `File` to `engine.placeModelFromFile()`.
   * Guarantees compatibility across Android 10, 11, 12, 13, and 14 without scoped storage permission errors!

---

### Component 2: 2D Storage Picker Modal Window (`rounded-2xl`)

* **Window Style**: Modern floating dialog (`rounded-2xl`, background `#000000`, border `2px solid #1D4ED8`, padding 20dp).
* **Model Selection List**:
  1. **Industrial V4 Engine** (`models/engine.glb`):
     * Badge: `BUILT-IN · 6 SUB-PARTS`
     * Subtitle: *"High-performance mechanical combustion engine with bilingual torque specs."*
  2. **Sci-Fi Battle Helmet** (`models/helmet.glb`):
     * Badge: `BUILT-IN · PBR METALLIC`
     * Subtitle: *"Complex metallic surface exploration asset."*
  3. **Custom Model from Storage**:
     * Button: `[ + Open .GLB from Phone Storage... ]` (Capsule pill, `#1D4ED8`, White text).
* **Selection Action**:
  * Selecting any row highlights it in `#1D4ED8`, closes the modal, and spawns the model on the detected table.

---

### Component 3: Auto-Dismissing Onboarding Guidance Toast

* **Form**: Floating capsule pill (`rounded-full`, height 44dp, background `#000000`, border `2px solid #1D4ED8`, centered at top of screen).
* **Content**:
  `"📱 Hold phone in landscape • Point at table • Use other hand to pinch & interact"`
* **Behavior**:
  * Slides down on app startup.
  * Auto-dismisses with smooth fade after **5,000 milliseconds** (`postDelayed(5000)`).
  * Dismisses immediately if the user taps it.

---

### Component 4: Persistent `[ ? ]` Help Button & Modal Dialog

* **Button**: Circular pill button (`w-11 h-11 rounded-full`, `#000000`, `2px solid #1D4ED8`, White `?`, top-right corner of screen).
* **Modal Dialog**: Floating `rounded-2xl` card with 4 clear instructional sections:
  1. **Hand Tracking**: Hold phone in Hand 1; pinch index & thumb in front of camera with Hand 2 (or tap on screen anytime).
  2. **Labels (3D Leader Lines)**: Displays sub-part name, Tamil subtitle, and torque specs pinned to components.
  3. **Hide Parts**: Tap / pinch a part to hide it or isolate it to inspect internal valves and pistons.
  4. **Symmetric Cut**: Slices the assembly 50% along its symmetry axis to view the moving crankshaft and cylinders.
  5. Close Button: `[ Got It ]` capsule pill (`rounded-full`, `#1D4ED8`, White text).

---

### Component 5: Bottom 4-Button Inspection Dock

Centered horizontally at the bottom of the landscape screen:
* **Form**: Rounded capsule dock bar (`rounded-full`, height 56dp, background `#000000`, border `2px solid #1D4ED8`, paddingHorizontal 12dp).
* **4 Capsule Buttons**:
  1. **`[ (🏷️) LABELS ]`**:
     * Active: Background `#1D4ED8`, White text, border `1.5px solid #FFFFFF`.
     * Inactive: Background `#000000`, White text, border `1.5px solid #1D4ED8`.
     * Action: Toggles 3D leader line annotations on/off.
  2. **`[ (👁️) HIDE ]`**:
     * Active: Shows `[ RESTORE ALL ]` pill when parts are hidden.
     * Action: Toggles hide mode / restores all hidden components.
  3. **`[ (✂️) CUT ]`**:
     * Action: Slices 50% cross-section along Sagittal X-axis.
  4. **`[ (💥) EXPLODE ]`**:
     * Action: Triggers mechanical exploded-view expansion / collapse.

---

### Component 6: Spatial Annotation Overlay View

* **Custom View**: `SpatialAnnotationOverlayView.kt` placed directly over `SurfaceView`.
* **Drawing Mechanics**:
  * On every frame, receives updated `List<AnnotationPinDto>` from `onAnnotationsUpdated`.
  * Draws solid 2px `#1D4ED8` diagonal leader line from $(X_{\text{screen}}, Y_{\text{screen}})$ to the floating label pill.
  * Draws anchor dot: 6px circular dot at part centroid.
  * Renders `rounded-full` pill badge with English title, Tamil subtitle, and torque spec in crisp `Nunito` typography.

---

## 5. End-to-End Architectural Dataflow

```mermaid
sequenceDiagram
    autonumber
    participant User as Technician (Handheld Landscape)
    participant UI as MainActivity & Landscape Layout
    participant Overlay as SpatialAnnotationOverlayView
    participant Engine as SpatialXrEngine
    participant Context as FilamentContext
    participant Loader as ModelLoader

    Note over User,Loader: 1. STORAGE PICKER & MODEL LOADING
    User->>UI: Tap [ 📁 Models ]
    UI->>UI: Display StoragePickerModal (rounded-2xl)
    alt Select Built-in Model
        User->>UI: Tap "Industrial V4 Engine"
        UI->>Engine: placeModel("models/engine.glb", cx, cy)
    else Open from Phone Storage
        User->>UI: Tap "[ + Open .GLB from Phone Storage ]"
        UI->>UI: Launch Android SAF GetContent Picker
        User->>UI: Selects file from Downloads (e.g. my_motor.glb)
        UI->>UI: Stream copy to cacheDir/my_motor.glb
        UI->>Engine: placeModelFromFile(cacheFile, cx, cy)
        Engine->>Context: loadModelFromFile(modelId, cacheFile)
        Context->>Loader: loadModelFromFile(cacheFile)
        Loader-->>Context: FilamentAsset (Native GPU Buffers)
    end
    Engine-->>UI: onModelPlaced(modelId, worldPose)

    Note over User,Loader: 2. 3D INSPECTION CONTROLS
    User->>UI: Tap [ (🏷️) LABELS ] on Dock
    UI->>Engine: setAnnotationsEnabled(true)
    loop 60 FPS Render Tick
        Engine->>Overlay: onAnnotationsUpdated(pins)
        Overlay->>Overlay: Draw 2D cyan leader lines & Nunito badges
    end

    User->>UI: Tap [ (✂️) CUT ] on Dock
    UI->>Engine: toggleSymmetricCut(CutAxis.SAGITTAL_X)
    Note over Engine: Outer casing halves culled via layer mask!

    User->>UI: Tap [ (💥) EXPLODE ] on Dock
    UI->>Engine: toggleDisassembly()
    Note over Engine: Sub-parts glide outward along explosion vectors!
```

---

## 6. Comprehensive Side-Effect & Failure Mode Analysis

| Failure Mode / Potential Risk | Real-World Impact | Senior Engineering Mitigation in This Plan |
|---|---|---|
| **Large External `.glb` File (OOM)** | Importing a 200 MB glTF crashes phone memory. | Guard file size in `StoragePickerModal`: warn if $>100\text{ MB}$; stream through direct NIO `ByteBuffer` in `ModelLoader`. |
| **Android SAF URI Revocation** | URI becomes invalid after picker activity finishes. | Copy content URI stream immediately into private cache file (`cacheDir/imported_model.glb`) before loading. |
| **Accidental Orientation Flips** | User tilts phone, rotating UI into portrait and restarting Activity. | Fixed landscape lock in `AndroidManifest.xml` (`android:screenOrientation="landscape"`) + `configChanges="orientation|screenSize"`. |
| **Touch vs Free-Hand Gesture Clashes** | Tapping a button triggers ARCore tabletop raycast underneath. | UI layout buttons consume touch events (`true`), preventing touch events from reaching `surfaceView` raycasting. |
| **Guidance Toast Blocking Buttons** | Top guidance banner blocks the `[ 📁 Models ]` button. | Placed in center top with auto-dismiss after 5 seconds or on tap. |

---

## 7. Exact Code Implementation Plan

### Step 1: Upgrade `FilamentContext.kt` & `SpatialXrEngine.kt`
* Add `FilamentContext.loadModelFromFile(modelId: String, file: File): EngineResult<Unit>`.
* Add `SpatialXrEngine.placeModelFromFile(file: File, screenX: Float, screenY: Float): EngineResult<String>`.

### Step 2: Define Royal Blue / White Rounded Drawables & Colors
* In `app/src/main/res/values/colors.xml`: Add `#1D4ED8` (`royal_blue`), `#000000` (`pure_black`), `#FFFFFF` (`pure_white`), `#111827` (`card_black`).
* In `app/src/main/res/drawable/`:
  * `bg_pill_button.xml`: `rounded-full` capsule with `#1D4ED8` border.
  * `bg_dock_bar.xml`: `rounded-full` bottom dock capsule with `#000000` background and `2px solid #1D4ED8`.
  * `bg_modal_window.xml`: `rounded-2xl` floating dialog with `#000000` and `2px solid #1D4ED8`.
  * `bg_guidance_pill.xml`: `rounded-full` onboarding toast.

### Step 3: Implement `SpatialAnnotationOverlayView.kt`
* Custom Android View overlay placed over `SurfaceView`.
* Overrides `onDraw(canvas: Canvas)` to render 2D leader lines from part screen coordinate to floating badge pill.

### Step 4: Implement `StoragePickerModal.kt` & `HelpGuideModal.kt`
* Rounded dialogs for model selection and interactive guide overlay.

### Step 5: Redesign `activity_main.xml` & `MainActivity.kt`
* Complete landscape layout:
  * Top bar: Logo, active model title, `[ 📁 Models ]` picker button, `[ ? ]` Help button.
  * Centered top: 5s auto-dismissing guidance toast.
  * Bottom dock: 4 rounded capsule buttons (`[ LABELS ]`, `[ HIDE ]`, `[ CUT ]`, `[ EXPLODE ]`).
  * SurfaceView + SpatialAnnotationOverlayView.

---

## 8. Verification & Step-by-Step Test Protocol

### Test Step 1: Clean Compilation & ABI Validation
```powershell
.\gradlew.bat :app:assembleDebug
```
*Pass Criteria*: `BUILD SUCCESSFUL` with exit code 0.

### Test Step 2: Storage Picker & Model Loading Test
1. Launch app in landscape mode.
2. Tap `[ 📁 Models ]`: verify modal window displays with smooth rounded corners.
3. Select `Industrial V4 Engine`: verify model anchors on table.
4. Select `[ + Open .GLB from Phone Storage ]`: pick external `.glb` file, verify it streams and anchors properly.

### Test Step 3: Guidance & Help System Test
1. Verify top guidance toast appears on startup and automatically disappears after 5 seconds.
2. Tap top-right `[ ? ]` button: verify Help Modal opens with instructions. Tap `[ Got It ]` to close.

### Test Step 4: Bottom Dock 4-Button Inspection Test
1. Tap `[ (🏷️) LABELS ]`: verify 3D cyan leader lines and bilingual badges appear on parts.
2. Tap `[ (✂️) CUT ]`: verify 50% symmetric section cut slices engine casing, exposing pistons.
3. Tap `[ (💥) EXPLODE ]`: verify smooth 60 FPS sub-part disassembly animation.
4. Tap `[ (👁️) HIDE ]`: verify parts hide / restore smoothly.

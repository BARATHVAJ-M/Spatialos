# SpatialOS Phase 5: Integration, Optimization & Production APK Generation
## Detailed Micro-Step Execution Plan

> **Objective**: Bundle the entire native SpatialOS engine, Filament PBR renderer, ARCore SLAM, MediaPipe hand tracker, and bilingual Tamil/English disassembly co-pilot into a standalone, installable Android APK (`app-debug.apk`).  
> **Hardware Target**: Pure Android Phone (Realme Narzo 50 / Mali-G57 GPU, Android 11+). Zero external hardware.

---

## 🎯 Phase 5 Architectural Objectives

1. **Native Application Host Module (`:app`)**: Build a dedicated Android application module configured with `com.android.application`, bundling `:engine`.
2. **Industrial Dark OLED UI**: Adhere strictly to the SpatialOS UI Design Guidelines:
   - Deep Space OLED Slate 900 background (`#0F172A`)
   - Container Slate 800 cards (`#1E293B`)
   - Electric cyan accents (`#00E5FF`) & 15% translucent glass borders
   - High legibility typography with bilingual English & Tamil labels
3. **Interactive Handheld AR HUD Controls**:
   - Presentation Mode toggle (Handheld Phone View $\leftrightarrow$ Stereo Viewer)
   - Step-by-step disassembly stepper (Next Step, Previous Step, Explode, Collapse)
   - Real-time bilingual instruction card showing torque specs and caution notices
   - Ground plane & tracking status indicator
4. **Production Gradle Assembly**:
   - Run `./gradlew.bat :app:assembleDebug`
   - Deliver installable `app-debug.apk`.

---

## 🛠️ Micro-Step Breakdown

```
Phase 5: Integration, Optimization & Production APK Generation
├── 5.1: Configure Android Application Module (:app)
│   ├── app/build.gradle.kts (com.android.application, dependencies on :engine)
│   ├── settings.gradle.kts (include :engine and :app)
│   └── AndroidManifest.xml (ARCore required, Camera permissions, Landscape Left)
├── 5.2: SpatialOS Native Host Activity (MainActivity.kt)
│   ├── SurfaceView hosting Filament & ARCore passthrough
│   ├── SpatialXrEngine lifecycle binding (init, resume, pause, destroy)
│   ├── Dynamic touch & gesture unprojection for model placement & part grabbing
│   └── Camera permission lifecycle & ARCore availability check
├── 5.3: Hero Bilingual Co-Pilot Overlay UI (activity_main.xml & styles)
│   ├── Glass HUD overlay (Dark OLED Slate 900, glass borders)
│   ├── Mode toggle button (Handheld AR <-> Stereo Cardboard)
│   ├── Bilingual step card (English + தமிழ்) with torque badges
│   └── Disassembly navigation controls (Previous, Next, Explode/Collapse)
├── 5.4: Production Build & APK Delivery
│   ├── Compile and package via ./gradlew.bat :app:assembleDebug
│   └── Verify app-debug.apk artifact generation and output path
```

---

## 🚀 Execution & Verification Strategy
1. Configure `settings.gradle.kts` to include `:app`.
2. Create `app/build.gradle.kts`.
3. Create `app/src/main/AndroidManifest.xml`.
4. Create UI layout and theme resources in `app/src/main/res/`.
5. Create `MainActivity.kt` in `app/src/main/kotlin/com/spatialos/app/`.
6. Run `./gradlew.bat :app:assembleDebug` to generate the complete APK.

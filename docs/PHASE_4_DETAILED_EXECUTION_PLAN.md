# SpatialOS Phase 4: Floating Spatial UI & Hero Mechanical Application
## Detailed Micro-Step Execution Plan

> **Application Focus**: AI Spatial Mechanic & Disassembly Co-Pilot for automotive mechanics, ITI students, and EV repair workshops in Tamil Nadu.  
> **Presentation Target**: Handheld Mobile AR mode default (pointing phone at tabletop/floor engine), with seamless runtime switching to stereo Cardboard viewer mode.  
> **Bilingual Support**: Native Tamil (தமிழ்) & English.

---

## 🎯 Phase 4 Architectural Objectives

1. **35° Deadzone Lazy-Follow Spatial Menu (`FloatingMenuPanel.kt`)**: Position a floating UI anchor 1.2 m in front of the camera. The menu remains stationary during micro-movements (<35° yaw/pitch) and glides smoothly with exponential ease when the user turns, preventing screen-locked nausea.
2. **Mechanical Part Catalog & Disassembly Specs (`MechanicalCatalog.kt`)**: Ingest 3D mechanical models and index all sub-parts with real-world mechanical specifications (torque ratings, socket sizes, material specs, maintenance tolerances).
3. **Step-by-Step Spring-Eased Disassembly Pipeline (`DisassemblyWorkflow.kt`)**: Drive linear explosion sequences along assembly axes (Bolts $\to$ Head Cover $\to$ Gasket $\to$ Piston $\to$ Crankcase), supporting interactive forward/backward scrubbing.
4. **Bilingual Repair Guide Cards (`RepairGuideCard.kt`)**: Deliver rich step-by-step repair instructions in English and Tamil:
   - *"Step 1: Loosen the 4 cylinder head bolts in diagonal sequence (12mm socket, 22 Nm)"*
   - *"படி 1: சிலிண்டர் ஹெட் போல்ட்டுகளை குறுக்காக கழட்டவும் (12 மிமீ சாக்கெட், 22 Nm)"*
5. **Platform Bridge Synchronization**: Expose workflow step controls, bilingual repair metadata, and part selection via `MethodChannelHandler` and `EventChannelEmitter` to the Flutter UI layer.

---

## 🛠️ Micro-Step Breakdown

```
Phase 4: Floating Spatial UI & Hero Mechanical Application
├── 4.1: 35° Deadzone Lazy-Follow UI (FloatingMenuPanel.kt)
│   ├── Angular deadzone tracker (35° yaw/pitch threshold)
│   ├── Exponential smoothing filter (slerp orientation, lerp translation)
│   └── 1.2 m distance placement in user eye space
├── 4.2: Mechanical Part Catalog (MechanicalCatalog.kt)
│   ├── Engine component definitions (Head, Bolts, Gasket, Piston, Plugs)
│   ├── Torque specs, tooling requirements, and wear tolerances
│   └── Pre-computed disassembly vector bindings for PartAnimator
├── 4.3: Step-by-Step Disassembly Pipeline (DisassemblyWorkflow.kt)
│   ├── Multi-step state machine: STEP_1_BOLTS -> STEP_2_HEAD -> ... -> FULL_EXPLODE
│   ├── Animated interpolation per step with PartAnimator
│   └── Backward/forward navigation (nextStep, prevStep, setStep)
├── 4.4: Bilingual Repair Cards (RepairGuideCard.kt)
│   ├── Dual-language model (English + Tamil text)
│   ├── Tooling icons, torque specs, caution badges
│   └── Export to JSON/Map for Flutter UI rendering
└── 4.5: Engine & Platform Bridge Integration
    ├── Wire DisassemblyWorkflow into SpatialXrEngine.kt
    ├── Expose workflow methods in MethodChannelHandler.kt
    ├── Emit stepChanged & partInspected events in EventChannelEmitter.kt
    └── Compile check via ./gradlew.bat :engine:compileDebugKotlin (0 errors)
```

---

## 📐 Detailed Specifications

### 1. 35° Deadzone Lazy-Follow Math
Let $\vec{f}_{\text{cam}}$ be camera forward vector, and $\vec{f}_{\text{panel}}$ be current panel forward vector.
$$\cos\theta = \text{clamp}(\vec{f}_{\text{cam}} \cdot \vec{f}_{\text{panel}}, -1, 1), \quad \theta = \arccos(\cos\theta)$$
If $\theta > 35^\circ$:
$$\vec{f}_{\text{target}} = \text{rotateTowards}(\vec{f}_{\text{panel}}, \vec{f}_{\text{cam}}, \theta - 35^\circ)$$
$$\vec{p}_{\text{panel}} = \vec{p}_{\text{cam}} + \vec{f}_{\text{panel}} \cdot 1.2\text{ m}$$

### 2. Disassembly Step Definitions
1. **Step 1: Cylinder Head M8 Bolts (x4)**
   - English: "Loosen the 4 cylinder head bolts in diagonal sequence to prevent head warping."
   - Tamil: "சிலிண்டர் ஹெட் வளைவதைத் தவிர்க்க 4 போல்ட்டுகளையும் குறுக்காக கழட்டவும்."
   - Tool: 12mm Socket Wrench · Torque: 22 Nm
2. **Step 2: Cylinder Head Cover**
   - English: "Carefully lift the cylinder head cover. Check for oil sludge or carbon buildup."
   - Tamil: "சிலிண்டர் ஹெட் கவரை மெதுவாக அகற்றவும். ஆயில் படிவு மற்றும் கரியை சரிபார்க்கவும்."
   - Tool: Soft Mallet / Pry Tool
3. **Step 3: Head Gasket Inspection**
   - English: "Remove the metal head gasket. Inspect for heat scoring or compression leaks."
   - Tamil: "ஹெட் கேஸ்கட்டை அகற்றவும். தீக்காயம் அல்லது கசிவு உள்ளதா என பரிசோதிக்கவும்."
   - Specs: Replace if thickness < 1.2mm
4. **Step 4: Piston & Connecting Rod**
   - English: "Extract the piston assembly. Inspect piston rings and cylinder wall for score marks."
   - Tamil: "பிஸ்டன் அசெம்பிளியை வெளியே எடுக்கவும். பிஸ்டன் ரிங் மற்றும் சிலிண்டர் சுவரை ஆய்வு செய்யவும்."
   - Specs: Ring end gap: 0.25mm - 0.40mm
5. **Step 5: Full Exploded View**
   - English: "Full exploded view showing all 18 components in spatial inspection alignment."
   - Tamil: "அனைத்து 18 பாகங்களையும் காட்டும் முழு பிரித்தெடுக்கப்பட்ட காட்சி."

---

## 🚀 Execution & Verification Strategy
1. Create `FloatingMenuPanel.kt` in `engine/src/main/kotlin/com/spatialos/engine/interaction/ui/`.
2. Create `RepairGuideCard.kt` in `engine/src/main/kotlin/com/spatialos/engine/application/copilot/`.
3. Create `MechanicalCatalog.kt` in `engine/src/main/kotlin/com/spatialos/engine/application/copilot/`.
4. Create `DisassemblyWorkflow.kt` in `engine/src/main/kotlin/com/spatialos/engine/application/copilot/`.
5. Copy standard 3D GLB model assets into `engine/src/main/assets/models/`.
6. Wire workflow and lazy-follow panel into `SpatialXrEngine.kt`, `MethodChannelHandler.kt`, and `EventChannelEmitter.kt`.
7. Compile and verify with `./gradlew.bat :engine:compileDebugKotlin`.

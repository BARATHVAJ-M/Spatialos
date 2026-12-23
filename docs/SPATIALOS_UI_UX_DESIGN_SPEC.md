# SpatialOS Model Explorer: UI/UX Specification (Handheld Landscape MVP)

---

## 1. Physical Hardware & Usage Model

* **Form Factor**: **Handheld Smartphone in Landscape Mode** (No VR headset required for MVP).
* **Two-Hand Ergonomics**:
  * **Hand 1 (Holding Hand)**: Holds the phone firmly in landscape, pointing the rear camera at the desk/table or floor.
  * **Hand 2 (Interaction Hand)**: Moves freely in front of the camera (30 cm – 70 cm away) to aim raycasts and perform **Index-Thumb Pinch** gestures.
  * **Touch Fallback**: The holding thumb can also directly tap on-screen UI buttons anytime.
* **Orientation**: Fixed Landscape (`android:screenOrientation="landscape"`).

---

## 2. Visual Styling & Design System

* **Dual Color Tone Only**:
  * **Primary Accent**: `#1D4ED8` (Royal Blue).
  * **Void / Background**: `#000000` (Pure Black).
  * **Text & Contrast Elements**: `#FFFFFF` (Pure White).
* **Typography**:
  * Font Family: `Nunito` (Google Fonts). Rounded, modern, and highly legible.
* **Modern Rounded Corner Rules**:
  * Windows / Large Panels: `BorderRadius.circular(20)` to `24px`.
  * Cards / List Rows: `BorderRadius.circular(14)` to `16px`.
  * Buttons & Badges: `BorderRadius.circular(9999)` (Full Pills) or `12px`.
  * Absolutely **NO boxy 90° sharp corners**.
* **Zero Visual Clutter**:
  * Flat solid surfaces, crisp 2px solid outlines.
  * ❌ NO blur / glassmorphism.
  * ❌ NO drop shadows / glows.
  * ❌ NO hover animations / scaling. Instant solid state toggles.

---

## 3. Help, Guidance & Onboarding System

### A. Auto-Dismissing Start Guidance Banner
* **Trigger**: App launch / Model load.
* **Position**: Floats centered at the top of the landscape screen.
* **Visual**: Black pill with `2px solid #1D4ED8`, White `Nunito` text.
* **Content**: 
  > *"📱 Hold phone in landscape • Point at table • Use other hand to pinch & interact"*
* **Behavior**:
  * Automatically fades out and disappears after **5 seconds** (`autoDismissTimeout = 5000ms`).
  * Can be tapped to dismiss immediately.

### B. Persistent Help & Guide Option (`[?]` Button)
* **Position**: Top-right corner of the landscape viewport (always accessible).
* **Visual**: Circular pill button (`w-10 h-10 rounded-full`, `#000000`, `2px solid #1D4ED8`, White `?`).
* **Help Modal Overlay**:
  * Tapping or pinching `[?]` opens a rounded floating card:
    1. **Hand Tracking**: How to hold the phone with one hand and pinch with the other.
    2. **Labels**: How 3D cyan leader lines point to parts.
    3. **Hide**: How pinching an outer casing makes it disappear to view inside.
    4. **Symmetric Cut**: How the model is cut 50% along its symmetry axis.
    5. Single button `[ Got It ]` to close.

---

## 4. The 4 Essential Landscape States

```
┌────────────────────────────────────────────────────────┐
│             STATE 1: SPATIAL HOME DOCK                 │
│      (Centered rounded pill: Launch Model Explorer)    │
└──────────────────────────┬─────────────────────────────┘
                           │ Pinch / Tap "Model Explorer"
                           ▼
┌────────────────────────────────────────────────────────┐
│          STATE 2: 2D STORAGE PICKER WINDOW             │
│      (Rounded window listing .GLB files on phone)      │
└──────────────────────────┬─────────────────────────────┘
                           │ Pinch / Tap a .GLB Model
                           ▼
┌────────────────────────────────────────────────────────┐
│             STATE 3: SURFACE PLACEMENT                 │
│      (Rounded cyan ring on table + 5s Guidance pill)   │
└──────────────────────────┬─────────────────────────────┘
                           │ Pinch Table
                           ▼
┌────────────────────────────────────────────────────────┐
│         STATE 4: 3D MODEL INSPECTION WORKSPACE         │
│  • 3D Engine Model anchored on table                   │
│  • Top Bar: Active Model Name + [ ? Help ] Button      │
│  • Bottom Dock: 3 Rounded Pills                        │
│    [ (🏷️) LABELS ]    [ (👁️) HIDE ]    [ (✂️) CUT ]     │
│  • Rounded 3D Badges & Solid #1D4ED8 Leader Lines      │
└────────────────────────────────────────────────────────┘
```

---

## 5. UI Component Specifications (Rounded Modern)

### 1. The 3-Button Bottom Dock (Inspection Controls)
* **Form**: Rounded capsule bar (`rounded-full`, height 56px, background `#000000`, border `2px solid #1D4ED8`).
* **Buttons**:
  * **`[ LABELS ]`**: Pill button (`rounded-full`, 14sp Bold).
    * Active: Background `#1D4ED8`, text `#FFFFFF`, border `1px solid #FFFFFF`.
    * Inactive: Background `#000000`, text `#FFFFFF`, border `1px solid #1D4ED8`.
  * **`[ HIDE ]`**: Pill button (`rounded-full`, 14sp Bold).
    * Toggles hide mode; shows rounded `[ Restore All ]` pill when parts are hidden.
  * **`[ CUT ]`**: Pill button (`rounded-full`, 14sp Bold).
    * Slices 50% cross-section along the central symmetry axis.

### 2. 3D Floating Part Badges
* **Form**: Rounded pill badge (`rounded-full` or `rounded-xl`, background `#000000`, border `2px solid #1D4ED8`).
* **Content**: Component name in `Nunito` 12sp Bold, White text.
* **Line**: Solid 2px `#1D4ED8` line from badge to component center.

### 3. Storage Picker Window
* **Form**: Rounded modal window (`rounded-2xl`, background `#000000`, border `2px solid #1D4ED8`).
* **List Rows**: Rounded cards (`rounded-xl`, border `1px solid #1D4ED8`, hover/active `#1D4ED8`).

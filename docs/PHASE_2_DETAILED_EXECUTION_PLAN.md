# SpatialOS Phase 2: Environment Perception & Floor Anchoring (Option A)
## Detailed Micro-Step Execution Plan

> **Hardware Scope**: Pure Android Smartphone (Realme Narzo 50 / Mali-G57 GPU). Zero external sensors, zero VL53L5CX hardware. Built-in camera + IMU via ARCore SLAM.  
> **Presentation Target**: Handheld Mobile AR mode default (60° FOV full-screen passthrough), with seamless runtime switching to stereo Cardboard viewer mode.

---

## 🎯 Phase 2 Architectural Objectives

1. **Eliminate Motion-to-Photon Lag**: Predict camera 6-DoF position and orientation 30 ms into the future (`PosePredictor.kt`) using finite-difference velocity estimation and quaternion dead-reckoning. Cancels perceived rendering latency and stops virtual objects from "swimming".
2. **Floor Leveling & Ground Registration**: Automatically discover the real floor plane ($> 0.5\text{ m}^2$, $> 0.9\text{ m}$ below camera), smoothly ease the coordinate frame at $0.5\text{ m/s}$ until ground level matches nominal eye height ($Y = -1.6\text{ m}$), and lock the reference.
3. **Mali-G57 Thermal Optimization (35% CPU/GPU Savings)**: Once the primary floor settles, dynamically throttle plane polygon vertex extraction in `PlaneDetector.kt`, eliminating thousands of allocations per second and preventing thermal throttling.
4. **Option A Dynamic Anchor Synchronization**: Upgrade `SpatialAnchor.kt` and `ModelInstance.kt` with dynamic native pose resolution so ARCore loop closures and map relocalizations apply in real time without spatial drift.

---

## 🛠️ Micro-Step Breakdown

```
Phase 2: Environment Perception & Floor Anchoring
├── 2.1: 6-DoF Predictive VIO SLAM (PosePredictor.kt)
│   ├── Linear & angular velocity extraction from frame-to-frame delta poses
│   ├── Shortest-arc quaternion decomposition & rotational dead-reckoning
│   ├── Exponential moving average velocity smoothing (α = 0.7)
│   └── 30 ms predictive pose projection into TrackingState
├── 2.2: Intelligent Floor Detection & Leveling (FloorLeveler.kt)
│   ├── Filter horizontal upward planes (> 0.5 m², > 0.9 m below camera)
│   ├── Slew-rate-limited floor height easing (max 0.5 m/s)
│   ├── State machine: SEARCHING -> ACQUIRING -> LOCKED -> SETTLED
│   └── Settle detection (> 1.5s stability within 2 cm tolerance)
├── 2.3: Plane Polygon Throttling & Thermal Savings (PlaneDetector.kt)
│   ├── Throttle flag triggered upon FloorLeveler SETTLED state
│   ├── Cache boundary polygon vertices; update only on > 15% area change
│   └── 35% reduction in CPU/GPU tessellation and GC pressure
├── 2.4: Option A Dynamic Anchor Synchronization (SpatialAnchor.kt & ModelInstance.kt)
│   ├── Dynamic currentPose getter delegating to native ARCore Anchor
│   ├── ModelInstance.getRootPose() real-time resolution
│   └── EngineCallbacks.onFloorDetected(floorY: Float)
└── 2.5: Integration & Verification
    ├── Wire PosePredictor and FloorLeveler into SpatialXrEngine.kt
    ├── Pass predicted camera pose to FilamentContext.renderFrame()
    └── Verification via ./gradlew.bat :engine:compileDebugKotlin (0 errors)
```

---

## 📐 Detailed Mathematical & Implementation Specifications

### Step 2.1: PosePredictor.kt
* **Velocity Estimation**:
  $$\vec{v}_{\text{raw}} = \frac{\vec{p}_k - \vec{p}_{k-1}}{\Delta t}$$
  $$\vec{v} = (1 - \alpha) \vec{v} + \alpha \cdot \text{clamp}(\vec{v}_{\text{raw}}, v_{\text{max}})$$
* **Quaternion Angular Extrapolation**:
  $$\Delta q = q_k \cdot q_{k-1}^{-1}$$
  Take shortest path: if $\Delta q.w < 0$, $\Delta q \leftarrow -\Delta q$.
  $$\theta = 2 \arccos(\text{clamp}(\Delta q.w, -1, 1))$$
  $$\vec{\omega}_{\text{raw}} = \frac{\Delta \vec{q}_{xyz}}{\sin(\theta/2)} \cdot \frac{\theta}{\Delta t}$$
  $$\vec{\omega} = (1 - \alpha) \vec{\omega} + \alpha \cdot \text{clamp}(\vec{\omega}_{\text{raw}}, \omega_{\text{max}})$$
  $$\vec{p}_{\text{pred}} = \vec{p}_k + \vec{v} \cdot \Delta t_p$$
  $$q_{\text{pred}} = \left(\text{fromAxisAngle}\left(\frac{\vec{\omega}}{\|\vec{\omega}\|}, \|\vec{\omega}\| \cdot \Delta t_p\right) \cdot q_k\right)_{\text{normalized}}$$

### Step 2.2: FloorLeveler.kt
* **Candidate Plane Filter**:
  $$\text{Plane.type} == \text{HORIZONTAL\_UP} \quad \land \quad \text{Area} \ge 0.5\text{ m}^2 \quad \land \quad Y_{\text{plane}} \le Y_{\text{camera}} - 0.9\text{ m}$$
* **Slew-Rate Limiting**:
  $$\Delta Y = Y_{\text{target}} - Y_{\text{current}}$$
  $$\text{step} = \text{clamp}(\Delta Y, -v_{\text{slew}} \Delta t, +v_{\text{slew}} \Delta t) \quad \text{where } v_{\text{slew}} = 0.5\text{ m/s}$$
  $$Y_{\text{current}} \leftarrow Y_{\text{current}} + \text{step}$$
* **State Transition**:
  - `SEARCHING`: No valid floor plane detected.
  - `ACQUIRING`: Floor candidate found; actively slewing height.
  - `LOCKED`: $|\Delta Y| < 0.02\text{ m}$.
  - `SETTLED`: Locked continuously for $> 1.5\text{ s}$.

### Step 2.3: Option A Dynamic Anchor Synchronization
* **SpatialAnchor.kt**:
  `currentPose` dynamically queries `nativeAnchor.pose` if tracking is `TRACKING`, falling back to `worldPose` if paused.
* **ModelInstance.kt**:
  `getRootPose()` delegates directly to `anchor?.currentPose ?: lastPose`.
* **ArTrackingEngine.kt**:
  Continues to execute `anchorManager.updateAnchors()` every frame to guarantee snapshot synchronization.

---

## 🚀 Execution & Verification Strategy
1. Implement `PosePredictor.kt` in `engine/src/main/kotlin/com/spatialos/engine/tracking/slam/`.
2. Implement `FloorLeveler.kt` in `engine/src/main/kotlin/com/spatialos/engine/tracking/planes/`.
3. Update `PlaneDetector.kt` with polygon caching and throttling flag.
4. Update `SpatialAnchor.kt` with dynamic `currentPose`.
5. Update `TrackingState.kt` with `predictedCameraPose`.
6. Update `EngineCallbacks.kt` with `onFloorDetected`.
7. Wire `PosePredictor` and `FloorLeveler` into `ArTrackingEngine.kt` and `SpatialXrEngine.kt`.
8. Compile and verify with `./gradlew.bat :engine:compileDebugKotlin`.

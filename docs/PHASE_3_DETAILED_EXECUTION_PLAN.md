# SpatialOS Phase 3: MediaPipe Hand Tracking & Physics Interaction
## Detailed Micro-Step Execution Plan

> **Hardware Scope**: Pure Android Smartphone (Realme Narzo 50 / Mali-G57 GPU). Zero external sensors, zero VL53L5CX hardware. Built-in camera + IMU via ARCore SLAM.  
> **Presentation Target**: Handheld Mobile AR mode default (60° FOV full-screen passthrough), with seamless runtime switching to stereo Cardboard viewer mode.

---

## 🎯 Phase 3 Architectural Objectives

1. **Eliminate 5.6° Pinch Deflection Wobble (`AimHistory.kt`)**: Implement a 500 ms time-stamped ring buffer storing raycast aim vectors. When a pinch gesture triggers, evaluate the ray from **200 ms prior** to sample the user's stable intent before physical finger closure deflected the hand.
2. **Spatial Object Manipulation (`SpatialManipulator.kt`)**: Allow grabbing, translating, and rotating 3D models and assembly parts along the gaze/hand ray. Maintain release velocity history for throwing/placing.
3. **Anti-Drop Mid-Air Protection**: If hand tracking is momentarily lost or occluded (e.g. mechanic holding a wrench), freeze the active part in mid-air (`isFrozen = true`) instead of dropping it onto the floor or losing it.
4. **Floor Surface Collision**: Free-falling objects integrate gravity ($g = -9.81\text{ m/s}^2$) and collide realistically against the floor elevation registered by `FloorLeveler.currentFloorY`.

---

## 🛠️ Micro-Step Breakdown

```
Phase 3: Hand Tracking & Physics Interaction
├── 3.1: 200 ms Pinch Lookback Buffer (AimHistory.kt)
│   ├── Circular ring buffer (500 ms capacity @ 60 FPS = 32 entries)
│   ├── Record timestamped Ray3D (origin + normalized direction)
│   ├── Interpolated lookback lookup (SLERP for direction, LERP for origin)
│   └── 200 ms lookback evaluation upon pinch trigger
├── 3.2: Spatial Manipulator & Physics (SpatialManipulator.kt)
│   ├── Grab state machine: IDLE -> HOLDING -> FROZEN -> RELEASED
│   ├── Velocity estimation ring buffer for realistic momentum release
│   ├── Anti-Drop mid-air freeze upon hand tracking loss
│   └── Floor collision clamping against FloorLeveler.currentFloorY
├── 3.3: Integration with Gesture FSM & Engine (SpatialXrEngine.kt)
│   ├── Wire AimHistory to record gaze/screen rays on each render tick
│   ├── Trigger lookback raycast when GestureDetector fires pinch
│   ├── Update SpatialManipulator during onRenderTick
│   └── Expose manipulation callbacks via EngineCallbacks
└── 3.4: Compilation & Zero-Error Verification
    └── Compile check via ./gradlew.bat :engine:compileDebugKotlin (0 errors)
```

---

## 📐 Mathematical Specifications

### 1. AimHistory 200 ms Lookback Interpolation
Let aim samples be $(t_i, \text{Ray}_i)$. For target query $t_q = t_{\text{now}} - 200\text{ ms}$:
Find adjacent bracket samples $t_a \le t_q \le t_b$:
$$\alpha = \frac{t_q - t_a}{t_b - t_a}$$
$$\text{Origin}_q = (1 - \alpha)\text{Origin}_a + \alpha \text{Origin}_b$$
$$\text{Direction}_q = \text{SLERP}(\vec{d}_a, \vec{d}_b, \alpha)$$

### 2. Spatial Physics & Anti-Drop Mechanics
* **Gravity & Velocity Integration**:
  $$\vec{v}_{k+1} = \vec{v}_k + \vec{g} \cdot \Delta t \quad \text{where } \vec{g} = (0, -9.81, 0)$$
  $$\vec{p}_{k+1} = \vec{p}_k + \vec{v}_{k+1} \cdot \Delta t$$
* **Floor Collision**:
  $$\text{if } p_y \le Y_{\text{floor}} + r: \quad p_y \leftarrow Y_{\text{floor}} + r, \quad v_y \leftarrow -e \cdot v_y \quad (\text{restitution } e = 0.2)$$
* **Anti-Drop Mid-Air Freeze**:
  $$\text{if (holdingObject } \land \text{ !hasValidHandTracking)} \implies \text{isFrozen} \leftarrow \text{true}, \quad \vec{v} \leftarrow \vec{0}$$

---

## 🚀 Execution & Verification Strategy
1. Implement `AimHistory.kt` in `engine/src/main/kotlin/com/spatialos/engine/interaction/raycast/`.
2. Implement `SpatialManipulator.kt` in `engine/src/main/kotlin/com/spatialos/engine/interaction/physics/`.
3. Update `GestureStateMachine.kt` and `SpatialXrEngine.kt` to integrate `AimHistory` and `SpatialManipulator`.
4. Compile and verify with `./gradlew.bat :engine:compileDebugKotlin`.

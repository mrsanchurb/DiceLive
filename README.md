# DiceLive 3D

A lightweight, fast Android 3D dice roller built with **Kotlin**, **Jetpack Compose**, **OpenGL ES 2.0**, and a custom pure-Kotlin **3D rigid-body physics engine**. Roll **1 or 2 standard six-sided (D6) dice** inside a bounded wooden tray by pressing **Roll**, tapping the 3D board, or shaking the phone.

---

## Features

- **1 Die or 2 Dice Selector:** Switch cleanly between 1 die and 2 dice before, between, or even during a roll. Switching `2 -> 1` removes the second die; switching `1 -> 2` spawns the second die with non-overlapping clearance.
- **3D Tray & Rigid-Body Physics:**
  - Felt dice tray with visible wooden rim walls so dice always bounce back into view.
  - Fixed-timestep 3D physics (`240 Hz` sub-steps) with gravity, vertex-vs-plane bounce/friction impulses, randomized 3-axis throw torque, and 3D OBB-vs-OBB (SAT) die-to-die collisions.
  - Procedural crisp D6 pip atlas (opposite faces sum to 7), Blinn-Phong lighting, and height-responsive drop shadows.
- **Gesture-First Controls:**
  - **Single tap** anywhere on the 3D board for a normal roll (Power Level 1).
  - **Press & hold** (`1/3 s` per level, `~1.67 s` max) to charge throw force across **5 power levels** (`Level 1` Normal → `Level 5` MAX) with live 5-segment gauge and haptic feedback; release to throw.
  - **Swipe / flick** in any direction to launch the dice along that direction at **Strong power (Level 3)**.
  - **Double tap** anywhere on the 3D board to reset and center the dice.
  - **Shake** the device via `Sensor.TYPE_ACCELEROMETER` (with threshold + cooldown; requires **no** runtime permissions).
- **Clear Result Detection & Display:**
  - Automatically detects when all active dice come to rest and computes each die's upward-facing number (`1..6`).
  - Displays individual die values (`Die 1`, `Die 2`) and the **Total** sum when 2 dice are active.

---

## Architecture

The project strictly separates physics simulation, 3D rendering, sensor input, and Compose UI:

```text
app/src/main/java/com/dicelive/app/
├── MainActivity.kt               # Single-activity entry point
├── model/
│   └── DiceModels.kt             # Immutable UI state, DiceCount, DieResult, render snapshots
├── physics/
│   ├── Math3D.kt                 # Reusable Vec3 and unit Quaternion math
│   ├── DieBody.kt                # Cube rigid body, inertia, D6 face normal mapping
│   ├── CollisionSolver.kt        # Floor/wall vertex impulses & 15-axis SAT OBB collisions
│   └── DicePhysicsWorld.kt       # Thread-safe fixed-timestep simulation, spawn & settle logic
├── rendering/
│   ├── ShaderProgram.kt          # OpenGL ES 2.0 Blinn-Phong + drop-shadow shaders
│   ├── DiceTextures.kt           # Procedural D6 pip atlas, felt, wood & shadow textures
│   ├── MeshData.kt               # Die cube, tray floor, walls & shadow quad geometry
│   ├── DiceGLRenderer.kt         # Zero-allocation per-frame OpenGL renderer
│   └── DiceSurfaceView.kt        # Lifecycle-aware GLSurfaceView with tap detection
├── sensor/
│   └── ShakeDetector.kt          # Accelerometer shake detector with threshold & cooldown
└── ui/
    ├── DiceViewModel.kt          # StateFlow state holder preserving physics across rotation
    ├── DiceScreen.kt             # Adaptive portrait/landscape Compose screen
    ├── components/
    │   ├── ResultBanner.kt       # Individual die badges + total badge
    │   └── DiceControls.kt       # 1/2 dice selector, Roll & Reset/Center buttons
    └── theme/
        └── Theme.kt              # High-contrast Material 3 light & dark color schemes
```

---

## Prerequisites

- **Android Studio** Ladybug (2024.2) or newer
- **JDK 17**
- **Android SDK** with Platform 35 (or 34) and Build-Tools installed
- Physical Android device (Android 7.0 / API 24+) or Android Emulator with OpenGL ES 2.0+ enabled

---

## How to Build, Run, and Generate the Test APK

### Option 1: Using Android Studio

1. Open **Android Studio** and select **Open** -> choose the `DiceLive` directory.
2. Wait for Gradle Sync to finish downloading dependencies.
3. Select a connected physical Android phone (with **USB Debugging** enabled) or an Android Emulator from the device toolbar.
4. Click **Run** (`Shift + F10`) to install and launch the app.
5. To generate a debug test APK from Android Studio: go to **Build -> Build Bundle(s) / APK(s) -> Build APK(s)**.

### Option 2: Using the Command Line (Gradle)

Run from the root `DiceLive` directory:

- **Run unit tests (physics, face detection, ViewModel):**
  ```powershell
  .\gradlew.bat testDebugUnitTest
  ```
- **Build the debug test APK:**
  ```powershell
  .\gradlew.bat assembleDebug
  ```
  The generated APK will be located at:
  ```text
  app/build/outputs/apk/debug/app-debug.apk
  ```
- **Install directly onto a connected device or running emulator:**
  ```powershell
  .\gradlew.bat installDebug
  ```

---

## Testing Checklist (Emulator & Physical Device)

- **Shake-to-Roll on Emulator:** Open Emulator **Extended Controls (`...`) -> Virtual sensors -> Move**, and briefly drag the accelerometer sliders back and forth to simulate a shake.
- **Physical Device Verification:** Verify smooth 60 FPS tumbling, comfortable button tap responsiveness, portrait/landscape rotation state retention, and shake threshold feel on a real phone.

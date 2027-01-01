# NexaCam Liquid Glass UI update

The app UI has been restyled around a shared translucent glass material while preserving camera and capture logic.

## Updated surfaces
- Shared glass palette: cool dark transparent gradients, brighter upper reflection, soft white rim.
- Camera controls: lower control deck, zoom/quick controls, adjustment bars, recording/timelapse indicators, save feedback, and gallery shortcut.
- Settings: glass background and rounded translucent setting cards.
- Onboarding and permission entry: matching dark glass visual language and glass action surfaces.
- Gallery: matching dark glass backdrop and floating glass navigation actions.
- Shared camera controls and sheets: use the same glass palette for consistent appearance.

## Compatibility and performance
The material is implemented with Compose gradients and thin borders rather than continuous real-time backdrop blur. This avoids introducing expensive per-frame blur work over the camera preview and remains suitable for older Android devices, including Android 8.0. The live camera preview itself is intentionally not blurred or covered.

## Verification
A Kotlin compile was attempted, but the Gradle wrapper distribution was not available locally and network access to services.gradle.org was unavailable. Compile/build validation therefore remains outstanding.

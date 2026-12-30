# GeoCam Liquid Glass UI Redesign

This update restyles the existing FGCAM/Photon Android project as GeoCam while preserving the camera engine and existing feature logic.

## Changes

- Replaced the tall device-analysis presentation with a compact **PROSES SCANNING** screen.
- Kept the real `DeviceScanner` Camera2 checks for rear lenses, front camera, photo resolution, 24 FPS, focus, EIS/OIS, RAW/HDR/Camera2, and microphone capability.
- The scanner progress advances only after an actual capability check completes. The final screen presents compact two-column results and a continue-to-camera action.
- Replaced the former GLMC splash identity with **GeoCam**, a shorter animated lens emblem, and a restrained capture/explore tagline.
- Changed shared glass surfaces to translucent blue crystal layers with iridescent rainbow rims.
- Restyled the mode selector as a soft capsule with a rainbow glass rim.
- Restyled the shutter, gallery, camera-switch, and tool-panel buttons with rounded glass surfaces.
- Reduced feature tile and quick-tool sizes; slider accents now use the cyan-to-rainbow glass palette.
- Changed the camera control dock from an opaque black block to a translucent glass panel.

## Build verification

Kotlin syntax parsing was checked for the main changed Compose files. A full Android Gradle build could not be run in this environment because this source archive does not include the Gradle wrapper and no `gradle` executable is installed. Build verification is therefore still required in Android Studio or the project's CI runner.

# NexaCam camera engine selection

## Decision

Keep **CameraX 1.4.2 with its Camera2 backend** as the default preview/capture/video engine. Keep the existing Open Camera `CameraController2` implementation scoped to the separate Pro activity, and keep the existing HDR/EIS/portrait/post-capture processors. Do not replace the current camera stack wholesale.

Why:
- CameraX supports API 21+, so it covers Android 8.1 / API 27 and provides device compatibility workarounds.
- CameraX already owns the main app's Preview, ImageCapture and VideoCapture lifecycle.
- Camera2 interop remains available for device-supported capture request controls.
- The project already contains Open Camera's Camera2 controller for Pro controls and HDR-related code; duplicating it in the main capture path would increase camera-session conflicts and maintenance.

## Runtime capability detection added

`CameraEngineProfile.kt` queries the rear camera HAL at runtime for hardware level, autofocus, manual sensor, RAW, OIS, video stabilization, flash and maximum digital zoom. `CameraController.engineProfile` is populated during provider initialization. These are device-reported capabilities, not promises: vendor HALs can still reject a stream/request at runtime, so callers must retain CameraX fallback/error handling.

## OPPO A7 / Android 8.1 notes

The project `minSdk` is 27, matching Android 8.1. The exact OPPO A7 CPH1901 camera HAL level and feature flags cannot be confirmed from the source ZIP; they must be read on the actual handset using this profile. Do not assume RAW, OIS, manual sensor, EIS or Camera2 FULL support until the phone reports them.

## License note

The existing Open Camera-derived source is GPL-3.0-or-later. Keep the app's GPL-compatible distribution/source obligations and retain the upstream copyright/license notices when distributing modified builds.

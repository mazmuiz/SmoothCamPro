# FGCAM Hybrid Camera Configuration Pack

These are FGCAM-owned tuning profiles, not extracted OEM configuration files.
The `camera_profiles.json` index points to the individual JSON profiles consumed by
`FgcamProfileCatalog` at runtime. Profile values are mapped to existing FGCAM
`CameraSettings` and the existing `ImageProcessor` stages.

No `.cube` LUT is bundled: none was present in the supplied archives, and no
proprietary Leica/Pixel LUT is claimed. The current LUT import workflow remains
user-driven. No empty XML/JSON config placeholders are used.

## Sources and adaptation
- FGCAM source: existing CameraX/Camera2 setup, `ImageProcessor`, `NaturalColorEngine`,
  `NaturalSkinTone`, `HdrMerger`, `NoiseReducer`, and `AdaptiveSharpening`.
- Origin Camera reference: `CamConfig.kt` and its camera controls were inspected;
  only design concepts are referenced, no source code copied.
- PixelCam reference: `PhotographicStyle.kt`, `PhotoProcessor.kt`, and
  `CameraController.kt` were inspected; no source code copied.
- Xiaomi Leica styles: public descriptions inform the two explicitly-labelled
  FGCAM simulations; no Xiaomi internal files or Leica LUTs are included.
- Lumen Camera: public project information used as a conceptual reference only;
  its source, models, and assets are not copied.

## Compatibility
The pack uses Android `org.json` and existing FGCAM processing modules. It adds no
third-party dependency. Runtime API floor remains Android 8.0 (minSdk 26).
Device-specific Camera2 capabilities continue to be checked by existing code.

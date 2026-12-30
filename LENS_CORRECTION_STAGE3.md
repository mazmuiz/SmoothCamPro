# X.PHOTON — Stage 3: Hardware Lens Correction

## Implemented in source
- Still-photo capture now queries Camera2 characteristics for the active lens facing.
- Requests high-quality shading correction when the camera advertises it (vignetting / shading compensation).
- Requests high-quality color-aberration correction when advertised.
- On Android 9+ requests high-quality geometric distortion correction when advertised.
- No optical coefficients are guessed; unsupported modes are omitted and the camera vendor pipeline remains in control.
- Existing JPEG capture path, capture quality mode, flash, and selected resolution are preserved.

## Important limitations
- This stage requests hardware/HAL corrections for still photos. It does not implement a universal software lens profile, because accurate profiles require per-lens calibration data.
- Support varies by camera, Android version, and vendor HAL. A request is best-effort and does not prove that the HAL applied the correction.
- Preview/video correction and per-lens user controls are not included in this stage.
- No APK build or physical-device image comparison is claimed.

## Validation checklist
1. Build debug APK with the repository's configured Android Gradle Plugin and SDK.
2. Test each rear/front camera separately.
3. Compare center and corner geometry, corner brightness, and high-contrast edges with correction requests enabled/omitted.
4. Confirm capture still works on devices that expose none of these modes.

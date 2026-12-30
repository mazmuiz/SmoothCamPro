# FGCAM PRO - Photo Processing Update

## Changes in this revision
- Added `NaturalColorEngine`: restrained chroma compression for highly saturated colors, preserving luminance and hue.
- Reduced local-contrast assist strength from 0.28 to 0.20 to reduce crunchy foliage and noise amplification.
- Capped output sharpening at 0.62 and made sharpening respect the processing time budget.
- Made optional motion deblur and super-resolution respect the processing time budget.
- Reworked single-frame tone mapping to use luminance-based shadow lift and highlight roll-off, preserving RGB ratios rather than independently bending each channel.
- LUT remains a required finishing step when enabled, even if optional processing has exhausted its time budget.

## Important limitations
- Single-frame tone mapping is not true multi-exposure HDR. True HDR needs bracketed exposures captured by the camera and aligned before merging.
- This update does not prove that SmoothCam's proprietary algorithms have been reproduced. It improves FGCAM's own processing pipeline using conservative, device-independent operations.
- No Gradle wrapper is included in the uploaded project. A full Android build and physical-device camera test have not been run in this environment.
- Results depend on sensor output, camera HAL, exposure, focus, and available device capabilities.

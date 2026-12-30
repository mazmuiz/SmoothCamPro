# FGCAM PRO — Final Combined Source Package

This package consolidates the latest FGCAM source tree with the previous Photo Assist, Live Capture, and SmoothCam-reference camera-engine changes.

## Included source-level work
- Existing FGCAM app structure, screens, controls, settings, gallery, LUT and image-processing modules.
- Photo Assist and existing processing modules retained.
- Live capture rolling-frame support and GIF fallback retained.
- Motion Photo encoder source using Android MediaCodec/MediaMuxer, JPEG XMP metadata, and embedded MP4 payload.
- SmoothCam APK static-reference notes, limited to observable package contents/strings.

## Important verification limits
- This is a merged source package, not a verified APK.
- No Gradle executable/wrapper was available in the build environment, so compilation was not run.
- No physical-device camera test was run.
- Motion clip frames come from sampled ImageAnalysis frames; exact Camera2 sensor timestamp synchronization and native full-resolution motion capture are not established.
- Proprietary SmoothCam algorithms are not copied. Hardware-specific EIS/OIS, HDR, lens selection, and AI behavior require separate device testing.

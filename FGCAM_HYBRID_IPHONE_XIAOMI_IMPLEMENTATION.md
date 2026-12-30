# FGCAM Hybrid iPhone + Xiaomi Leica — implementation notes

## Target profile

- Target device class: OPPO CPH1901, Android 8.1 (API 27), 4 GB RAM.
- Photo and video are processed automatically; no extra mode toggle is required.
- Target recording: 1920x1080 at 30 FPS, falling back to 1280x720 when FHD is unavailable.
- Bitrate presets: 12, 16 and 20 Mbps; thermal throttling caps the encoder target at 12 Mbps.
- SDR output is the default. 10-bit HDR/LOG are left off because codec and display support are not assumed.

## Photo path

`ImageProcessor` continues to run the existing processing pipeline. `NaturalColorEngine` now adds restrained chroma compression, low midtone contrast and a very subtle warm-neutral highlight bias. Existing skin-tone handling, optional LUT selection, OpenCV processing and AI photo modules remain separate and are not replaced by this profile.

## Video path

`HybridVideoEffect` uses CameraX `Media3Effect` with `PREVIEW | VIDEO_CAPTURE`, so its light contrast and RGB balance effect is applied to both the preview surface and the CameraX encoded video output. It is attached through a `UseCaseGroup`. If the effect cannot be bound on a device, the controller falls back to standard CameraX recording and logs the fallback.

This default color grade is applied to the recorded MP4. The existing user-selectable 3D LUT analyzer remains a preview/monitor path and is not claimed to be baked into MP4 output by this change.

## Camera capability safeguards

- Camera2 supported AE FPS ranges are queried before setting the capture request; unsupported fixed FPS requests are not forced.
- Low-RAM devices and thermal-throttled sessions target 30 FPS.
- EIS and OIS are requested only when Camera2 reports support; EIS is preferred for video, and OIS is not requested simultaneously with EIS.
- Still-photo OIS is requested only when the lens reports OIS support.
- FHD uses a lower-quality fallback, so a missing FHD profile can fall to HD rather than silently selecting 4K.
- CameraX target bitrate is passed in bits/second (the previous implementation passed bytes/second).

## Settings migration

A DataStore migration marker (`hybrid_profile_version`) applies the Hybrid profile once to existing installations. Unrelated settings and the user's active LUT selection are preserved; the profile updates the camera-quality defaults only.

## Dependencies

- CameraX 1.4.2
- CameraX Media3 adapter 1.0.0-alpha04
- Media3 1.7.1

The app keeps `minSdk 26`; Android 8.1 (API 27) remains within the supported app range. Actual camera FPS, stabilization, quality and stream combinations are still device/HAL dependent.

## Validation status

Static source review and ZIP integrity checks only. This environment has no Gradle executable, no project Gradle Wrapper and no Android SDK, so the Android build and OPPO CPH1901 hardware test could not be run here. The ZIP must be built in Android Studio or CI before treating this change as a release build.

# SmoothCam V6.0 Beta — Static Reference Notes

This note records only details visible in the supplied APK's static contents/strings. It is not a decompilation of SmoothCam's complete source or a claim that every named feature is active on every device.

## Static evidence found in the APK
- Native library: `libsmoothcam_native.so` (ARM and x86 variants are packaged).
- TensorFlow Lite runtime libraries and model assets are packaged.
- Camera-related strings reference Camera2 capture request keys, video stabilization, optical stabilization, focus, exposure, and camera IDs.
- Motion Photo metadata strings include `GCamera:MotionPhoto`, `GCamera:MotionPhotoVersion`, `GCamera:MicroVideoOffset`, and `GCamera:MicroVideoPresentationTimestampUs`, plus a `Container:Directory` description with a JPEG primary item and MP4 motion item.
- Other strings describe gyro/EIS telemetry, Auto HDR+, and multi-camera/lens selection. Static strings alone do not prove those paths are active on a particular device.

## FGCAM changes made against the observable reference
- Keep FGCAM's existing CameraX/Camera2 interop capture path, settings, LUT, image processing, and UI.
- Move the rolling-frame snapshot to the shutter boundary so the pre-shutter frames are retained before waiting for the still capture callback.
- Encode the sampled preview frames to AVC/MP4 using Android MediaCodec and MediaMuxer.
- Append the MP4 payload after JPEG EOI and insert an XMP APP1 Motion Photo description with the matching MP4 byte offset.
- Retain the GIF path only as an encoder/embedding fallback.

## What is not claimed
- SmoothCam's proprietary native processing algorithms have not been copied or reproduced.
- The FGCAM motion clip is generated from sampled ImageAnalysis frames, not a native full-resolution sensor video stream.
- FGCAM's presentation timestamp is currently estimated from the rolling-buffer cadence, not synchronized to the exact Camera2 still sensor timestamp.
- EIS/OIS, HDR, hidden-lens selection, AI models, and native ISP behavior remain device- and capability-dependent and require separate verification.

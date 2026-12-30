# FGCAM Camera & Video Quality Update

## Changes in this update
- Still-photo capture now requests CameraX maximum-quality capture mode and JPEG quality 98.
- Camera2 still capture requests high noise reduction and high edge processing (best-effort; device camera HAL support varies).
- Balanced image defaults: medium noise reduction, 25% smoothing, moderate sharpening, restrained clarity and contrast.
- Video cinematic capture targets 30 fps instead of 24 fps for smoother motion on supported devices.
- Fresh-install defaults now prefer HIGH video bitrate; existing user-selected settings remain preserved.
- EIS/OIS requests remain attached to the video capture use case as well as preview where supported.

## Important limitations
- CameraX and Camera2 requests are best-effort. Actual resolution, frame rate, stabilization and image processing depend on the phone's sensor, camera HAL, thermal state and supported camera combinations.
- This source update does not guarantee optical stabilization on a phone without OIS hardware.
- Video is encoded directly by CameraX; this update improves capture configuration, not post-recording frame interpolation or AI video restoration.

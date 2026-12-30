# X.PHOTON AI Subject Tracking — Stage 2

## Implemented in source
- Replaced contrast/gradient hotspot selection with ML Kit on-device object detection in stream mode.
- Enables multiple-object detection and classification; uses ML Kit tracking IDs to prefer the same visible object between frames.
- Selects a new target using object area, classifier confidence, and center preference.
- Smooths target coordinates and rate-limits autofocus metering updates to reduce focus hunting.
- Uses CameraX `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` at 640x480 to bound queued work.
- Keeps `ImageProxy` open until ML Kit's asynchronous task completes, then closes it in the completion callback.
- Enables autofocus tracking in photo and video/cinematic modes when AUTO TRACK is enabled.
- Closes the ML Kit detector when the camera controller is released.

## Dependency
`com.google.mlkit:object-detection:17.0.2`

## Limitations / validation required
- This is generic on-device object detection, not face identity recognition or guaranteed semantic tracking of every object class.
- The detector's model/runtime performance must be verified on target devices.
- CameraX may reject Preview + VideoCapture + ImageAnalysis on some hardware; the existing bind fallback drops analysis to preserve camera operation.
- Actual autofocus response depends on the camera's AF support and vendor implementation.
- No APK build or physical-device test is claimed in this environment.

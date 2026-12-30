# X.PHOTON Depth Model Integration

## Included
- Intel MiDaS v2.1 Small LiteRT/TFLite model at:
  `app/src/main/assets/depth/depth_model.tflite`
- `DepthBokeh.kt` preprocessing updated to ImageNet mean/std normalization.
- Input/output tensor type and shape checks added.
- Android app display name changed to `X.PHOTON`.
- Existing applicationId remains `com.fgcam.app` to preserve install identity.

## Scope limitation
The existing `DepthBokeh` call site is in the still-photo `ImageProcessor` path.
The current CameraX video recorder does not feed video frames through MiDaS.
Therefore this integration enables the model for the existing photo Bokeh path
only; it does not yet deliver Cinematic video depth blur.

## Validation
- ZIP structure and model asset presence are checked.
- Model file is the supplied MiDaS TFLite binary.
- Gradle build and physical-device inference have not been run in this environment.
- Device memory, inference latency, thermal behavior, and output quality remain to be tested.

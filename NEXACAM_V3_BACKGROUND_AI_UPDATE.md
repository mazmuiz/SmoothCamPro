# NexaCam V3 – background AI and smart photo finishing

This update extends the existing NexaCam iOS-style camera project rather than
replacing its capture engine.

## Existing capabilities confirmed in this source tree

- CameraX / Camera2 capture with runtime HAL capability inspection.
- Three-frame exposure-bracket HDR fusion (not motion-aligned; moving subjects
  can still ghost).
- TensorFlow Lite model catalog, including Zero-DCE low-light enhancement,
  super-resolution, segmentation, and a small motion-deblur model asset.
- ML Kit selfie segmentation for portrait background blur.
- Leica-inspired original NexaCam LUT looks (not official Leica profiles).
- Rolling video segment capture and JPEG + XMP + MP4 Motion Photo packaging.
- Existing single-thread post-capture executor for photo processing.

## Added in this update

`NexaSmartFinish.kt` adds a conservative, row-by-row luminance detail finish.
It runs after `AiLut.apply()` on the existing background photo-processing
executor, before JPEG encoding. It does not run in the live preview path.
The filter has a small sharpening amount and threshold to reduce halos and
skips images above 12 megapixels to keep memory and CPU use bounded.

The feature is enabled by default and can be controlled in code through:

- `NexaSmartFinish.enabled(context)`
- `NexaSmartFinish.setEnabled(context, false)`

The original captured bitmap is not modified. If processing fails or memory
is exhausted, the original bitmap is returned and saved.

## Device and validation notes

- The model assets are bundled in the project; actual inference depends on
  the model's input/output contract and available memory.
- Android API 27 remains the minimum SDK in this project.
- The added finish is conventional image processing, not a neural deblur
  model and cannot reconstruct detail lost to severe motion blur or focus error.
- This source update has not been built or tested on a physical OPPO A7.
  Run `./gradlew :camera26:assembleDebug` with JDK 17 and Android SDK, then
  test daylight, low-light, portrait, HDR, and Live Photo capture on device.

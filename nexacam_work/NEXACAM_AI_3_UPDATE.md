# NexaCam AI / Photo-Video Update

## Source changes in this package

- TFLite input and output handling now checks tensor data types and tensor quantization parameters rather than assuming every output is a float buffer.
- Quantized UINT8 image inputs use byte-domain RGB values and the model's quantization scale/zero point. FLOAT32 inputs retain normalized values; DeepLab-style input normalization is handled explicitly.
- Tensor input dimensions and output channel counts are read from the model signature. Unsupported signatures fail safely and the photo is retained instead of crashing the capture flow.
- Super-resolution output is reconstructed using the model's actual output width, height, and channel count. The previous grayscale-only reconstruction could discard color channels from RGB models.
- Super-resolution edge tiles are clipped safely, and intermediate scaled bitmaps are recycled.
- AI inference thread count is selected conservatively from the Android memory class (1–4 CPU threads). CPU is kept as the compatibility baseline for Android 8.1 and vendor-specific NNAPI drivers.
- Low-light auto AI remains post-capture only; it does not run on the live preview.
- LUT imports sanitize provider-supplied filenames before writing into the private LUT directory.
- Model errors are reported as skipped enhancement steps; the original photo is preserved.

## Photo and video scope

Photo AI remains post-capture: low-light enhancement, user-selected TFLite filters, segmentation, classification, super-resolution, portrait processing and LUT grading continue to use the existing capture pipeline.

Video recording retains the existing CameraX recording path and hardware/OEM camera processing. This source update does **not** claim full per-frame neural video denoise, AI super-resolution, or AI stabilization: those require a dedicated decoder/inference/encoder pipeline, device thermal and real-time profiling, and model-specific frame validation. Enabling such processing blindly on Android 8.1 / lower-memory devices could cause dropped frames, overheating, or failed recordings. The video path is therefore left stable rather than adding an unverified expensive transcode.

## Compatibility and validation

- `minSdk` remains 27 (Android 8.1).
- TFLite models are still packaged as uncompressed assets for memory-mapped loading.
- Build command: `./gradlew :camera26:assembleDebug`.
- Build could not be verified in this execution environment: Gradle 8.9 is not cached and network access to `services.gradle.org` is unavailable.
- Physical-device verification is still required for every bundled model, especially the output signatures and visual quality of Zero-DCE, DeepLab, U2Net, QuickSRNet and ABPN. A successful source edit is not proof that each model produces a correct image on every OEM.

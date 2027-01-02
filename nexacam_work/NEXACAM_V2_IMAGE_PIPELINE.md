# NexaCam V2 – HDR, AI Night and Portrait pipeline

Target: OPPO A7 CPH1901, Android 8.1 (minSdk 27). This update retains CameraX/Camera2 as the capture engine and the original NexaCam Leica-inspired `.cube` looks as optional post-capture grades.

## Capture and processing order

1. CameraX captures JPEG using the device camera HAL. Camera2 capabilities remain runtime-detected; unsupported OIS, manual sensor, RAW and video stabilization are never assumed.
2. If HDR is enabled, the controller captures a three-frame exposure bracket and fuses it. The fusion now checks frame count and dimensions and uses exposure-aware per-pixel weighting. It is not optical-flow alignment, so moving subjects may still produce ghosting.
3. Portrait mode uses ML Kit selfie segmentation when requested. The background blur remains strength-controlled; mask edges now use a smooth transition to reduce cut-out halos. If segmentation fails, the original image is retained.
4. The existing `AiLut` pipeline performs a small low-light luminance probe. When auto AI is enabled and the image is genuinely dark, it selects the bundled `zerodce_512_fp16.tflite` model. Other AI models are not loaded automatically.
5. Existing natural photo finishing, optional Leica-inspired LUT selection, and JPEG save follow. The Leica-inspired LUTs are original NexaCam looks, not Leica hardware, firmware, official profiles, or proprietary LUTs.

## OPPO A7 performance policy

- Keep AI inference on a 512×512 input for Zero-DCE; do not run every bundled model on each photo.
- Keep HDR frame resizing capped at 3264 px on the long edge before fusion.
- Keep HDR fusion memory-bounded and dimension-checked; motion alignment is not implemented, so moving scenes may show ghosting.
- Do not claim OIS, RAW, manual sensor or high-resolution video support until the device HAL reports it.
- Android 8.1 / API 27 remains the minimum supported platform.

## Validation status

Source integration is complete for this update. A successful Gradle build and physical-device image-quality test have not yet been confirmed. Verify HDR on static and moving scenes, low-light AI on dark/noisy frames, and portrait segmentation with hair, glasses and complex backgrounds on the actual CPH1901.

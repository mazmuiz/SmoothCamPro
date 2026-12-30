# FGCAM upgrade implementation status

## Added in this source revision
- Natural Skin Tone preference, persisted in Preferences DataStore and exposed as a Settings tile.
- A conservative saved-photo chroma-balancing pass, applied only when the preference is enabled. It uses a broad color-space skin heuristic; it is not AI face segmentation and must be visually checked across different skin tones and lighting.
- Existing processing defaults are retained: Smooth 25%, sharpening 40%, Noise Reduction LOW, Clarity 10%, neutral color (no automatic LUT/saturation).

## Not implemented / not claimed
- Timelapse Pro is not yet a complete feature. The current recording path is CameraX real-time VideoCapture. A proper interval-capture mode needs a dedicated capture lifecycle, frame queue, MP4 encoder/muxer, interruption handling, and UI integration. Simply speeding up a normal recording would not be true interval timelapse, so no fake toggle was added.
- No new camera hardware capability is assumed. EIS/OIS, 4K, HDR, FPS and portrait depth remain dependent on the active device/lens.

## Validation
- Source-level wiring was checked for the Natural Skin Tone setting and photo pipeline.
- No Gradle wrapper is included in this source tree and Gradle is not installed in this environment; therefore an APK build and device test could not be performed here.

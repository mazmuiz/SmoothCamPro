# X.PHOTON RAW / DNG Capture

## Implemented in this revision

- Detects `REQUEST_AVAILABLE_CAPABILITIES_RAW` and verifies that the active camera exposes at least one `RAW_SENSOR` output size.
- Adds a persistent RAW/DNG switch in Camera Settings. JPEG remains the default.
- When RAW is enabled, releases the active CameraX use cases, opens the selected Camera2 camera, captures a `RAW_SENSOR` frame, and writes it through `DngCreator` to `Pictures/XPhoton/RAW` using MediaStore.
- Rebinds the previous CameraX preview after the RAW capture attempt, including when capture fails.
- Reports unsupported RAW hardware in the setting tile and prevents enabling the mode when the selected lens does not advertise RAW output.
- Uses a bounded timeout for camera open, session configuration, and capture to avoid an indefinite shutter wait.

## Current limitations

- This first implementation writes DNG only. Simultaneous RAW + JPEG capture is not included yet.
- RAW capture bypasses the JPEG enhancement pipeline (LUT, denoise, sharpening, HDR merge, and AI processing). This is intentional because DNG stores sensor data for later editing.
- RAW is not available in video/Cinematic mode. Flash behavior, multi-frame RAW HDR, and RAW timer integration require separate work.
- Camera2 RAW availability and successful capture depend on the phone's camera HAL. Capability detection cannot guarantee every vendor implementation is bug-free.
- A real-device test is required to verify DNG compatibility, orientation, metadata, storage visibility, and preview recovery.

## Validation

Source-level integration has been added. A Gradle/Android build and device capture test were not run in this environment because this project archive does not include the Gradle Wrapper and no Gradle executable/Android SDK build environment is available here.

# GeoCam Live Photo engine additions

This update adds reusable Motion Photo primitives:

- `MotionPhotoWriter`: inserts XMP Motion Photo metadata and appends an MP4 payload to a JPEG.
- `MotionPhotoReader`: validates the embedded MP4 tail and extracts it for playback.
- `Mp4Trimmer`: trims supported MP4 tracks to a requested time window while seeking to a prior video sync sample.
- `LivePhotoView`: Compose/Media3 long-press playback surface for a companion video URI.

Media3 ExoPlayer/UI 1.3.1 dependencies were added. Existing CameraX 1.3.4 dependencies and the existing GeoCam capture path were retained to protect the known-good build baseline. The existing LIVE capture path remains the currently wired camera workflow; the new primitives are additive and are not represented as a completed replacement of the camera recording pipeline. A full continuous CameraX video-buffer replacement requires device testing for CameraX concurrent-use-case support, recording timestamps, and pre/post-roll behavior.

Build validation: not run in this environment (the project archive does not include a Gradle wrapper and no system Gradle executable is available).

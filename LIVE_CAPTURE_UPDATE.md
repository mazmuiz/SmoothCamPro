# FGCAM Live Capture Update

## Current implementation
1. LIVE mode keeps a bounded rolling preview-frame buffer before the shutter.
2. The buffer is snapshotted at the shutter boundary, before the full-resolution still capture returns.
3. The still image continues through the existing photo pipeline, including enabled LUT and image processing.
4. Preview frames are encoded to H.264/MP4 with Android MediaCodec and MediaMuxer.
5. The MP4 is appended after the JPEG EOI marker. An XMP APP1 packet is inserted into the JPEG with Google Camera Motion Photo metadata (`GCamera:MotionPhoto`, `GCamera:MicroVideoOffset`, and `GCamera:MicroVideoPresentationTimestampUs`).
6. If H.264 encoding or JPEG embedding fails on a device, the app retains the animated GIF fallback and reports that the embedded Motion Photo could not be created.
7. The main still remains named `FGCAM_LIVE_<timestamp>.jpg`, so the existing Gallery LIVE filter continues to recognize it.

## Important limits
- The motion clip is generated from sampled ImageAnalysis preview frames, not the camera's native full-resolution video stream. Its resolution and quality are therefore lower than the still photo.
- The XMP presentation timestamp is estimated from the rolling-buffer frame cadence. It is not yet synchronized to the exact Camera2 sensor timestamp of the still exposure.
- Embedded Motion Photo playback depends on the Android gallery/viewer recognizing the Google Camera XMP container. The current in-app gallery still shows the main JPEG; a dedicated embedded-motion playback surface is not included in this revision.
- Actual encoder availability, frame cadence, output compatibility, memory use, and device performance require physical-device testing.

## Device test checklist
1. Enable LIVE mode and capture several photos in bright and low light.
2. Check that each `FGCAM_LIVE_*.jpg` contains a trailing MP4 and the XMP Motion Photo fields.
3. Open the JPEG in a viewer that supports Google Camera Motion Photos and confirm motion playback.
4. Confirm the still image retains its normal full-resolution processing and LUT.
5. Confirm a device without a compatible H.264 encoder falls back cleanly to the GIF companion.
6. Repeat captures while watching preview smoothness, memory pressure, and thermal behavior.

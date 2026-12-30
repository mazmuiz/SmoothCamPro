# Motion Photo Engine Update

The LIVE capture path was upgraded from a still JPEG plus a companion GIF to an embedded JPEG/MP4 Motion Photo path. The implementation uses Android's MediaCodec AVC encoder and MediaMuxer, then writes XMP APP1 metadata and appends the MP4 payload to the JPEG.

The shutter path snapshots the rolling pre-shutter frames before waiting for the full-resolution still capture, then collects post-shutter frames. Existing UI and photo processing code are left in place. The GIF remains only as a fallback when the device cannot encode/embed the MP4.

This is source-level implementation, not a verified device result. The current video uses low-resolution ImageAnalysis frames and an estimated presentation timestamp. Exact sensor timestamp synchronization, native full-resolution motion capture, and in-app playback are still outstanding. No Gradle build or physical-device test was available in this environment.

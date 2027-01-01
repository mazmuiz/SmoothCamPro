NexaCam — Natural Daylight & Golden Hour Tuning
================================================

Changes made:
- Default photo tuning now uses restrained sharpening (0.055), mild saturation/contrast/gamma adjustments, and modest noise smoothing (0.14).
- The Natural, Vivid, Sharp, and Night presets were softened to reduce crunchy edges, halos, oversaturation, and excessive blur.
- Camera2 ISP noise reduction remains HIGH_QUALITY; edge enhancement changed from HIGH_QUALITY to FAST to avoid aggressive hardware edge sharpening. Actual ISP behavior remains device-dependent.
- Existing sunlight protection and LUT processing paths are retained.
- Capture remains JPEG quality 100 at capture; processed save remains JPEG quality 97.

Important limitations:
- Software tuning cannot recover clipped highlights, remove optical lens flare, or guarantee zero noise.
- Camera2 request options may be ignored or mapped differently by individual device camera HALs.
- No new multi-frame denoising or true HDR merge was added; avoid claiming computational HDR from these changes.
- Build/runtime verification is still required on target devices.

# FGCAM Photo Assist Update

## Added
- Automatic local light/detail balancing using a restrained CLAHE luminance blend.
- Runs after noise reduction and before natural skin tone/sharpening to reduce the chance of amplifying sensor noise.
- Safe fallback: if OpenCV is unavailable or processing fails, the existing image pipeline continues with the current bitmap.
- Conservative strength (0.28, capped internally) to avoid an artificial HDR appearance.

## Existing capabilities retained
HDR merge/tone mapping, noise reduction, Natural Skin Tone, smoothing, adaptive sharpening,
clarity, contrast, motion deblur, AI bokeh, LUT, and optional super resolution.

## Validation
Source-level integration only. A Gradle build and on-device image comparison are still required.
Actual results depend on camera sensor data, OpenCV initialization, device memory, and capture conditions.

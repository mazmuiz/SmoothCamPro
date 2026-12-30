# FGCAM LUT Engine Rebuild

## Scope
- Replaced the previous LUT application path with a clean CPU trilinear renderer.
- Kept the existing public `LutApplier.apply(...)` API so photo capture, preview, and media preview continue to use the same engine.
- Removed the unused placeholder AGSL/GPU branch from the runtime path; it previously did not sample actual LUT data.

## Quality
- Preserve imported `.cube` grids up to 65 points instead of resampling grids larger than 33 points.
- Keep trilinear interpolation and full-resolution processing for captured photos and exports.
- Keep alpha unchanged and blend by the selected LUT intensity.
- Validate cube size, data length, and non-finite values before accepting a LUT.

## Preview performance
- Live monitor is downsampled to approximately 320x240 maximum, with a single in-flight frame.
- Preview refresh is capped at 8 fps. This is a monitor-only preview; captured photo processing remains full resolution.
- Video recording continues to bypass live LUT analysis, matching the existing camera controller behavior.

## Compatibility / limitations
- Existing LUT database schema is unchanged, so this update does not deliberately wipe user presets or imported LUTs.
- The existing Room entity does not persist `.cube` DOMAIN_MIN / DOMAIN_MAX metadata. This rebuild does not claim support for non-default domains; add a versioned Room migration before enabling that feature.
- Android/Gradle build and OPPO device validation were not run in this environment.

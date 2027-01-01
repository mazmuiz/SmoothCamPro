NexaCam — Automatic Post-Capture AI
===================================

Implemented in this update:
- Automatic AI post-processing is enabled by default and can be switched off in the AI FOTO settings.
- A small 64x64 luminance probe classifies a captured image as low-light only when both average luminance and dark-pixel ratio pass conservative thresholds.
- Only low-light photos are routed through the existing Zero-DCE LiteRT model; daylight and ordinary golden-hour photos skip that neural model to preserve natural color and reduce processing time.
- Existing manually selected AI models and LUT processing remain available. Manual model selection takes precedence over automatic model selection.
- The probe runs in the existing post-capture processing path, not on the live camera preview.

Limitations / verification:
- This is single-image enhancement, not multi-frame computational night mode.
- It cannot recover clipped highlights or remove optical lens flare created inside the lens.
- Device performance and model output must still be tested on physical Android devices.
- Gradle build verification could not run in this environment because the wrapper needs Gradle 8.9 from services.gradle.org and network access was unavailable.

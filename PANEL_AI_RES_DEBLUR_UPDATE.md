# Panel AI RES & Deblur Motion Update

- Updated the quick photo panel to show six controls in one Liquid Glass row: EXPOSURE, AI, AI RES, ULTRA HDR, DEBLUR MOTION, and SMOOTH.
- AI toggles the existing AI bokeh setting (`aiBokehEnabled`).
- AI RES toggles the existing super-resolution pipeline (`superResolutionEnabled`).
- DEBLUR MOTION toggles the existing motion-deblur pipeline (`motionDeblurEnabled`).
- ULTRA HDR and SMOOTH use their existing settings and processing paths.
- Removed the IMPORT LUT item from the quick panel. LUT import and configuration remain available in Settings; no unrelated LUT processing code was deleted.
- Removed the floating LUT control from this panel flow; the quick panel itself contains no LUT button.

Build validation: not run in this environment because the supplied project archive has no Gradle wrapper and Gradle is not installed.

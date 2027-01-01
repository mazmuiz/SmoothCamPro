# NexaCam — iPhone-inspired Liquid Glass UI

This source tree already uses the iOS-inspired camera control architecture (`Controls26`): floating top controls, zoom selector, bottom mode carousel, shutter control, and translucent glass panels. The camera preview and capture pipeline remain native Android/CameraX.

## Visual direction
- iPhone Camera-inspired hierarchy: preview first, compact floating controls, prominent shutter, and a horizontally browsable mode selector.
- Liquid Glass surfaces: translucent dark gradients, thin bright rim, soft highlights, rounded capsules and panels.
- Minimal iconography and short labels; active states use the existing warm yellow accent.
- Gallery, settings, onboarding and camera overlays retain the shared glass palette.

## Compatibility and performance
- Keep blur effects restrained; avoid continuously blurring the live camera preview.
- Use existing Compose drawing/gradient surfaces so older Android devices are not forced into expensive real-time blur.
- This is an Android design inspired by iPhone Camera, not Apple's proprietary iOS interface or assets.

## Verification
The project source has not been compiled in this environment. Build and test on the target Android versions before release, especially camera preview, gallery navigation, settings, recording and capture flows.

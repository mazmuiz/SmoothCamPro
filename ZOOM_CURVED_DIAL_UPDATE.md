# Curved Zoom Dial — Liquid Glass

The camera zoom control now uses a curved, camera-style dial inspired by the supplied video reference.

## UI
- Semi-circular scale with fine and major tick marks.
- Cyan active marker and floating zoom readout.
- Preset landmarks are derived from the active camera's supported zoom values.
- Dark translucent Liquid Glass surface with a subtle rim highlight.
- Medium/SemiBold typography; no extra status label.

## Interaction and performance
- Drag and tap map directly to a logarithmic zoom range for a natural zoom feel.
- The scale is rendered in a single Compose Canvas pass.
- No real-time backdrop blur, bitmap shader, or continuous decorative animation is used while dragging.
- The existing camera zoom callback and configured zoom animation remain in place, so camera control behavior is not bypassed.

## Compatibility
- Uses existing Jetpack Compose dependencies and Android Canvas APIs.
- No new third-party dependency was added.
- Intended for the project's existing minSdk 26 configuration (Android 8.0+).

## Validation
- Source/archive integrity can be checked with `unzip -t`.
- A Gradle build was not run in this environment because the project archive does not contain `gradlew` / `gradle-wrapper.jar` and a system Gradle executable is unavailable. Build in Android Studio or add the project's approved Gradle wrapper before CI validation.

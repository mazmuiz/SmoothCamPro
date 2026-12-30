# X.PHOTON — Long Exposure Logic Repair

## Changes in this revision
- Camera characteristics are resolved for the currently selected front/back lens when building both Preview and ImageCapture.
- Manual ISO/shutter requests are only sent when Camera2 advertises `MANUAL_SENSOR`; otherwise AE remains enabled instead of sending a partial manual request.
- Exposure is clamped to the sensor exposure range and the sensor maximum frame duration. Frame duration is kept at least as long as exposure.
- The preview exposure is intentionally capped at approximately 1/30 s so a 5–30 s still exposure does not freeze the live view.
- ISO is clamped to the active sensor's reported sensitivity range.
- Manual focus is only requested when the lens reports a non-zero minimum focus distance and supports AF OFF. The UI's normalized 0..1 focus position is converted to the lens's diopter range instead of being incorrectly sent as a raw diopter value.
- The maximum-shutter query now reflects manual-sensor support and the effective exposure/frame-duration limit of the selected facing.

## Validation status
- Source-level review and ZIP integrity check performed.
- A Gradle build and physical-device validation were not performed in this environment because the supplied project archive does not include `gradlew`/the Gradle wrapper and no system Gradle installation is available.
- Camera HAL implementations can still clamp or ignore manual requests. Confirm exposure duration, preview behavior, focus direction, and saved EXIF on the target phone.

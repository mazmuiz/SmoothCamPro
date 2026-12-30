# GEOCAM build compatibility repair — Media3 / CameraX Effect

## Root cause
The project used Android Gradle Plugin 8.2.2 and compileSdk 34 while depending on `androidx.camera.media3:media3-effect:1.0.0-alpha04` and AndroidX Media3 1.7.1. Those dependencies require AGP 8.6.0+ and compileSdk 35+.

## Changes
- Android Gradle Plugin: 8.2.2 -> 8.6.1.
- Kotlin Android plugin remains 1.9.22 to stay aligned with the existing Compose compiler extension 1.5.8.
- compileSdk: 34 -> 35.
- targetSdk remains 34 to avoid opting into new Android runtime behavior as part of this build repair.
- minSdk remains 26, so Android 8.1 (API 27) remains within the declared install range.
- Added GitHub Actions workflow using JDK 17 and Gradle 8.7 to build `:app:assembleDebug`.

## Validation boundary
The source configuration has been updated to satisfy the reported dependency metadata requirements. A full Gradle build still needs to run in GitHub Actions or Android Studio; this environment does not have Android SDK/Gradle installed. Device runtime behavior must be tested on the target OPPO CPH1901.

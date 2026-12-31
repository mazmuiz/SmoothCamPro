# Android 8.1 compatibility update

This source tree has been adjusted to declare API 27 (Android 8.1) as the minimum SDK for both applications:

- `camera26`: `minSdk = 27`
- `launcher`: `minSdk = 27`

The existing AGP/Kotlin/Gradle versions and CameraX/Compose dependencies were kept unchanged. Runtime branches already present in the source continue to gate Android 12+ blur, Android 11+ camera display features, and Android 14+ special-use foreground-service startup.

## Important validation note

A Gradle build could not be completed in this environment because the Gradle wrapper distribution could not be downloaded (`UnknownHostException: services.gradle.org`). Therefore this is a source-level compatibility adjustment, not a verified APK build. Build both modules in GitHub Actions or another environment with network access:

```bash
./gradlew :camera26:assembleDebug :launcher:assembleDebug --stacktrace
```

Android 8.1 can install only if the final APK is built successfully and no third-party dependency or runtime code path requires a newer API. Some newer launcher effects and Android system integrations remain unavailable on Android 8.1 by design.

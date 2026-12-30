# FGCAM PRO

Android camera application built with Kotlin, Jetpack Compose, CameraX and Camera2 interop.

## Project

- Application ID / namespace: `com.fgcam.app`
- Minimum Android: API 26 (Android 8.0)
- Compile / target SDK: 34
- Java / Kotlin target: 17
- Camera stack: CameraX 1.4.2 with Camera2 interop and CameraX Media3 effects
- Settings: Preferences DataStore
- UI: Jetpack Compose with dark Liquid Glass components

## Build

Open the project root (the directory containing `settings.gradle.kts`) in Android Studio with JDK 17 and Android SDK 34 installed. This source archive does not include a Gradle Wrapper or a `.github/workflows` build workflow.

To build locally where Gradle 8.2 and Android SDK 34 are installed:

```bash
gradle --no-daemon :app:assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Live Photo timing repair

Live Photo durations are selectable as 3, 6 or 10 seconds. The duration deadline is based on CameraX's actual `VideoRecordEvent.Start` timestamp. Still-photo capture time is included in that duration, and the companion recording is stopped as soon as the deadline is reached. The recorder handle remains held until CameraX sends `Finalize`, preventing a second recording from racing the previous output's finalization.

## Hardware-dependent features

Camera capabilities vary by device, lens and supported CameraX stream combinations. Resolution, frame rate, stabilization, manual controls, HDR and analysis features may be unavailable on some hardware. The source contains capability checks and fallbacks, but real behavior must be verified on the target phone.

## Validation status

The source archive did not include a Gradle Wrapper. This editing environment does not have Gradle or an Android SDK installed, so an Android compile, APK build and physical-device camera test could not be performed here. Use Android Studio with the stated JDK and SDK versions to obtain the first authoritative build result. Do not treat this source update as a device-tested release.

## Revision C — uji stabilisasi video
Lihat [`REVISION_C_TEST_GUIDE.md`](REVISION_C_TEST_GUIDE.md) untuk perubahan, batasan, dan langkah pengujian perangkat. EIS/OIS kini diminta pada use case VideoCapture juga. Dukungan aktual bergantung pada perangkat dan Camera HAL. Full Smooth masih berlaku untuk foto tersimpan saja; pemrosesan smoothing video belum tersedia. APK belum diuji/kompilasi di lingkungan pembuat ZIP ini.


## Pembaruan stabilitas LUT preview

Pemrosesan LUT pada preview sekarang berjalan asynchronous pada worker `Dispatchers.Default`.
Analyzer tidak lagi menunggu pemrosesan LUT menggunakan `runBlocking`; saat satu frame sedang
diproses, frame analisis berikutnya dilewati (tidak ditumpuk dalam antrean). Sampling tetap
dibatasi sekitar satu dari tiga frame. Perubahan ini ditujukan untuk mengurangi stutter saat LUT
aktif, terutama pada perangkat dengan CPU terbatas. Ini bukan jaminan FPS tertentu dan tetap
perlu diuji pada perangkat fisik.

## Status cakupan fitur lanjutan

Arsip ini mempertahankan implementasi asli yang sudah ada (CameraX/Camera2, LUT, zebra,
focus peaking, horizon, kontrol manual, preset, pemrosesan OpenCV, serta integrasi dependency
TensorFlow Lite). Tidak semua butir dalam spesifikasi MASTER PROMPT dapat diverifikasi atau
dianggap selesai hanya dari keberadaan dependency. Contohnya, AI enhancement memerlukan model
TFLite yang valid; dukungan RAW/DNG, multi-frame night, histogram live, dan variasi lensa harus
diverifikasi/diimplementasikan per kemampuan perangkat. Jangan menganggap fitur tersebut aktif
jika UI atau model/hardware tidak menyediakannya.

Build CI tidak disertakan dalam arsip sumber ini. Siapkan workflow CI terpisah sebelum
mengandalkan build otomatis; APK release juga memerlukan konfigurasi penandatanganan.


## Live Capture update
- LIVE shutter now saves a full-resolution processed JPEG and a companion animated GIF using the same `FGCAM_LIVE_` basename.
- `LiveFrameGrabber` keeps a bounded 1-second low-resolution pre-roll while LIVE analysis is enabled, then appends post-shutter frames.
- The Gallery LIVE filter identifies both the still photo and companion GIF. Tapping the GIF tile opens it with an Android viewer.
- This is a paired JPEG + GIF implementation. It is **not** yet an embedded JPEG + MP4 Motion Photo with XMP metadata.


## Hybrid iPhone + Xiaomi Leica profile

The project now defaults to a restrained FGCAM Hybrid profile for photo and video.
Photo processing keeps the existing Natural Skin Tone, OpenCV, AI-photo and LUT paths.
Video uses a lightweight CameraX Media3 effect targeted at both Preview and VideoCapture,
so the base Hybrid grade is included in encoded recordings. The profile targets 1080p30,
uses a lower-quality fallback to 720p, and provides 12/16/20 Mbps bitrate choices.
Camera2 FPS ranges and EIS/OIS modes are queried instead of assuming the phone supports them.

See [`FGCAM_HYBRID_IPHONE_XIAOMI_IMPLEMENTATION.md`](FGCAM_HYBRID_IPHONE_XIAOMI_IMPLEMENTATION.md)
for the implementation details and known limitations. The custom selectable LUT preview path
is still not baked into MP4 output by this update.


## GEOCAM Full Liquid Glass UI
See `GEOCAM_LIQUID_GLASS_FULL_REDESIGN.md` for the unified translucent graphite/silver Liquid Glass design across the camera, settings, tools, mode selector, gallery, object scanner, device scan, PRO controls, permission screen and splash. The rendering uses lightweight gradients/rims/shadows and intentionally avoids expensive true backdrop blur on Android 8.x devices.

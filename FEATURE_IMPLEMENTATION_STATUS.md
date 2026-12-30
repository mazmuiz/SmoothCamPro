# FGCAM — Status Audit Fitur Tambahan

Dokumen ini membedakan fitur yang benar-benar sudah memiliki jalur kode dari fitur yang baru berupa model/aset atau belum diintegrasikan. Keberadaan nama/model tidak dianggap sebagai bukti fitur bekerja.

## Sudah memiliki implementasi dasar di source
- HDR bracket merge dan single-frame tone mapping (`HdrMerger`, `ImageProcessor`). Catatan: capture multi-frame dan alignment pada perangkat tetap perlu divalidasi.
- Motion Blur Reduction melalui model TFLite Motion Deblur (`MotionDeblur`). Hasil tergantung model, input, dan performa perangkat.
- Super Resolution 2x melalui model TFLite (`SuperResolution`). Batas output dan fallback sudah diterapkan di implementasi.
- Focus Peaking (`PeakingAnalyzer`, `PeakingOverlay`).
- Smart Exposure Zebra (`ZebraAnalyzer`, `ZebraOverlay`). Belum menyamakan ini dengan histogram live lengkap.
- Horizon Level (`HorizonLevelController`, `HorizonLevel`). Belum merupakan Horizon Lock video.
- Lens/codec capability checks dasar (`CapabilityChecker`, `CheckFeatureSupportUseCase`). Belum merupakan enumerasi penuh lensa fisik dan seluruh kombinasi resolusi/FPS.
- Preset kamera (`PresetViewModel`, repository, Room).

## Belum terbukti terintegrasi sebagai fitur siap pakai
- Advanced Low-Light Denoise multi-frame: denoise dasar ada; model low-light `zerodce_512_fp16.tflite` hanya kandidat dan belum boleh diaktifkan tanpa validasi tensor/preprocessing.
- AI Subject Tracking: sudah ditambahkan integrasi ML Kit Object Detection stream mode untuk deteksi multi-objek, tracking ID, smoothing koordinat, dan autofocus pada mode foto/video. Perlu build dan uji perangkat; tidak semua kelas objek dijamin dikenali.
- Lens Correction: belum ada pipeline koreksi distorsi/vignetting yang terhubung.
- Natural Skin Tone Engine: belum ada pipeline khusus yang tervalidasi.
- Focus Bracketing: belum ada urutan capture fokus yang terhubung.
- Long Exposure: kontrol shutter PRO dan request manual still capture Camera2Interop ditambahkan pada Stage 5; batas maksimum mengikuti metadata sensor. Belum diuji pada perangkat fisik.
- False Color Monitoring: belum ada overlay false-color yang terhubung.
- Timelapse Pro: belum ada mode timelapse khusus yang terhubung.
- Multi-Frame HDR+: merger ada, tetapi capture bracket otomatis, alignment, dan validasi hasil harus diselesaikan sebelum disebut HDR+ lengkap.
- Horizon Lock: level horizon tersedia; penguncian orientasi video belum tersedia.

## Default pemrosesan foto
- Smooth: 25%.
- Sharpening: 40% (nilai sharpening dan camera sharpness default disetel 40%; nilai gabungan pipeline tetap dibatasi 0–100%).
- Noise Reduction: LOW.
- Clarity: 10%.
- Warna: tidak menambahkan saturasi atau LUT secara otomatis.

## Update implementasi tahap berikutnya
- RAW/DNG Stage 1: jalur Camera2 RAW_SENSOR + DngCreator tersedia di source; dukungan perangkat dan hasil file tetap perlu diuji.
- AI Subject Tracking Stage 2: mengganti pencarian gradien dengan ML Kit on-device object detection; menambahkan tracking ID dan autofocus follow untuk mode foto serta video/cinematic.

## Validasi
Belum ada klaim build Gradle atau pengujian perangkat dari revisi ini. Jalankan workflow GitHub Actions / Android Studio dan uji pada perangkat target. Fitur berbasis Camera2/TFLite wajib diperiksa pada hardware nyata.


## Stage 3 — Lens Correction (source integration)
- Camera2 still-capture requests now use advertised high-quality shading, color-aberration, and (API 28+) distortion-correction modes.
- Unsupported capabilities are skipped. Physical-device validation remains pending.


## Stage 5 — Long Exposure (source integration)
- Shutter PRO diperluas; slider mengikuti exposure-time range dan maximum frame duration kamera aktif.
- Still-capture request menerapkan AE off, ISO, exposure time, dan frame duration. Preview dibatasi agar tetap responsif; perubahan parameter PRO memicu rebind ImageCapture.
- Perlu build dan pengujian perangkat; dukungan bergantung pada Camera HAL.

## Catatan tahapan
- Stage 4 Focus Bracketing/Focus Stacking masih berupa rancangan dan belum terintegrasi pada source ZIP yang tersedia.

# GEOCAM — Ringkasan gabungan (2026-12-30)

Status: **belum dikompilasi dan belum diuji di perangkat.** Jalankan `./gradlew :app:assembleDebug` sebelum rilis.

## 1. Izin, scanner, dan Live
- Tombol "Izinkan semua" (`PermissionScreen.kt`).
- Analisis perangkat diganti progress bar sinematik (`DeviceScanScreen.kt`).
- Durasi Foto LIVE 3 / 6 / 10 detik, tersimpan dan dipakai controller (bug lama diperbaiki).

## 2. Navigasi dan pengaturan
- LAINNYA dihapus dari strip alat dan daftar alat.
- Tombol gear di kanan atas membuka Pengaturan langsung (`CameraScreen.kt`).
- Reset Settings di header Pengaturan (`CameraSettingsDataStore`, `SettingsViewModel`, `SettingsPanel`).

## 3. Kamera
- White balance mode PRO (foto): Kelvin dipetakan ke mode AWB Camera2 (`CameraXSetup.kt`).
- Zoom sesuai lensa: 0,5x hanya tampil jika rentang zoom mendukung (`CameraController`, `ZoomControl`).
- Ripple shutter (`CameraScreen.kt`). Belum terikat ke selesainya penyimpanan.
- Splash Live dan pencahayaan EV sudah diverifikasi dari kode.

## 4. Metadata foto (Tahap 1)
- XMP namespace `fgcam` (nama LUT, intensitas, zoom, mode, pipeline) ditulis ke semua foto (`util/JpegXmp.kt`).

## 5. LUT GPU (Tahap 2 dan 3)
- `camera/GpuLutSurfaceProcessor.kt`: OpenGL ES 3.0, LUT 3D, grading dasar Hybrid untuk video.
- Preview mode non-video dan rekaman video memakai jalur GPU ini. Video tetap punya cadangan Media3.
- Fallback ke jalur CPU/Media3 jika GL gagal.

## 6. Tampilan (Tahap 4, sebagian)
- `liquidGlass` (dipakai di 17 file) diubah ke gaya iOS 13 dark: permukaan semi-transparan, hairline, kilau atas, bayangan lembut.
- **Belum**: penyesuaian layout per layar, ikon, tipografi, dan sheet gaya iOS 13.

## Yang belum dikerjakan
- Redesign layout per layar gaya iOS 13 (kamera, pengaturan, galeri, splash).
- Blur backdrop sungguhan (sengaja dihindari untuk FPS di API 26-30).
- Penerapan LUT ke video yang sedang berjalan saat LUT diganti.
- Validasi EIS/OIS di perangkat (sudah dicek lewat CameraCharacteristics, belum diuji).

## Daftar uji yang disarankan
1. Build dan install.
2. Izin: tombol "Izinkan semua" meminta semua izin sekaligus.
3. Foto: LUT, XMP (`exiftool -xmp:all`), warna preview vs hasil.
4. Live: pilih 3/6/10 d, cek klip.
5. Video: rekam dengan dan tanpa LUT, cek warna dan frame drop.
6. Kamera depan: preview tidak terbalik.
7. Gear Pengaturan, Reset Settings.
8. Tampilan glass di semua layar: terbaca, kontras cukup.

## Pembaruan tampilan (putaran lanjutan)
- **Tipografi (global)**: `ui/theme/Type.kt` memakai skala teks iOS 13 (caption 11, footnote 13, subheadline 15, headline 17). Berlaku ke semua layar. Font SF Pro tidak dibundel (lisensi), memakai font sistem dengan ukuran dan bobot iOS.
- **Layar izin**: judul besar "Izin", daftar berkelompok dengan pemisah hairline, tombol berbahasa kalimat biasa. Logika izin tidak berubah.
- **Glass (global)**: `liquidGlass` gaya iOS 13 dark, dipakai di 17 file.

### Belum disesuaikan per layar
- Kamera: bar atas, strip alat, dan pemilih mode.
- Pengaturan: grid kartu dan header.
- Galeri, pemindaian perangkat, splash, dan panel LUT/Pro.

## Layar kamera (putaran lanjutan, belum dilihat di perangkat)
- **Strip alat** (`ToolPanel.kt`): ikon 20 dp dalam lingkaran 34 dp, label caption 11 sp satu baris (sebelumnya 7 sp), lebar tombol 64 dp.
- **Pemilih mode** (`ModeSelector.kt`): label footnote 13 sp, terpilih semibold putih, lainnya abu-abu.
- **Bar atas** (`GlassTopBar.kt`): hanya mewarisi tipografi dan glass baru. Layout belum diubah.
- Perlu dilihat langsung: label tombol alat bisa terpotong di layar sempit, dan pemilih mode perlu dicek saat digeser.

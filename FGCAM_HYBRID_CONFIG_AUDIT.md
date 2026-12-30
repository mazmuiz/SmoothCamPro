# FGCAM Hybrid Camera Configuration Integration — Audit & Change Log

Tanggal: 30 Desember 2026

## Ringkasan arsip yang diperiksa
Semua arsip yang dilampirkan berhasil dibuka dan diekstrak:
- `GEOCAM_FIX.zip`: 259 entri, sekitar 77.9 MB data tak terkompresi.
- `Origin-Camera-main.zip`: 300 entri, sekitar 1.40 MB.
- `PixelCam-main.zip`: 50 entri, sekitar 1.39 MB.

Proyek utama tetap `GEOCAM_FIX`; namespace dan applicationId tetap `com.fgcam.app`.
Tidak dibuat proyek Android baru dan tidak ada dependency Gradle baru.

## Hasil inventaris

### GEOCAM_FIX (proyek utama)
Ditemukan 117 file Kotlin, 16 XML, 10 model `.tflite`, 2 shader `.agsl`, dan tidak ditemukan `.cube`, `.onnx`, atau kumpulan JSON/XML konfigurasi kamera siap pakai. Model yang sudah ada:
- `depth/depth_model.tflite` (66,338,288 byte)
- `models/efficientnet_lite0_uint8.tflite` (5,434,493 byte)
- `models/mfdnet_float16.tflite` (71,300 byte)
- `models/motion_deblur_small_256.tflite` (311,572 byte)
- `models/quicksrnet_small.tflite` (136,452 byte)
- `models/segmentation_2.tflite` (2,780,051 byte)
- `models/selfie_segmenter.tflite` (249,537 byte)
- `models/sr_abpn_x2_quant.tflite` (45,352 byte)
- `models/vdsr_256_fp16.tflite` (1,354,192 byte)
- `models/zerodce_512_fp16.tflite` (178,900 byte)

Inventaris mengikuti `AI_MODEL_CATALOG.md` di proyek. File model yang ada tidak otomatis berarti semuanya aktif. Jalur aktif yang dinyatakan source proyek mencakup Motion Deblur, Super Resolution, Depth Bokeh, dan object detection; sejumlah model lain masih hanya kandidat dan tidak diaktifkan oleh pekerjaan ini.

### Origin Camera
Ditemukan `CamConfig.kt` (92,872 byte), 75 Kotlin, dan 134 XML. File ini berisi pengaturan kamera/controller, bukan file konfigurasi eksternal yang bisa disalin langsung ke FGCAM. Digunakan sebagai referensi desain/pola konfigurasi saja.
Lisensi arsip: MIT. Tidak ada kode Origin yang disalin ke proyek final.

### PixelCam
Ditemukan `PhotographicStyle.kt`, `PhotoProcessor.kt`, `CameraController.kt`, dan `CameraViewModel.kt`. `PhotographicStyle.kt` mendefinisikan gaya warna berbasis ColorMatrix (saturasi, kontras/brightness, dan tint), sedangkan `PhotoProcessor.kt` menerapkan ColorMatrix ke bitmap setelah capture.
README menyatakan lisensi Apache-2.0. Tidak ada kode atau aset PixelCam yang disalin; prinsip pemrosesan warna diadaptasi ke mesin FGCAM yang sudah ada.

### Lumen Camera
Tidak ada arsip Lumen Camera di antara unggahan. Referensi publik yang ditemukan adalah repository `jeshiomurmu/lumen-camera`, yang menyatakan lisensi Apache-2.0 dan menyediakan konsep RAW burst/HDR, night stacking, C++ imaging core, AI denoise/zoom, dan LUT. Tidak ada file Lumen yang diunduh atau disalin ke proyek ini. API, model, dan konfigurasi Lumen belum divalidasi terhadap FGCAM/Android 8.1.

### Xiaomi Leica
Tidak ada konfigurasi internal Xiaomi/Leica, file tuning vendor, atau LUT resmi dalam arsip. Xiaomi secara publik menjelaskan karakter Leica Authentic sebagai warna natural/akurat dan Leica Vibrant sebagai warna lebih vivid dengan saturasi/kontras yang ditingkatkan. Dua profil FGCAM di bawah ini adalah simulasi buatan FGCAM berdasarkan deskripsi publik tersebut, bukan profil Leica asli.

## Perubahan yang diintegrasikan
1. Ditambahkan `app/src/main/assets/camera_configs/camera_profiles.json` sebagai index profil.
2. Ditambahkan 9 JSON profil di `color_profiles/`:
   - `natural.json`
   - `leica_authentic.json`
   - `leica_vibrant.json`
   - `pixel_natural.json`
   - `pixel_hdr.json`
   - `cinematic.json`
   - `night_pro.json`
   - `portrait_natural.json`
   - `professional_neutral.json`
3. Ditambahkan `FgcamProfileCatalog.kt`. Catalog membaca JSON dari assets sekali saat objek dibuat, cache profil, dan fallback ke Natural bila profil hilang/rusak.
4. Profil dipetakan ke parameter yang sudah digunakan `ImageProcessor`: sharpening, camera sharpness, clarity, contrast, natural skin tone, HDR single-frame, noise reduction, color strength, dan saturation.
5. Pilihan profil disimpan melalui AndroidX DataStore menggunakan key `look_profile_id`, sehingga tetap tersimpan setelah aplikasi ditutup.
6. Ditambahkan kontrol pemilih profil pada SettingsPanel. Ketuk berulang untuk berpindah di antara sembilan profil.
7. `NaturalColorEngine` menerima skala saturasi profil, tanpa menambah dependency.
8. Tidak ada LUT palsu atau `.cube` kosong. Alur import LUT yang sudah ada tetap dipertahankan.

## Daftar konfigurasi dan pemetaan

| File | Fungsi dan sumber | Runtime / kompatibilitas |
|---|---|---|
| `camera_profiles.json` | Index profil internal FGCAM | Dibaca oleh `FgcamProfileCatalog` |
| `color_profiles/natural.json` | Natural, tuning FGCAM | Dipakai pipeline foto |
| `color_profiles/leica_authentic.json` | Simulasi karakter Authentic berdasar deskripsi publik Xiaomi | Bukan file Leica; dipakai pipeline foto |
| `color_profiles/leica_vibrant.json` | Simulasi karakter Vibrant berdasar deskripsi publik Xiaomi | Bukan file Leica; dipakai pipeline foto |
| `color_profiles/pixel_natural.json` | Tuning FGCAM terinspirasi pola photographic style PixelCam | Bukan profil Google Pixel |
| `color_profiles/pixel_hdr.json` | Memakai HDR single-frame FGCAM yang sudah ada | Bukan HDR+ Pixel |
| `color_profiles/cinematic.json` | Kontras dan saturasi untuk gaya cinematic | Tidak menambahkan LUT |
| `color_profiles/night_pro.json` | Denoise lebih tinggi, sharpening lebih rendah, HDR single-frame | Kualitas bergantung sensor dan budget pemrosesan |
| `color_profiles/portrait_natural.json` | Skin tone natural dan sharpening/clarity rendah | Tidak mengaktifkan segmentasi baru |
| `color_profiles/professional_neutral.json` | Tuning netral | Tidak memaksa RAW/DNG |

Tidak ada XML, `.cube`, `.onnx`, atau konfigurasi OEM yang bisa dinyatakan tersedia dari ketiga ZIP.

## Ketergantungan dan lokasi integrasi
- `CameraSettings.kt`: menyimpan ID profil terpilih.
- `CameraSettingsDataStore.kt`: persistensi pilihan profil.
- `SettingsViewModel.kt`: siklus pemilihan profil.
- `SettingsPanel.kt` dan `CameraScreen.kt`: kontrol UI.
- `FgcamProfileCatalog.kt`: pemuatan dan validasi ringan JSON.
- `ImageProcessor.kt`: menerapkan parameter profil pada pipeline still-photo.
- `NaturalColorEngine.kt`: saturasi/warna akhir.
- `AppModule.kt`: dependency injection.
- Tidak ada dependency eksternal baru; parsing menggunakan `org.json` Android.

## Kompatibilitas dan batasan perangkat
- `minSdk` proyek: 26 (Android 8.0+), sehingga Android 8.1 termasuk dalam rentang SDK.
- `compileSdk`: 35; `targetSdk`: 34.
- `applicationId` dan namespace tetap `com.fgcam.app`.
- Java target 17 dan Android Gradle Plugin 8.6.1 tetap seperti proyek asal.
- Profil ini terutama mengubah pemrosesan foto hasil capture; bukan mengubah sensor tuning/HAL vendor, dan bukan profil video/RAW.
- Camera2 manual sensor, OIS/EIS, RAW, ukuran stream, dan mode lainnya tetap bergantung pada kemampuan yang dilaporkan kamera perangkat melalui API publik.
- OPPO CPH1901 belum diuji fisik. Dukungan API level tidak menjamin seluruh fitur Camera2/RAW/extension tersedia pada firmware perangkat.
- Model AI yang ada tidak diganti atau diduplikasi. Tidak dilakukan klaim performa atau kualitas inferensi tanpa uji perangkat.

## Validasi yang dilakukan
- Ketiga ZIP berhasil dibuka dan inventaris file dibuat.
- JSON proyek: 10 file, seluruhnya lolos parsing.
- XML proyek: 16 file, seluruhnya lolos parsing.
- 9 profil JSON baru: seluruh file dirujuk index dan ID-nya cocok.
- Model TFLite: 10 file ditemukan dan header FlatBuffer/TFL3 terlihat. Pemeriksaan ini bukan validasi tensor, operator, metadata, atau inferensi.
- LUT `.cube`: tidak ditemukan.
- Dependency: tidak ada dependency Gradle baru.
- Build Debug: BELUM DAPAT DIJALANKAN. Arsip tidak menyertakan Gradle Wrapper (`gradlew`) dan lingkungan ini tidak memiliki executable Gradle maupun Android SDK. APK Debug tidak dihasilkan.
- Uji perangkat OPPO CPH1901: BELUM DILAKUKAN.

## Status
- Berhasil diverifikasi: pembukaan ZIP, inventaris, JSON/XML parsing, path profil, file model dan header.
- Terintegrasi pada source: profil JSON, DataStore, UI pemilih, mapping ke ImageProcessor.
- Belum dikompilasi: seluruh source patch.
- Belum diuji: preview/capture di perangkat, kualitas warna, performa, suhu, konsumsi RAM, dan perilaku Camera2 vendor.
- Tidak tersedia: file konfigurasi proprietary Xiaomi/Leica, file `.cube` dari unggahan, konfigurasi Lumen yang teruji langsung pada FGCAM.

## Referensi publik
- Lumen Camera: https://github.com/jeshiomurmu/lumen-camera (Apache-2.0; dipakai sebagai referensi konseptual saja).
- Android CameraX / Camera2 interop: https://developer.android.com/media/camera/camerax/architecture
- Android Camera samples: https://github.com/android/camera-samples
- Xiaomi Leica Authentic/Vibrant: https://www.mi.co.id/id/support/faq/details/KA-516089/
- PixelCam source archive supplied by user: `PixelCam-main/` (README menyatakan Apache-2.0).
- Origin Camera source archive supplied by user: `Origin-Camera-main/` (MIT LICENSE).

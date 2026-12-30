# GeoCam — Audit Duplikasi Model dan Fitur AI

Tanggal audit: 2026-12-29  
Berkas sumber: `X_PHOTON_V7_GEOCAM_LIQUID_GLASS.zip`  

## Ringkasan keputusan

Tidak ada model TFLite yang disalin dua kali di dalam `app/src/main/assets/` berdasarkan perbandingan SHA-256 seluruh model `.tflite` yang ada.

Tiga unggahan model diperiksa terhadap aset proyek:

| Unggahan | SHA-256 | Hasil dibanding proyek | Keputusan |
|---|---|---|---|
| `selfie_segmenter.tflite` (249,537 byte) | `191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b` | Identik byte-per-byte dengan `app/src/main/assets/models/selfie_segmenter.tflite` | Tidak disalin lagi. Satu salinan dipertahankan. |
| `efficientnet-tflite-lite0-int8-v2.tar.gz` → `2.tflite` (5,434,493 byte) | `aa03e4017f54fd5c743bd397b0a3e136fab0942f9c7cd715064a31ca3e4fc996` | Identik byte-per-byte dengan `app/src/main/assets/models/efficientnet_lite0_uint8.tflite` | Tidak disalin lagi. Satu salinan dipertahankan. |
| `mobilenet_v1_1.0_224_quant.tflite` (4,276,352 byte) | `ecc3a67c47c5a609ec35f6a58a7d97532834e43df4cb7d3f1204a8164b7d20dd` | Tidak ada salinan file yang identik di proyek | Tidak ditambahkan: fungsinya satu kategori dengan EfficientNet, yaitu klasifikasi gambar/adegan. GeoCam mempertahankan EfficientNet sebagai satu-satunya kandidat Scene Detection agar tidak memelihara dua classifier untuk fitur yang sama. |
| `labels_mobilenet_quant_v1_224.txt` (10,484 byte) | `536feacc519de3d418de26b2effb4d75694a8c4c0063e36499a46fa8061e2da9` | Tidak ada di proyek | Tidak ditambahkan karena label tersebut terikat pada model MobileNet yang tidak dipilih. Jangan memasangkan label MobileNet ke EfficientNet tanpa memverifikasi urutan kelasnya. |

## Status fitur setelah audit

| Kemampuan | Implementasi yang dipertahankan | Status faktual |
|---|---|---|
| Bokeh Portrait AI | `DepthBokeh` menggunakan `depth/depth_model.tflite` (MiDaS) | Memiliki jalur pemrosesan foto di `ImageProcessor`; tetap perlu validasi perangkat. |
| Bokeh bawaan perangkat | CameraX BOKEH Extension | Fallback bila model MiDaS tidak digunakan/tersedia, bukan diproses bersamaan dengan MiDaS. |
| Selfie segmentation | `models/selfie_segmenter.tflite` | Aset tersedia, tetapi belum ditemukan pemanggilan/inferensi model dalam source Kotlin. Tidak dibuat sebagai mesin Portrait kedua. |
| Semantic/object segmentation | `models/segmentation_2.tflite` | Aset tersedia; belum ditemukan integrasi inferensi dalam source Kotlin. Bukan tombol Portrait kedua. |
| Scene Detection | `models/efficientnet_lite0_uint8.tflite` | Aset tersedia, tetapi belum ditemukan classifier/inferensi yang memanggilnya. Scene Detection belum boleh disebut aktif. |
| Object tracking | ML Kit Object Detection melalui `SubjectTracker` | Jalur deteksi/tracking tersendiri; bukan pengganti classifier Scene Detection. Perlu uji perangkat. |
| AI Super Resolution | `SuperResolution` + `sr_abpn_x2_quant.tflite` | Jalur kode tersedia. |
| Motion Deblur | `MotionDeblur` + `motion_deblur_small_256.tflite` | Jalur kode tersedia. |

## Perbaikan duplikasi yang diterapkan

1. Panel cepat Portrait sebelumnya menampilkan tombol `AI` dan `BOKEH` yang keduanya mengubah `aiBokehEnabled`. Tombolnya disatukan menjadi satu kontrol `BOKEH`; slider gaya/kekuatan blur tetap terpisah karena mengatur parameter, bukan mengaktifkan mesin kedua.
2. `CameraXSetup.resolveCameraSelector()` sebelumnya dapat memilih CameraX BOKEH saat `aiBokehEnabled` aktif, sementara `ImageProcessor` juga menjalankan MiDaS Bokeh. Sekarang hanya satu jalur dipilih: MiDaS jika tersedia dan aktif, atau CameraX BOKEH sebagai fallback.
3. Model MobileNet tidak dimasukkan karena EfficientNet sudah menjadi kandidat classifier tunggal pada proyek. Tidak ada dua model yang menjalankan Scene Detection secara paralel.

## Batasan validasi

- Tidak ada APK yang dibangun pada sesi audit ini: proyek tidak menyertakan `gradlew` dan tidak tersedia instalasi Gradle pada lingkungan pemeriksaan.
- Tidak ada uji kamera fisik, pengukuran FPS, akurasi prediksi, atau tes thermal.
- Metadata tensor dan preprocessing penuh model yang belum terhubung tidak diklaim telah divalidasi.
- Aset model di dalam APK tidak otomatis membuat fitur aktif. Fitur baru boleh ditampilkan sebagai aktif setelah ada pipeline preprocessing, inferensi, postprocessing, dan pengujian.

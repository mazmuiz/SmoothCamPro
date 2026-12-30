# GeoCam — AI Model Catalog

Katalog ini membedakan aset model dari fitur yang benar-benar dipanggil source Kotlin. Keberadaan file `.tflite` tidak otomatis berarti fitur aktif.

## Jalur pemrosesan yang sudah ditemukan di source

| Fitur | Model / implementasi | Status |
|---|---|---|
| AI Super Resolution 2x | `sr_abpn_x2_quant.tflite` melalui `SuperResolution` dan `ImageProcessor` | Jalur kode tersedia; fallback ke foto asal bila gagal. |
| Motion Deblur | `motion_deblur_small_256.tflite` melalui `MotionDeblur` dan `ImageProcessor` | Jalur kode tersedia; fallback ke foto asal bila gagal. |
| AI Bokeh / Portrait | `depth/depth_model.tflite` melalui `DepthBokeh` dan `ImageProcessor` | Jalur pemrosesan foto tersedia. CameraX BOKEH menjadi fallback saja agar tidak terjadi blur ganda. |
| Object Tracking | ML Kit Object Detection melalui `SubjectTracker` | Jalur deteksi/tracking tersedia; perlu uji perangkat. |

## Aset tersedia tetapi belum menjadi fitur aktif

| Potensi fitur | Aset | Catatan |
|---|---|---|
| Scene Detection | `efficientnet_lite0_uint8.tflite` | Satu-satunya kandidat classifier yang dipertahankan. Belum ditemukan kode inferensi/pemetaan label di source. |
| Portrait Foreground Segmentation | `selfie_segmenter.tflite` | Aset tersedia, tetapi belum terhubung. Tidak diaktifkan sebagai Bokeh kedua karena Portrait sudah memakai `DepthBokeh`. |
| Semantic/Object Segmentation | `segmentation_2.tflite` | Aset tersedia, tetapi belum ditemukan decoder mask dan integrasi UI. Jangan tampilkan sebagai fitur aktif. |
| Low-Light Enhancement | `zerodce_512_fp16.tflite` | Kandidat saja; preprocessing/output belum divalidasi. |
| VDSR Super Resolution | `vdsr_256_fp16.tflite` | Alternatif backend SR, bukan fitur atau tombol SR baru. |
| QuickSRNet | `quicksrnet_small.tflite` | Aset tersedia; belum terhubung. Alternatif backend SR, bukan tombol SR terpisah. |
| MFDNet | `mfdnet_float16.tflite` | Fungsi dan tensor belum dikonfirmasi; jangan aktifkan atau beri klaim kemampuan. |

## Kebijakan agar tidak duplikat

- Scene Detection menggunakan maksimal satu classifier. EfficientNet sudah ada; MobileNet yang diunggah tidak ditambahkan karena menjalankan kategori tugas yang sama. Label MobileNet tidak boleh dipakai untuk EfficientNet tanpa validasi kelas.
- File `efficientnet_lite0_uint8.tflite` dan `selfie_segmenter.tflite` dari unggahan terakhir identik byte-per-byte dengan file di proyek, sehingga tidak disalin ulang.
- Bokeh Portrait menggunakan satu jalur pemrosesan dalam satu sesi: MiDaS DepthBokeh bila aktif dan tersedia; CameraX BOKEH hanya sebagai fallback.
- Segmentation, depth estimation, object tracking, classification, deblur, dan super-resolution adalah tugas berbeda. Jangan membuat beberapa tombol dengan nama berbeda untuk satu nilai pengaturan atau satu pipeline yang sama.
- Setiap model baru harus melalui validasi input/output tensor, tipe data, quantization, normalisasi, channel order, label map, postprocessing, performa, dan fallback sebelum diaktifkan.

Lihat `MODEL_DUPLICATION_AUDIT_2026-12-29.md` untuk hasil hash, daftar unggahan, dan batasan build/pengujian.

# Perubahan: Motion Deblur + AI Super Resolution (tahap 1)

## Ditambahkan
- app/src/main/assets/models/motion_deblur_small_256.tflite (dari small_1_256.tflite)
- app/src/main/assets/models/sr_abpn_x2_quant.tflite (dari abpn_x2_quant.tflite)
- processing/TfliteModelLoader.kt: memuat model dari assets ke ByteBuffer langsung.
- processing/MotionDeblur.kt: tile sesuai ukuran input model, baca dtype FLOAT32/UINT8 saat runtime, fallback null.
- processing/SuperResolution.kt: model UINT8 quantized, baca scale/zero-point saat runtime, batas output 24 MP, fallback null.
- CameraSettings: motionDeblurEnabled, superResolutionEnabled (default false).
- ImageProcessor: tahap deblur sebelum bokeh/LUT, tahap super resolution di akhir.
- AppModule: menyediakan kedua engine dengan context aplikasi.

## Belum dikerjakan
- Persistensi toggle (DataStore) dan UI toggle di pengaturan.
- Hapus AI Bokeh (DepthBokeh, CameraXSetup, SettingsPanel, dll.).
- Panel alat bawah, mode kaca, Calymorphism, optimasi LUT.
- Natural Skin Engine, Image Alignment, Texture Preservation, Final Image Optimization.
- Belum dikompilasi; belum diuji pada perangkat. Asumsi normalisasi (0..1) dan urutan kanal RGB perlu dicek terhadap dokumentasi model.

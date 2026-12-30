# FGCAM - Optimasi LUT dan Floating UI

Perubahan pada paket ini:
- LUT preview dikonversi langsung dari YUV ke RGB; jalur kompresi JPEG per frame dihapus.
- Preview LUT tetap dibatasi sekitar 10 pembaruan/detik untuk mengurangi beban CPU.
- LUT CPU tidak lagi membuat banyak FloatArray untuk setiap piksel; ini mengurangi alokasi dan garbage collection.
- Worker LUT dibatasi maksimal 4 thread agar tidak menghabiskan seluruh CPU perangkat.
- Elevasi/shadow komponen glass ditingkatkan agar kontrol lebih terasa floating/3D.
- Tombol shutter diberi elevasi tambahan.

Catatan:
- Preview LUT adalah lapisan pratinjau resolusi analisis (640x480, lalu setengah ukuran), bukan filter yang mengubah file foto/video hasil rekaman.
- Kejernihan foto/video hasil simpan tetap menggunakan pipeline ImageProcessor dan kontrol sharpening/clarity yang sudah ada di proyek. Nilai terlalu tinggi dapat menimbulkan halo/noise.
- Perubahan belum dapat dianggap berhasil diuji di perangkat fisik sampai proyek berhasil dibangun dan dicoba di OPPO A7.

- Default awal pemrosesan foto dinaikkan secara moderat: sharpening 52%, camera sharpness 62%, clarity 12%. Preferensi yang sudah tersimpan di perangkat tidak ditimpa.

## Perbaikan preview LUT patah-patah (24 Des 2026)
- Preview LUT kamera dibatasi maksimum 4 update/detik dengan interval berbasis waktu (250 ms), bukan hitungan frame, sehingga stabil saat FPS kamera berubah.
- Tetap memakai ImageAnalysis `STRATEGY_KEEP_ONLY_LATEST` dan atomic in-flight guard: tidak ada antrean frame LUT.
- Pemrosesan preview diarahkan ke tier LOW_RAM dan resolusi sampling rendah; kualitas penuh LUT tetap diterapkan pada pipeline foto tersimpan.
- Tujuan: mengurangi beban CPU, alokasi bitmap, dan recomposition UI saat LUT aktif tanpa menonaktifkan LUT foto.
- Validasi perangkat nyata tetap diperlukan untuk mengukur frame pacing, suhu, dan konsumsi memori.

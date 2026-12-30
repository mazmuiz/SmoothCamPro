# FGCAM_CEPAT — Stability & Photo Quality Polish

Perbaikan yang diterapkan pada salinan proyek ini:
1. **Keamanan Pipeline & Stabilitas (`ImageProcessor.kt`)**: Penanganan error terisolasi agar kegagalan pada salah satu tahap pemrosesan tidak menggagalkan penyimpanan hasil foto.
2. **Manajemen Memori & Ketajaman (`AdaptiveSharpening.kt`)**: Pembersihan bitmap skala menengah (`try/finally`) yang lebih aman pada perangkat ber-RAM terbatas serta pengurangan risiko halo berlebih.
3. **Kualitas Output Foto (`PhotoCaptureManager.kt`)**: Peningkatan kualitas kompresi JPEG menjadi 96 untuk mempertahankan detail halus tanpa membebani alur penyimpanan.

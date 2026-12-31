# Zoom Hold-to-Reveal

- Dial lengkung diganti tombol preset graphite/silver (hanya preset yang didukung kamera aktif).
- Tap: preset (memakai ZOOM MS dan KURVA). Tahan / geser: panel zoom. Lepas: tertutup. Pinch tetap ada.
- Batas zoom dibaca dari ZoomState CameraX (maksimum aplikasi tetap 10x).
- Perbaikan: minimum tidak lagi dipaksa 1x, faktor walking stabilization tidak dobel,
  pinch memakai nilai terbaru, zoom diterapkan ulang saat kamera OPEN.
- Status: BELUM dikompilasi dan BELUM diuji di perangkat.

## Uji di perangkat
1. Tap 1x/2x; tahan lalu geser; lepas.
2. Pinch, lalu tahan: angka harus melanjutkan nilai terakhir.
3. Ganti FOTO/VIDEO/POTRET/NIGHT, kamera depan, dan kembali dari background.
4. Zoom saat merekam, dan shutter saat jari lain menahan zoom.

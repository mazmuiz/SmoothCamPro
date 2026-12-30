# GEOCAM — Audit fitur dan perbaikan (2026-12-30)

## Sudah diperbaiki di paket ini

1. **Izinkan semua** (`PermissionScreen.kt`)
   Tombol baru "IZINKAN SEMUA" meminta semua izin yang belum diberikan dalam satu permintaan.
   Penanda "ditolak permanen" sekarang dihitung dari izin yang sebenarnya ditolak, bukan dari nama langkah.

2. **Analisis perangkat → progress bar sinematik** (`DeviceScanScreen.kt`)
   Visual lingkaran scanner diganti dengan persentase besar, batang gradien, titik cahaya di ujung progres,
   dan sapuan cahaya yang bergerak selama pemindaian. Logika pemindaian kamera tidak diubah.

3. **Durasi Foto LIVE tidak bisa diubah** (bug nyata)
   - `setLiveSeconds` selalu menulis konstanta 5 detik dan mengabaikan nilai yang dipilih.
   - Nilai tersimpan di DataStore tidak pernah dibaca saat aplikasi dibuka (selalu konstanta).
   - Controller memakai konstanta, bukan setting.
   Sekarang pilihan 3 / 6 / 10 detik muncul di Pengaturan saat "Foto Live" aktif, disimpan, dan dipakai controller.
   Default berubah dari 5 ke 3 detik.

## Belum diverifikasi / perlu dicek di perangkat

- **Splash pada Foto LIVE**: slider SPLASH ada di panel alat untuk semua mode, tetapi belum dipastikan
  apakah animasi kilatan (`CameraScreen.kt`, overlay putih) ikut berjalan pada capture LIVE.
- **Pencahayaan (CAHAYA / EV)**: kontrol ada di `ProModeOverlay` dan bagian "Fokus dan cahaya" di Pengaturan.
  Belum dicek apakah nilainya benar-benar diterapkan ke sesi kamera pada perangkat.
- **Zoom 0,5x**: `ZoomControl` menampilkan 0,5x tanpa memastikan lensa ultra-wide ada. Lihat ENGINEERING_HANDOFF.md poin 1.

## Dari ENGINEERING_HANDOFF.md yang masih terbuka

1. Zoom sesuai lensa fisik (Camera2 focal length) — belum.
2. LUT preview berbasis GPU (`SurfaceProcessor`/AGSL) — masih ImageAnalysis + Bitmap.
3. EIS/OIS hanya diminta, belum divalidasi per kamera.
4. LUT bake-in ke JPEG/MP4 dan metadata XMP — belum.
5. Mode white balance (Auto/Daylight/Cloudy/Tungsten/Kelvin) — belum ada model-nya.
6. Penyelesaian tab Pengaturan dan tombol Reset Settings — belum.
7. Efek ripple shutter — belum.
8. 4K hanya jika QualitySelector mendukung — belum diperiksa.
9. Build CI tidak disertakan; Gradle Wrapper tidak ada.

## Catatan Liquid Glass gaya iOS 13

Perubahan visual menyeluruh belum dikerjakan dalam paket ini. Modifier `liquidGlass` saat ini hanya gradien,
rim, dan bayangan — bukan blur backdrop sungguhan. Untuk tampilan iOS 13 yang lengkap perlu redesign
di setiap layar (kamera, pengaturan, galeri, splash). Itu pekerjaan besar yang sebaiknya dikerjakan bertahap
setelah build pertama berhasil.

## Status build

Paket ini **belum di-compile**. Lingkungan ini tidak memiliki Gradle maupun Android SDK. Pemeriksaan yang
dilakukan hanya keseimbangan kurung pada file yang diubah. Jalankan `./gradlew :app:assembleDebug` sebelum dipakai.

## Putaran lanjutan (status terbaru)

- **Reset Settings: selesai.** Tombol reset di header panel Pengaturan mengembalikan semua pengaturan
  kamera ke default (`CameraSettingsDataStore.resetToDefaults`). Preset (Room) tidak ikut terhapus.
  Reset langsung tanpa konfirmasi.
- **Splash pada Foto LIVE: terverifikasi dari kode.** Kilatan splash dipicu saat `liveEnabled` atau mode FOTO.
  Belum diuji secara visual di perangkat.
- **Pencahayaan (EV): terverifikasi dari kode.** Nilai EV diterapkan lewat `setExposureCompensationIndex`
  saat kamera dibuka dan saat pengaturan berubah. Belum diuji di perangkat.

## Masih belum dikerjakan (perlu pengujian perangkat atau pekerjaan besar)

- Redesign Liquid Glass gaya iOS 13 penuh di semua layar.
- Zoom sesuai lensa fisik (Camera2 focal length); 0,5x masih tampil tanpa cek lensa ultra-wide.
- LUT preview berbasis GPU (`SurfaceProcessor`/AGSL).
- Validasi EIS/OIS per kamera.
- Bake-in LUT ke JPEG/MP4 dan metadata XMP.
- Mode white balance (Auto/Daylight/Cloudy/Tungsten/Kelvin).
- Efek ripple shutter.
- Dukungan 4K hanya jika QualitySelector mendukung.

Semua perubahan belum dikompilasi. Jalankan `./gradlew :app:assembleDebug` dulu.

## Putaran terakhir (ditambahkan)

- **White balance (mode PRO, foto): dipasang.** Kelvin dipetakan ke mode AWB Camera2 yang didukung perangkat
  (Tungsten ≤3800K, Auto ≤5200K, Daylight ≤6800K, Cloudy di atasnya). Ini pemetaan kasar, bukan suhu warna presisi.
  Hanya berlaku untuk foto, belum untuk preview.
- **Zoom sesuai lensa: dipasang.** Preset 0,5x / 1x / 2x / 3x / 5x hanya tampil bila rentang zoom kamera aktif
  mendukungnya (dicek ulang tiap 0,7 detik karena kamera baru terikat setelah layar tampil).
- **Ripple shutter: dipasang.** Lingkaran cahaya memancar dari bawah tengah saat shutter ditekan.
  Belum terikat ke selesainya penyimpanan foto, hanya ke tekanan tombol.
- **4K: sudah ada fallback.** `QualitySelector` memakai `FallbackStrategy` sehingga turun ke kualitas yang didukung.
- **EIS/OIS: sudah divalidasi** lewat `CameraCharacteristics` sebelum diminta.

## Masih belum dikerjakan

- Pipeline LUT berbasis GPU (`SurfaceProcessor`/AGSL).
- Bake-in LUT ke JPEG/MP4 dan metadata XMP.
- Redesign Liquid Glass gaya iOS 13 penuh di semua layar.

## Tahap 1: metadata XMP untuk foto JPEG (selesai, belum diuji)

- `util/JpegXmp.kt` baru: membangun paket XMP namespace `fgcam` dan menyisipkan segmen APP1 tepat setelah SOI.
- `PhotoCaptureManager.kt`: `writeXmpMetadata` dipanggil setelah `writeLutMetadata` di kedua jalur simpan foto.
- Field XMP: `Pipeline`, `Mode`, `Zoom`, `LutAktif`, `LutNama`, `LutIntensitas`, `BingkaiKaca`.
- XMP ditulis untuk semua foto, bukan hanya saat LUT aktif. EXIF yang sudah ada tidak diubah.
- Cara cek: buka foto hasil di aplikasi galeri atau pakai `exiftool -xmp:all foto.jpg` dan pastikan field `fgcam:` muncul.

## Tahap berikutnya

- Tahap 2: pipeline LUT GPU untuk preview (`SurfaceProcessor`).
- Tahap 3: bake-in LUT ke MP4 lewat Media3 effect.
- Tahap 4: redesign Liquid Glass per layar.

## Tahap 2: pipeline LUT GPU untuk preview (ditulis, BELUM diuji)

- `camera/GpuLutSurfaceProcessor.kt` baru: implementasi `SurfaceProcessor` CameraX (1.3+) dengan OpenGL ES 3.0.
  Frame kamera (texture OES) diberi LUT 3D di shader, lalu digambar ke surface preview.
- Dipasang di `CameraController`: CameraEffect `PREVIEW` hanya di mode **non-video** saat LUT aktif.
  Mode video tetap memakai `HybridVideoEffect` (Media3) yang sudah ada, karena keduanya sama-sama menargetkan preview.
- Saat pipeline GPU aktif, monitor LUT berbasis CPU dimatikan agar tidak tergrading dua kali.
- Intensitas LUT berubah langsung tanpa rebind. Ganti LUT juga langsung diunggah ke GPU.
- Fallback: bila GL gagal, `gpuPreviewDisabled` diset dan jalur CPU dipakai pada bind berikutnya.

### Risiko yang harus dicek saat uji
- Layar preview hitam atau beku saat LUT aktif di mode Foto/Potret/Live/Night: kirim log `Pipeline LUT GPU gagal`.
  Kalau terjadi, matikan LUT lalu hidupkan lagi, atau restart aplikasi.
- Warna preview harus mirip dengan foto hasil. Kalau beda jauh, periksa urutan data LUT (`r` tercepat, lalu `g`, lalu `b`).
- Mode kamera depan (mirror) perlu dicek.
- Belum diuji: signature `CameraEffect` dan EGL di perangkat OPPO CPH1901 (Android 8.1).
- Domain min/max LUT diabaikan (diasumsikan 0..1), sama seperti LutApplier.

## Tahap berikutnya

- Tahap 3: bake-in LUT ke MP4 (video) lewat Media3 effect yang sudah ada.
- Tahap 4: redesign Liquid Glass per layar.

## Tahap 3: bake-in LUT ke MP4 (ditulis, BELUM diuji)

- Mode video sekarang memakai `GpuLutSurfaceProcessor` (Tahap 2) dengan target `PREVIEW | VIDEO_CAPTURE`.
  LUT ikut terekam ke MP4 karena diterapkan di surface encoder, bukan hanya preview.
- Grading dasar Hybrid (kontras dan keseimbangan merah/biru) yang dulu di Media3 dipindah ke shader,
  hanya untuk mode video. Nilainya sama dengan `HybridVideoEffect` (kontras 0,025 / 0,018 / 0,012 tergantung tier).
- Jika pipeline GPU gagal saat bind video, `HybridVideoEffect` (Media3) dipakai sebagai cadangan.
- Tidak memakai API Media3 LUT karena versi artefak `media3-effect:1.0.0-alpha04` belum bisa diverifikasi.

### Risiko yang harus dicek saat uji
- Video merekam dengan LUT: buka MP4, bandingkan warna dengan preview. Harus mirip.
- Video tanpa LUT: warna dasar Hybrid tetap ada (kontras halus, bukan netral).
- Ganti LUT saat merekam tidak diterapkan ke video yang sedang berjalan. Perlu rekam ulang.
- Rekaman sangat panjang (lebih dari 10 menit) dan perangkat panas: pantau thermal dan frame drop.
- Perubahan LUT saat preview video mungkin tidak langsung terasa jika tidak ada analysis use case. Ganti mode lalu kembali untuk memastikan.

## Tahap berikutnya

- Tahap 4: redesign Liquid Glass per layar, mulai dari layar kamera.

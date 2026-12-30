# X.PHOTON — Stage 5: Long Exposure

## Implementasi source
- Kontrol shutter PRO diperluas hingga 30 detik secara konfigurasi.
- Batas slider aktual mengikuti `SENSOR_INFO_EXPOSURE_TIME_RANGE` dan `SENSOR_INFO_MAX_FRAME_DURATION` kamera aktif.
- Still capture CameraX menerima request Camera2 manual: `CONTROL_AE_MODE_OFF`, `SENSOR_SENSITIVITY`, `SENSOR_EXPOSURE_TIME`, dan `SENSOR_FRAME_DURATION`.
- Preview PRO dibatasi ke 33 ms supaya preview tetap responsif saat still exposure panjang dipilih.
- Nilai exposure dan frame duration dijaga dalam rentang metadata sensor; fallback konservatif digunakan jika metadata exposure tidak tersedia.
- Flash dimatikan pada request manual long exposure.
- Nilai shutter tetap memakai key DataStore `PRO_SHUTTER_NS` yang sudah ada. Perubahan ISO/shutter/focus memicu rebind agar request still-capture terbaru benar-benar diterapkan.

## Batasan dan validasi
- Long exposure tersedia melalui shutter di mode PRO, bukan sebagai mode video.
- Maksimum aktual bergantung pada kamera aktif; tidak semua perangkat mencapai 30 detik.
- Camera HAL/vendor dapat mengabaikan atau menolak request manual tertentu.
- Tidak ada klaim build APK atau pengujian perangkat pada tahap ini; perlu build Gradle dan uji kamera fisik.
- Gunakan tripod atau permukaan stabil untuk mengurangi blur akibat gerakan perangkat.

## Catatan kelanjutan
- Stage 4 Focus Bracketing/Focus Stacking sebelumnya baru berupa rancangan, belum terintegrasi dalam source ZIP yang tersedia. Fitur tersebut tetap masuk daftar pekerjaan terpisah.

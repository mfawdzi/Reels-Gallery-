# Galeri Reels (Android)

Pemutar video galeri bergaya Reels/Shorts. Membaca semua video di galeri otomatis,
geser ke atas/bawah untuk pindah, pindah sendiri saat video selesai.

## Memakai
1. Pasang APK, buka aplikasi, ketuk "Izinkan akses video" (cukup sekali).
2. Video galeri langsung tampil. Geser ke atas untuk video berikutnya.
3. Ketuk layar untuk menampilkan tombol jeda dan garis maju/mundur.
4. Selesai video terakhir, kembali ke video pertama.
5. Video yang tidak bisa diputar dilewati dengan pesan berisi kode error.

Di Android 14+, pilih "Izinkan semua" agar seluruh galeri terbaca.

## Membuat APK
**Cara A, tanpa Android Studio (lewat GitHub):**
1. Buat akun dan repositori baru di github.com (cabang `main`).
2. Unggah semua isi folder ini, termasuk folder `.github`.
3. Buka tab Actions > "Build APK" > Run workflow. Tunggu sekitar 5 menit.
4. Buka hasil run, unduh artifact `GaleriReels-apk`, ekstrak, dapat `app-debug.apk`.

**Cara B (Android Studio di PC):** Open folder ini > Build > Build APK(s).

## Memasang di HP
Salin `app-debug.apk` ke HP, ketuk, izinkan "Pasang dari sumber ini" jika diminta.

## Keamanan dan privasi
Tidak ada izin internet, tidak ada kunci/password di kode, video tidak keluar dari HP,
`allowBackup=false`. Aplikasi hanya membaca (tidak mengubah atau menghapus) video.

## Struktur kode
Semua logika ada di `app/src/main/java/id/galerireels/MainActivity.kt`:
`VideoAdapter` (halaman), `queryVideos` (baca galeri), `playIndex`/`goNext` (putar & pindah otomatis).

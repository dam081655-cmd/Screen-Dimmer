# Screen Dimmer

Aplikasi Android untuk meredupkan dan menerangkan layar, ditulis dengan Rust (UI pakai egui, fitur Android lewat JNI). Tidak butuh root, ADB, atau Shizuku.

> Status: versi awal. Kode belum pernah di-compile atau dites di HP.

## Fitur

| Fitur | Keterangan |
|---|---|
| Slider kecerahan | 10% sampai 100%. Makin kecil, makin gelap |
| Preset | Malam (25%), Baca (50%), Terang (100%) |
| Terang maksimal | Di 100%, aplikasi meminta kecerahan penuh selama Screen Dimmer aktif |
| Filter hangat | Lapisan oranye tipis untuk malam hari |
| Timer | Mati, 15, 30, atau 60 menit |
| Tema | Gelap (ikon bulan) dan terang (ikon matahari) |
| Tutorial | 4 langkah, lanjut setelah kamu mencoba tombol yang disorot |
| Notifikasi | Pesan di dalam aplikasi, plus notifikasi status bar saat dinyalakan |

## Cara kerja

Aplikasi menempelkan lapisan hitam transparan di atas layar. Lapisan ini tidak bisa disentuh, jadi HP tetap bisa dipakai seperti biasa. Kegelapan dibatasi 80% supaya layar tetap terlihat.

## Kebutuhan

- Android 8.0 (API 26) ke atas
- Prosesor 64-bit (arm64)
- Akun GitHub dan Spck Editor

## Struktur folder

```
.
├── Cargo.toml                  konfigurasi dan izin aplikasi
├── README.md
├── .github/workflows/build.yml build otomatis
├── build.gradle                konfigurasi plugin Gradle
├── settings.gradle
├── app/
│   ├── build.gradle
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/screendimmer/
│       │   ├── MainActivity.kt
│       │   └── DimService.kt
│       └── res/drawable/ic_launcher.png
└── src/
    ├── lib.rs                  tampilan dan tutorial
    └── system.rs               overlay, izin, notifikasi, timer
```

## Build lewat GitHub

1. Buat repository baru di GitHub.
2. Susun file sesuai struktur di atas (bisa lewat Spck Editor).
3. Pastikan `ic_launcher.png` adalah logo bulan sabit.
4. Commit lalu push.
5. Buka tab **Actions**, tunggu sampai centang hijau.
6. Buka **Releases** di halaman repo, lalu unduh `ScreenDimmer.apk`.

## Pasang di HP

1. Buka `ScreenDimmer.apk`.
2. Izinkan "Instal aplikasi tidak dikenal" kalau diminta.
3. Ini APK debug, untuk dipakai sendiri, bukan untuk Play Store.

## Cara pakai

1. Buka aplikasi, izinkan notifikasi (boleh ditolak).
2. Ikuti tutorial, atau ketuk **Lewati tutorial**. Tombol **?** mengulangnya.
3. Atur slider atau pilih preset.
4. Ketuk **Nyalakan**. Pertama kali, aktifkan izin **Tampil di atas aplikasi lain**, kembali, lalu ketuk **Nyalakan** lagi.
5. Ketuk **Matikan** untuk berhenti.

## Izin

- **SYSTEM_ALERT_WINDOW**: menampilkan lapisan peredup.
- **POST_NOTIFICATIONS**: menampilkan notifikasi.

Aplikasi ini tidak meminta izin internet.

## Keterbatasan

- Tanpa service latar belakang: sistem bisa mematikan aplikasi, sehingga peredup dan timer ikut berhenti.
- Menutup aplikasi dari daftar recent mematikan peredup.
- Pengaturan dan tema tidak disimpan setelah aplikasi ditutup.
- Notifikasi status bar tidak bisa dipakai untuk mematikan.
- Tidak bisa melebihi kecerahan maksimal layar.

## Kalau ada masalah

| Masalah | Solusi |
|---|---|
| Build merah | Buka log di Actions, salin baris `error` pertama |
| Tombol Nyalakan tidak berefek | Cek izin "Tampil di atas aplikasi lain" |
| Peredup mati sendiri | Matikan penghemat baterai untuk aplikasi ini |
| Layar terlalu gelap | Tutup aplikasi dari recent, atau restart HP |
| Gagal instal | Cek HP-mu arm64 dan Android 8 ke atas |

## Soal layar bergaris

Aplikasi ini hanya mengakali garis yang muncul saat kecerahan diturunkan, bukan memperbaikinya. Kalau garisnya juga muncul di kecerahan tinggi atau makin parah, bawa HP ke tempat servis.

## Hapus aplikasi

Matikan peredup, lalu uninstall seperti aplikasi biasa.

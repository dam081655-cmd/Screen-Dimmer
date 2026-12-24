# Screen Dimmer

Aplikasi Android untuk meredupkan layar lewat lapisan transparan, ditulis dengan Kotlin. Tanpa root, tanpa iklan, tanpa izin internet.

## Daftar isi
[Fitur](#fitur) · [Kebutuhan](#kebutuhan) · [Instalasi](#instalasi) · [Cara pakai](#cara-pakai) · [Izin dan privasi](#izin-dan-privasi) · [Build](#build) · [Struktur](#struktur) · [Keterbatasan](#keterbatasan) · [Masalah umum](#masalah-umum) · [Lisensi](#lisensi)

## Fitur

| Fitur | Keterangan |
|---|---|
| Slider | 10% sampai 100%, makin kecil makin gelap |
| Preset | Malam 25%, Baca 50%, Terang 100% |
| Terang maksimal | Di 100%, meminta kecerahan layar penuh |
| Filter hangat | Lapisan oranye untuk malam hari |
| Timer | Mati, 15, 30, atau 60 menit |
| Layar penuh | Ikut meredupkan status bar dan navigasi |
| Tema | Gelap dan terang |
| Tutorial | 4 langkah dengan sorotan tombol |
| Notifikasi | Ketuk untuk mematikan, atau jeda 8 detik untuk screenshot |

Tampilan selalu landscape dan fullscreen. Pengaturan tersimpan otomatis.

## Kebutuhan
- Android 8.0 (API 26) atau lebih baru

## Instalasi
1. Unduh `ScreenDimmer.apk` dari halaman **Releases**.
2. Buka file, lalu izinkan instal aplikasi tidak dikenal.
3. Kalau muncul peringatan, baca bagian [Masalah umum](#masalah-umum).

## Cara pakai
1. Atur slider atau pilih preset.
2. Ketuk **Nyalakan**. Pertama kali, aktifkan **Screen Dimmer layar penuh** di Aksesibilitas, kembali, lalu ketuk **Nyalakan** lagi.
3. Tidak mau pakai Aksesibilitas? **Tahan** tombol Nyalakan untuk mode biasa (status bar tetap terang).
4. Ketuk **Matikan** atau notifikasi untuk berhenti.

Tombol **?** mengulang tutorial. Ketuk kotak tutorial untuk melewatinya.

## Izin dan privasi

| Izin | Kegunaan |
|---|---|
| Tampil di atas aplikasi lain | Lapisan peredup pada mode biasa |
| Aksesibilitas | Menutupi status bar dan navigasi |
| Layanan latar depan | Menjaga peredup tetap aktif |
| Notifikasi | Tombol matikan dan jeda |

Layanan aksesibilitas tidak membaca isi layar (`canRetrieveWindowContent="false"`). Aplikasi tidak mengumpulkan atau mengirim data.

## Build
Build berjalan otomatis lewat GitHub Actions setiap push.

1. Buka **Settings → Secrets and variables → Actions**.
2. Tambahkan `KEYSTORE_BASE64` (keystore PKCS12 dalam base64, alias `screendimmer`) dan `KEYSTORE_PASSWORD`.
3. Push, tunggu centang hijau, ambil APK di **Releases**.

Jangan pernah commit file keystore atau password.

## Struktur

```
.
├── settings.gradle
├── README.md
├── LICENSE
├── .github/workflows/build.yml
└── app/
    ├── build.gradle
    └── src/main/
        ├── AndroidManifest.xml
        ├── java/com/screendimmer/
        │   ├── MainActivity.kt   tampilan dan tutorial
        │   ├── Icon.kt           ikon buatan kode
        │   ├── DimService.kt     peredup, timer, notifikasi
        │   └── DimAccess.kt      layanan aksesibilitas
        └── res/
            ├── drawable/ic_launcher.png
            └── xml/access.xml
```

## Keterbatasan
- Lapisan peredup ikut terekam di screenshot. Gunakan tombol jeda.
- Kegelapan dibatasi 80% agar layar tetap terlihat.
- Tidak bisa melebihi kecerahan maksimal layar.
- Mengubah pengaturan saat aktif akan mengulang hitungan timer.
- Setelah HP restart, nyalakan lagi secara manual.

## Masalah umum

| Masalah | Solusi |
|---|---|
| Peringatan Play Protect | Pilih **Detail lainnya** lalu **Tetap instal** jika APK dari repo ini |
| Developer belum terverifikasi | Gunakan alur lanjutan Android di Opsi developer (ada masa tunggu) |
| Aksesibilitas abu-abu | Info aplikasi → ⋮ → **Izinkan setelan terbatas** |
| Status bar masih terang | Pastikan status aplikasi **Layar penuh aktif** |
| Peredup mati sendiri | Matikan penghemat baterai untuk aplikasi ini |

Screen Dimmer tidak memperbaiki kerusakan layar. Kalau garis di layar makin parah, periksakan ke tempat servis.

## Lisensi
[MIT](LICENSE) © 2026 dam081655-cmd

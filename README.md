# IDM Downloader

Aplikasi Android **pengelola unduhan** berbasis Kotlin yang terinspirasi Internet Download Manager (IDM). Mendukung unduhan paralel multi-segment, resume, antrean prioritas, notifikasi progres, dan penangkapan tautan dari browser.

> Status: **build terverifikasi** di Android Studio maupun langsung di **Termux (ARM64)**.

---

## Fitur utama

| Fitur | Keterangan |
| --- | --- |
| Multi-segment | Membagi file menjadi 1–16 segmen via HTTP `Range`, ditulis paralel ke satu file `.part` |
| Resume | Progres tiap segmen disimpan di Room DB; lanjut setelah jeda, restart aplikasi, atau reboot |
| Antrean & prioritas | Prioritas 1–10, batas unduhan bersamaan 1–5, otomatis mengambil antrean berikutnya |
| Kontrol penuh | Jeda, lanjutkan, batalkan, coba lagi, hapus, buka file hasil unduhan |
| Notifikasi | Progres + tombol Jeda/Lanjutkan/Batalkan langsung dari notifikasi, foreground service |
| Tangkap tautan | Menu *Share* browser (`ACTION_SEND`) atau membuka URL http/https (`ACTION_VIEW`) |
| Statistik | Kecepatan real-time, ukuran file, status, pesan error, waktu selesai |
| Pengaturan | Jumlah segmen, konkurensi, unduh hanya via Wi-Fi |
| Penyimpanan | Folder khusus aplikasi (tanpa izin storage) + FileProvider untuk membuka file |

---

## Dokumentasi

- [Arsitektur & alur unduhan](docs/ARCHITECTURE.md)
- [Panduan build](docs/BUILD.md) — Android Studio dan Termux
- [Panduan pengguna](docs/USER_GUIDE.md)
- [Troubleshooting](docs/TROUBLESHOOTING.md)
- [Roadmap](docs/ROADMAP.md)

---

## Build cepat

### Android Studio

Buka folder proyek, *Sync Now*, lalu **Run**. Atau:

```bash
./gradlew assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

Versi: JDK 17, AGP 8.6.1, Kotlin 2.0.21, Gradle 8.9, compileSdk 35.

### Termux (ARM64)

Tool native Android SDK berbasis x86_64 dijalankan lewat `qemu-user-x86-64`:

```bash
cd ~/IDMDownloader
./build-termux.sh
# app/build/outputs/apk/debug/app-debug.apk
```

Detail lengkap ada di [docs/BUILD.md](docs/BUILD.md).

---

## Struktur proyek

```
IDMDownloader/
├── app/src/main/
│   ├── java/com/idm/app/
│   │   ├── data/          # Room entity, DAO, database, pengaturan
│   │   ├── download/      # Mesin unduh, antrean, notifikasi
│   │   ├── service/       # Foreground service + network callback
│   │   ├── receiver/      # Aksi notifikasi & boot receiver
│   │   ├── ui/            # MainActivity, ViewModel, layar Compose
│   │   └── util/          # URL, file, jaringan, kecepatan, FileProvider
│   └── res/               # Manifest, tema, string, ikon, file_paths.xml
├── docs/                  # Dokumentasi
├── build-termux.sh        # Skrip build khusus Termux
└── README.md
```

---

## Cara pakai singkat

1. Tekan tombol **+** dan masukkan URL, atau bagikan tautan dari browser ke aplikasi ini.
2. Atur prioritas, lalu tekan **Mulai**.
3. Gunakan tombol **Jeda / Lanjutkan / Batalkan / Hapus / Buka** pada kartu unduhan.
4. Pengaturan (segmen, konkurensi, Wi-Fi only) ada di ikon roda gigi.

File selesai otomatis disimpan di folder publik `Download/IDMDownloader/` dan bisa diakses aplikasi lain/file manager.

---

## Batasan

- Unduhan berjalan memakai file sementara di folder khusus aplikasi (agar multi-segmen/resume aman), lalu disalin ke `Download/IDMDownloader` saat selesai. Android 10+ memakai MediaStore tanpa izin storage; Android 9 ke bawah meminta izin penyimpanan.
- Unduhan lama yang belum berada di folder publik bisa dipindahkan lewat tombol **Pindahkan ke folder publik** (ikon bagikan) pada kartu unduhan selesai.
- Server tanpa dukungan HTTP Range otomatis memakai 1 segmen. Jika server mengabaikan header `Range`, set **Segmen = 1**.
- Penangkapan tautan browser di Android memakai intent *Share* / *VIEW* (bukan extension browser seperti IDM desktop).
- Progres tersimpan setiap ~1 detik atau 512 KB, sehingga jeda mendadak dapat kehilangan progres < 1 detik terakhir.

---

## Lisensi

Belum ditentukan. Silakan tambahkan lisensi sesuai kebutuhan proyek Anda.

# Troubleshooting

## Build

### `AAPT: error: unexpected element <type> found in <intent-filter>`
Sudah diperbaiki di manifest: gunakan `<data android:mimeType="text/plain" />`, bukan elemen `<type>`.

### `No native library found for os.name=Linux, os.arch=aarch64`
Room memakai `sqlite-jdbc` lama. Pastikan `app/build.gradle.kts` sudah:
- mengecualikan `sqlite-jdbc` dari `room-compiler`, dan
- menambahkan `ksp("org.xerial:sqlite-jdbc:3.49.1.0")`.

Di Termux, `uname -o` harus mengembalikan `Android` (shim di `~/tools/bin/uname`) agar sqlite-jdbc memilih native library `Linux-Android/aarch64`.

### `CANNOT LINK EXECUTABLE qemu-x86_64: ... libc++.so is for EM_X86_64`
Jangan menaruh folder `lib64` berisi binary x86_64 ke `LD_LIBRARY_PATH` saat menjalankan `qemu-x86_64` (qemu sendiri adalah biner aarch64). Salin isi `lib64` ke sysroot (`~/qemu-sysroot/usr/lib/x86_64-linux-gnu/`) dan hapus `LD_LIBRARY_PATH` dari wrapper.

### `exec format error` / `cannot execute binary file`
Tool SDK masih biner x86_64 yang belum dibungkus qemu. Lihat langkah wrapper di [BUILD.md](BUILD.md#4-sysroot-glibc-x86_64-untuk-qemu) dan pastikan `PATH` memuat folder wrapper.

### Gradle gagal mengunduh distribusi (lambat / timeout)
Gunakan mirror Tencent/Huawei, misalnya:
`https://mirrors.cloud.tencent.com/gradle/gradle-8.9-bin.zip`.

### Build gagal di Android Studio setelah build di Termux
Pastikan `gradle.properties` tidak berisi path Termux. Proyek ini sengaja memindahkan override ke `build-termux.sh` agar tetap portabel.

---

## Instalasi

### `pm install` ditolak / `Unable to open file`
Termux tidak dapat memberi system server akses ke file pribadi atau ke storage FUSE. Salin APK ke `/sdcard/Download/` lalu buka lewat:

```bash
am start -a android.intent.action.VIEW \
  -d file:///sdcard/Download/IDMDownloader-debug.apk \
  -t application/vnd.android.package-archive
```

Lalu konfirmasi di UI installer.

### "App not installed" / konflik signature
Hapus versi lama dengan nama package `com.idm.app` yang ditandatangani kunci berbeda, lalu instal ulang.

---

## Aplikasi

### Tidak ada notifikasi
Android 13+ memerlukan izin `POST_NOTIFICATIONS`. Buka **Settings → Apps → IDM Downloader → Notifications** dan aktifkan.

### Unduhan gagal: "Server tidak mendukung HTTP Range"
Set **Pengaturan → Segmen per unduhan = 1**, lalu tekan **Coba lagi**.

### Unduhan lambat
Tambah segmen menjadi 8 atau 16, kurangi jumlah unduhan bersamaan, atau matikan mode Wi-Fi only jika tidak perlu.

### Progres berkurang setelah jeda mendadak
Progres disimpan setiap ~1 detik atau 512 KB. Matikan aplikasi lewat tombol **Jeda** sebelum menutup jika ingin progres presisi.

### File tidak ditemukan di file manager
File selesai ada di folder publik `/sdcard/Download/IDMDownloader/`. Jika masih berupa file `.part` atau unduhan lama belum dipindahkan, file berada di `/Android/data/com.idm.app/files/Download/` (folder kerja aplikasi). Gunakan tombol **Pindahkan ke folder publik** pada kartu unduhan selesai, atau tombol **Buka** di aplikasi.

### Gagal memindahkan ke folder publik
- Pastikan ruang penyimpanan cukup (file disalin sementara, lalu file kerja dihapus).
- Android 9 ke bawah: izinkan akses penyimpanan saat diminta.
- Jika file sudah dihapus manual dari folder publik, hapus entri unduhan lalu unduh ulang.

### Status `RUNNING` setelah reboot
Saat aplikasi dibuka atau perangkat boot, semua status `RUNNING` ditandai `PAUSED` karena job lama sudah mati. Tekan **Lanjutkan** untuk menyambung dari progres tersimpan.

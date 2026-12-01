# Panduan pengguna

## Menambah unduhan

**Cara 1 — Tombol +**

1. Buka aplikasi.
2. Tekan tombol **+** di kanan bawah.
3. Masukkan URL lengkap (`https://...` atau `http://...`; awalan boleh dihilangkan).
4. Isi nama file bila ingin mengganti nama hasil unduhan (opsional).
5. Pilih prioritas **1–5** (semakin besar semakin cepat diambil dari antrean).
6. Tekan **Mulai**.

**Cara 2 — Bagikan dari browser**

1. Di browser, buka halaman/file yang ingin diunduh.
2. Pilih **Share** → **IDM Downloader**.
3. Dialog tambah unduhan akan terbuka dengan URL terisi otomatis.

**Cara 3 — Buka tautan**

Ketuk tautan http/https lalu pilih **IDM Downloader** saat muncul chooser.

---

## Mengelola unduhan

Aplikasi memiliki tiga tab:

| Tab | Isi |
| --- | --- |
| **Aktif** | `QUEUED`, `RUNNING`, `PAUSED`, `FAILED` |
| **Selesai** | `COMPLETED` |
| **Lainnya** | `CANCELLED` |

Tombol pada kartu unduhan:

- **Jeda** (`Pause`) — menghentikan task dan menyimpan progres.
- **Lanjutkan** (`Play`) — memasukkan kembali ke antrean dan melanjutkan dari offset terakhir.
- **Coba lagi** (`Refresh`) — untuk unduhan gagal, memasukkan kembali ke antrean.
- **Batalkan** (`X`) — menghentikan task dan menghapus file sementara `.part`.
- **Hapus** (`Tempat sampah`) — menghapus entri dan file terkait.
- **Buka** — membuka file selesai dengan aplikasi yang sesuai.

Ikon **tempat sampah di header** menghapus semua entri yang sudah selesai/dibatalkan.

---

## Notifikasi

- Notifikasi **ringkasan** menampilkan jumlah unduhan aktif (foreground service).
- Tiap unduhan aktif memiliki notifikasi tersendiri dengan progress bar, kecepatan, dan ukuran.
- Tombol aksi di notifikasi: **Jeda**, **Lanjutkan**, **Batalkan**.
- Di Android 13+, aplikasi meminta izin notifikasi saat pertama dibuka. Jika ditolak, progres tetap terlihat di aplikasi.

---

## Pengaturan

Tekan ikon **roda gigi** di header:

| Pengaturan | Nilai | Efek |
| --- | --- | --- |
| Segmen per unduhan | 1, 2, 4, 8, 16 | Jumlah koneksi paralel. Set `1` jika server tidak mendukung HTTP Range |
| Unduhan bersamaan | 1–5 | Maksimal task aktif sekaligus |
| Unduh hanya via Wi-Fi | On/Off | Menunda antrean saat jaringan meter |

Perubahan segmen berlaku untuk unduhan baru; unduhan lama mempertahankan jumlah segmen saat dibuat.

---

## Lokasi file

File selesai disimpan di folder publik:

```
/sdcard/Download/IDMDownloader/
```

- File selesai: `<nama>.<ekstensi>` (langsung terlihat di file manager/galeri).
- File sedang berjalan: `<nama>.<ekstensi>.part` di folder kerja aplikasi
  (`/Android/data/com.idm.app/files/Download/`) agar multi-segmen dan resume aman.
- Saat selesai, file disalin ke folder publik lalu file sementara dihapus.
- Jika nama sudah ada, aplikasi menambahkan ` (1)`, ` (2)`, dll.
- Nama juga diambil dari header `Content-Disposition` bila tersedia pada unduhan baru.

Pada Android 10+ penyalinan memakai MediaStore sehingga tidak perlu izin storage.
Android 9 ke bawah akan meminta izin penyimpanan saat aplikasi dibuka.

Unduhan lama yang belum ada di folder publik dapat dipindahkan dengan tombol
**Pindahkan ke folder publik** (ikon bagikan) pada kartu unduhan selesai.

---

## Tips

- Untuk file kecil (< ~1 MB), aplikasi otomatis memakai 1 segmen.
- Jika kecepatan rendah, coba naikkan segmen menjadi 8 atau 16 (jika server mendukung).
- Jika unduhan gagal dengan pesan *"Server tidak mendukung HTTP Range"*, ubah pengaturan segmen ke **1** lalu **Coba lagi**.
- Setelah reboot, unduhan yang sedang berjalan menjadi **Dijeda**; tekan **Lanjutkan** untuk menyambung.

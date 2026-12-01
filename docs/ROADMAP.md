# Roadmap

Fitur yang belum diimplementasikan dan mungkin ditambahkan:

## Prioritas tinggi

- [x] Ekspor hasil unduhan ke folder `Download/IDMDownloader` publik via **MediaStore** (tanpa `MANAGE_EXTERNAL_STORAGE`).
- [ ] Notifikasi unduhan selesai yang lebih kaya (judul file + ukuran + opsi buka).
- [ ] Retry otomatis dengan backoff saat gagal karena jaringan.

## Prioritas menengah

- [ ] Penangkapan tautan dari clipboard (pola IDM desktop), selain intent Share/VIEW.
- [ ] Edit URL / ganti nama file sebelum start.
- [ ] Filter & pencarian daftar unduhan.
- [ ] Statistik total unduhan hari ini / total byte terunduh.
- [ ] Validasi checksum (MD5/SHA-256) bila tersedia dari server.

## Prioritas rendah

- [ ] Tema terang/gelap manual (saat ini mengikuti sistem).
- [ ] Dukungan endorse/autentikasi Basic/Bearer per unduhan.
- [ ] Scheduler (unduh pada jam tertentu).
- [ ] Ekspor/impor antrean (backup database).

Kontribusi dan usulan lain dipersilakan melalui issue/PR.

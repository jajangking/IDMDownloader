# Arsitektur

## Gambaran layer

```mermaid
flowchart TB
    UI[MainActivity + Compose UI] --> VM[DownloadViewModel]
    VM --> C[DownloadCoordinator]
    N[Notifikasi / BroadcastReceiver] --> C
    C --> T[DownloadTask]
    C --> DB[(Room Database)]
    T --> DB
    T --> FS[(File .part)]
    T --> HTTP[OkHttp / HTTP Range]
    S[DownloadService] --> C
    S --> N
```

| Komponen | File | Tanggung jawab |
| --- | --- | --- |
| `DownloadEntity` | `data/Entities.kt` | Status, URL, nama/path file, total & progres byte, prioritas, kecepatan, error |
| `SegmentEntity` | `data/Entities.kt` | Offset awal/akhir dan byte selesai per segmen |
| `DownloadDao` | `data/DownloadDao.kt` | Query Room, termasuk `Flow` daftar unduhan |
| `DownloadDatabase` | `data/DownloadDatabase.kt` | Singleton database `idm_downloader.db` |
| `Settings` | `data/Settings.kt` | SharedPreferences + `StateFlow<AppSettings>` |
| `DownloadTask` | `download/DownloadTask.kt` | Probe server, splitting segmen, unduhan paralel, persist progres, rename `.part` |
| `DownloadCoordinator` | `download/DownloadCoordinator.kt` | Antrean, prioritas, konkurensi, aksi pause/resume/cancel/delete |
| `NotificationHelper` | `download/NotificationHelper.kt` | Channel notifikasi, notifikasi progres + tombol aksi |
| `DownloadService` | `service/DownloadService.kt` | Foreground service, update notifikasi, network callback |
| `DownloadActionReceiver` | `receiver/` | Menerima aksi dari notifikasi |
| `BootReceiver` | `receiver/` | Restore status setelah reboot |
| `HomeScreen` | `ui/screens/` | Tab Aktif/Selesai/Lainnya, kartu unduhan, dialog tambah & pengaturan |

---

## Alur satu unduhan

1. **Enqueue** — `DownloadViewModel.add()` → `coordinator.enqueue()`. Entity baru dibuat dengan status `QUEUED`, nama file unik, prioritas, dan jumlah segmen dari pengaturan.
2. **Pump antrean** — `DownloadCoordinator` menjalankan satu loop `pump` yang mengambil unduhan `QUEUED` terurut berdasarkan prioritas (terbesar dulu), lalu waktu pembuatan (terlama dulu). Jumlah task aktif dibatasi `maxConcurrent`.
3. **Probe** — `DownloadTask.probe()` mengirim `GET` dengan header `Range: bytes=0-1`.
   - `206` → server mendukung Range; total byte diambil dari `Content-Range`.
   - `200` → Range diabaikan; total dari `Content-Length`, dipakai 1 segmen.
4. **Buat segmen** — Total dibagi `N` segmen (maksimal 16, minimum 1 segmen per ~512 KB). Baris `SegmentEntity` disimpan ke DB.
5. **Unduh paralel** — Setiap segmen diluncurkan sebagai coroutine `Dispatchers.IO`. Permintaan memakai `Range: bytes=<start+downloaded>-<end>`.
6. **Tulis ke file** — Semua segmen menulis ke satu file `.part` memakai `RandomAccessFile.seek(start + downloaded)` sehingga tidak perlu penggabungan file.
7. **Persist progres** — Setiap ~512 KB atau 1 detik, offset segmen dan total progres ditulis ke DB bersama kecepatan dari `SpeedTracker` (jendela 4 detik).
8. **Selesai** — File `.part` direname ke nama akhir, status `COMPLETED`, `completedAt` dicatat.
9. **Gagal/jeda** — `finally` menyimpan progres terakhir dengan `NonCancellable`; status menjadi `PAUSED` atau `FAILED` beserta pesan error. File `.part` sengaja disimpan untuk resume.

---

## Mekanisme resume

```text
segmen i: start = i * ukuran, downloaded = d (dari DB)
permintaan berikutnya: Range: bytes=(start + d)-end
penulisan: raf.seek(start + d); write(...)
```

Karena offset disimpan per segmen, jeda/restart/reboot tidak mengulang byte yang sudah ditulis. Saat aplikasi dibuka atau perangkat boot, semua status `RUNNING` ditandai `PAUSED` (`pauseInterruptedDownloads()`) karena job coroutine lama sudah mati.

---

## Antrean & prioritas

- `queuedDownloads()` mengembalikan semua entity `QUEUED` diurutkan `priority DESC, created_at ASC`.
- Sebelum task dibuat, coordinator memeriksa `tasks.containsKey(id)` agar entity yang sama tidak diambil dua kali saat status DB belum berubah menjadi `RUNNING`.
- Saat task selesai/dihentikan, callback `onFinished()` me-remap task dan memberi sinyal pada `Channel` antrean agar slot kosong segera diisi.
- Jika `wifiOnly` aktif dan jaringan tidak unmetered, pump berhenti mengambil unduhan baru sampai jaringan tersedia.

---

## Notifikasi

- Satu notifikasi **ringkasan** (foreground service) menampilkan jumlah unduhan aktif.
- Satu notifikasi per unduhan dengan progress bar dan aksi **Jeda**, **Lanjutkan**, **Batalkan**.
- Aksi dikirim sebagai `PendingIntent` broadcast ke `DownloadActionReceiver`, yang memanggil coordinator.
- Notifikasi selesai tetap tampil sampai dihapus/dibatalkan; notifikasi dibatalkan dihapus.

---

## Penyimpanan & keamanan file

- Folder kerja: `context.getExternalFilesDir(DIRECTORY_DOWNLOADS)` → `/Android/data/com.idm.app/files/Download` (tidak butuh izin storage).
- File sementara: `<nama>.part` di folder kerja.
- Folder publik: `Download/IDMDownloader` (`PublicStorage`). Android 10+ memakai `MediaStore.Downloads` dengan `RELATIVE_PATH` + `IS_PENDING`; Android 9 ke bawah menulis langsung dan meminta `WRITE_EXTERNAL_STORAGE`.
- Saat unduhan selesai, file final disalin ke folder publik, file kerja dihapus, dan URI publik disimpan di kolom `public_uri` (Room versi 2, migrasi 1→2).
- `FileProvider` dengan otoritas `${applicationId}.fileprovider` membuka file publik legacy (`external-path Download/IDMDownloader/`) maupun file staging (`external-files-path Download/`) via `ACTION_VIEW`.

---

## Dependensi utama

| Dependensi | Versi | Fungsi |
| --- | --- | --- |
| Kotlin + Compose Compiler Plugin | 2.0.21 | Bahasa & UI deklaratif |
| AGP | 8.6.1 | Build Android |
| Jetpack Compose (BOM 2024.10.00) | Material3 | UI |
| Room | 2.6.1 + KSP | Persistensi & Flow |
| OkHttp | 4.12.0 | HTTP client + Range |
| Coroutines | 1.9.0 | Unduhan paralel & antrean |
| material-icons-extended | — | Ikon UI |

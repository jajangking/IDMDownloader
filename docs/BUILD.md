# Panduan build

## Opsi 1 — Android Studio (disarankan untuk pengembangan)

**Prasyarat**

- Android Studio Koala atau lebih baru
- JDK 17
- Android SDK Platform 35 + Build Tools terpasang
- Koneksi internet untuk mengunduh dependensi Gradle

**Langkah**

1. Buka folder `IDMDownloader` di Android Studio.
2. Tunggu *Gradle Sync* selesai. Wrapper Gradle 8.9 sudah disertakan (`gradle/wrapper/`).
3. Pilih perangkat/emulator, tekan **Run** atau jalankan:

```bash
./gradlew assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Opsi 2 — Termux (ARM64)

Build di Termux membutuhkan emulasi tool native Android SDK yang berbasis x86_64. Prosedur berikut sudah terverifikasi di Termux 0.118 / Android 14 / aarch64.

### 1. Paket dasar

```bash
pkg update -y
pkg install -y openjdk-21 qemu-user-x86-64 wget curl unzip
```

Java 21 sudah tersedia di lingkungan contoh; sesuaikan bila perlu.

### 2. Gradle 8.9

```bash
cd ~
curl -fL -o gradle-8.9-bin.zip \
  https://services.gradle.org/distributions/gradle-8.9-bin.zip
unzip -q gradle-8.9-bin.zip
~/gradle-8.9/bin/gradle --version
```

> Jika unduhan dari GitHub lambat, gunakan mirror:
> `https://mirrors.cloud.tencent.com/gradle/gradle-8.9-bin.zip`.

### 3. Android SDK command-line tools

```bash
mkdir -p ~/android-sdk/cmdline-tools
curl -fL -o ~/commandlinetools.zip \
  https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip
unzip -q ~/commandlinetools.zip -d ~/sdk-unzip
mv ~/sdk-unzip/cmdline-tools ~/android-sdk/cmdline-tools/latest

export ANDROID_HOME=~/android-sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
yes | bash ~/android-sdk/cmdline-tools/latest/bin/sdkmanager --licenses
bash ~/android-sdk/cmdline-tools/latest/bin/sdkmanager \
  "platforms;android-35" "build-tools;35.0.0" "platform-tools"
```

### 4. Sysroot glibc x86_64 untuk qemu

Binary SDK (`aapt2`, `zipalign`, `aidl`, dll.) adalah ELF x86_64 yang dinamis terhubung ke glibc. Siapkan sysroot kecil dari Ubuntu base amd64:

```bash
mkdir -p ~/qemu-sysroot
curl -fL -o ~/ubuntu-base-amd64.tar.gz \
  https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.3-base-amd64.tar.gz
tar xzf ~/ubuntu-base-amd64.tar.gz -C ~/qemu-sysroot || true
```

> Error *hard link permission denied* saat ekstraksi di Termux dapat diabaikan; pustaka yang dibutuhkan (`libc.so.6`, `ld-linux-x86-64.so.2`, dll.) tetap ter-extract.

### 5. Wrapper binary x86_64

Setiap binary x86_64 diganti nama menjadi `*.x86_64`, lalu dibuatkan wrapper shell:

```sh
#!/data/data/com.termux/files/usr/bin/sh
exec qemu-x86_64 -L /data/data/com.termux/files/home/qemu-sysroot \
  /path/to/tool.x86_64 "$@"
```

Terapkan pada `aapt`, `aapt2`, `aidl`, `split-select`, `dexdump`, `zipalign`, `bcc_compat`, `llvm-rs-cc` di `build-tools/35.0.0` **dan** `build-tools/34.0.0` (AGP 8.6.1 menginstal versi ini otomatis). Salin juga `lib64/*` dari build-tools ke `~/qemu-sysroot/usr/lib/x86_64-linux-gnu/`.

Script `build-termux.sh` di repository sudah menangani properti Gradle yang diperlukan:

- `-Pandroid.aapt2FromMavenOverride=~/tools/bin/aapt2` — memakai aapt2 ber-qemu
- `-Pkotlin.daemon.jvm.options=...` — tmpdir writable untuk sqlite-jdbc

### 6. sqlite-jdbc untuk Room (aarch64)

Room 2.6.1 membundel `sqlite-jdbc` lama yang tidak memiliki native library aarch64. Di `app/build.gradle.kts` sudah dilakukan:

```kotlin
ksp("androidx.room:room-compiler:2.6.1") {
    exclude(group = "org.xerial", module = "sqlite-jdbc")
}
ksp("org.xerial:sqlite-jdbc:3.49.1.0")
```

`sqlite-jdbc` 3.49 mendeteksi Termux melalui `uname -o`. Karena Termux mengembalikan `GNU/Linux`, `~/tools/bin/uname` menyediakan shim yang mengembalikan `Android` untuk opsi `-o`.

### 7. Build

```bash
cd ~/IDMDownloader
./build-termux.sh
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Memasang APK di perangkat yang sama

`pm install` langsung dari Termux biasanya ditolak (SELinux / izin INSTALL_PACKAGES). Salin ke storage bersama lalu buka installer sistem:

```bash
cp app/build/outputs/apk/debug/app-debug.apk /sdcard/Download/IDMDownloader-debug.apk
am start -a android.intent.action.VIEW \
  -d file:///sdcard/Download/IDMDownloader-debug.apk \
  -t application/vnd.android.package-archive
```

Kemudian konfirmasi **Install** di layar perangkat.

---

## Versi terverifikasi

| Komponen | Versi |
| --- | --- |
| Termux | 0.118.3 |
| Android | 14 (aarch64) |
| JDK | OpenJDK 21 |
| Gradle | 8.9 |
| AGP | 8.6.1 |
| Kotlin | 2.0.21 |
| compileSdk / targetSdk | 35 |
| Build Tools | 35.0.0 + 34.0.0 |

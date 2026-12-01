#!/data/data/com.termux/files/usr/bin/bash
# Build APK di Termux (ARM64). Menjalankan tool Android x86_64 via qemu-user-x86-64.
set -e

HOME_DIR=/data/data/com.termux/files/home
export ANDROID_HOME="$HOME_DIR/android-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$HOME_DIR/tools/bin:$PATH"

cd "$(dirname "$0")"

"$HOME_DIR/gradle-8.9/bin/gradle" assembleDebug --no-daemon \
  -Pandroid.aapt2FromMavenOverride="$HOME_DIR/tools/bin/aapt2" \
  -Pkotlin.daemon.jvm.options="-Dorg.sqlite.tmpdir=/data/data/com.termux/files/usr/tmp/opencode -Djava.io.tmpdir=/data/data/com.termux/files/usr/tmp/opencode"

echo "APK: $(pwd)/app/build/outputs/apk/debug/app-debug.apk"

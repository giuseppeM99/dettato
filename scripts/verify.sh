#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
bt=${ANDROID_HOME:-$HOME/Android/Sdk}/build-tools/37.0.0
apk=build/outputs/apk/release/Dettato-release.apk
"$bt/apksigner" verify --verbose "$apk"
"$bt/zipalign" -c -P 16 4 "$apk"
"$bt/aapt" dump permissions "$apk"
"$bt/aapt" dump xmltree "$apk" AndroidManifest.xml >build/manifest.txt
grep -E 'BIND_INPUT_METHOD|VoiceIme|android.view.InputMethod|android.view.im' build/manifest.txt
test "$("$bt/aapt" dump permissions "$apk" | grep uses-permission)" = "uses-permission: name='android.permission.RECORD_AUDIO'"
test "$(unzip -Z1 "$apk" | grep '^lib/')" = lib/arm64-v8a/libdettato.so
for m in model vad; do unzip -p "$apk" assets/$m.bin | cmp - src/main/assets/$m.bin; done
unzip -p "$apk" assets/GPL-3.0.txt | cmp - LICENSE
unzip -p "$apk" assets/APACHE-2.0.txt | cmp - vendor/tinyasr/LICENSE
unzip -p "$apk" lib/arm64-v8a/libdettato.so >build/check.so
readelf -h build/check.so | grep AArch64
readelf -lW build/check.so | grep LOAD
sha256sum "$apk"

#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew nativeTest
for m in model vad; do gzip -dc src/main/assets/$m.bin >build/$m; done
espeak -v it -s 150 --stdout 'Questo è un messaggio di prova in italiano.' |
 ffmpeg -loglevel error -i - -ar 16000 -ac 1 -f f32le - |
 python3 native/test.py

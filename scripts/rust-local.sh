#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p .tools
cd .tools
while read -r hash file; do
    curl -fsSLo "$file" "https://static.rust-lang.org/dist/$file"
    echo "$hash  $file" | sha256sum -c -
    tar xf "$file"
    bash "${file%.tar.xz}/install.sh" --prefix="$PWD/rust" --disable-ldconfig
done <../scripts/rust.sha256

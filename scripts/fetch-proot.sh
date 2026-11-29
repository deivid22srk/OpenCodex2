#!/usr/bin/env bash
# Baixa proot + libtalloc pré-compilados para Android (bionic, aarch64) dos
# pacotes oficiais do Termux, com sha256 FIXADO, e instala em jniLibs.
# Os binários nunca são commitados — sempre baixados no CI com verificação.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEST="$ROOT/app/src/main/jniLibs/arm64-v8a"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

# Termux proot 5.1.107.102 (aarch64, bionic, Android 24+, NDK r30)
PROOT_URL="https://packages.termux.dev/apt/termux-main/pool/main/p/proot/proot_5.1.107.102_aarch64.deb"
PROOT_SHA256="10a394b585c2fc2b2c8502544f4e5f1be581dc8bfff79e8ba62f16207423e030"
# Termux libtalloc 2.5.0 (dependência do proot)
TALLOC_URL="https://packages.termux.dev/apt/termux-main/pool/main/libt/libtalloc/libtalloc_2.5.0_aarch64.deb"
TALLOC_SHA256="556591f43bb773ad8777e1a29522640866a55f95dab71914418b94a8c58ad5a7"

fetch() {
  local url="$1" sha="$2" out="$3"
  curl -fsSL --retry 3 -o "$out" "$url"
  echo "$sha  $out" | sha256sum -c - >/dev/null
  echo "OK: $out ($(stat -c%s "$out") bytes)"
}

fetch "$PROOT_URL" "$PROOT_SHA256" "$TMP/proot.deb"
fetch "$TALLOC_URL" "$TALLOC_SHA256" "$TMP/libtalloc.deb"

extract() {
  local deb="$1" member="$2"
  (cd "$TMP" && ar x "$deb" "$member" && xz -d -c "$member" | tar xf - -C "$TMP")
}

extract "$TMP/proot.deb" data.tar.xz
extract "$TMP/libtalloc.deb" data.tar.xz

PROOT_BIN="$TMP/data/data/com.termux/files/usr/bin/proot"
TALLOC_LIB="$TMP/data/data/com.termux/files/usr/lib/libtalloc.so.2.5.0"
[ -f "$PROOT_BIN" ] || { echo "proot não encontrado no deb"; exit 1; }
[ -f "$TALLOC_LIB" ] || { echo "libtalloc não encontrada no deb"; exit 1; }

mkdir -p "$DEST"
# Nomes exigidos pelo Android (lib*.so) — executáveis/librarias dentro de jniLibs
cp "$PROOT_BIN" "$DEST/libproot.so"
cp "$TALLOC_LIB" "$DEST/libtalloc.so"
chmod 755 "$DEST/libproot.so" "$DEST/libtalloc.so"

echo "Instalado:"
ls -la "$DEST"
file "$DEST/libproot.so" || true

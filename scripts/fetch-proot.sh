#!/usr/bin/env bash
# Baixa proot + libtalloc + libandroid-shmem pré-compilados para Android
# (bionic, aarch64) dos pacotes oficiais do Termux, com sha256 FIXADO, e
# instala em jniLibs. Os binários nunca são commitados — sempre baixados no
# CI com verificação de hash.
#
# Por que os 4? O ELF do proot do Termux declara:
#   DT_NEEDED = [libtalloc.so.2] [libandroid-shmem.so] [libc.so]
# Sem o libandroid-shmem.so no APK o linker bionic falha com
# "CANNOT LINK EXECUTABLE ... libproot.so" na hora do smoke test.
# E este build do proot NÃO embute o loader: ele procura o binário estático
# "loader" (libexec/proot/loader do deb) em PROOT_LOADER — sem ele, proot
# morre com "the loader was not found or doesn't work".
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
# Termux libandroid-shmem 0.7 (shmem SysV sobre ashmem — dependência do proot)
SHMEM_URL="https://packages.termux.dev/apt/termux-main/pool/main/liba/libandroid-shmem/libandroid-shmem_0.7_aarch64.deb"
SHMEM_SHA256="0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6"

fetch() {
  local url="$1" sha="$2" out="$3"
  curl -fsSL --retry 3 -o "$out" "$url"
  echo "$sha  $out" | sha256sum -c - >/dev/null
  echo "OK: $out ($(stat -c%s "$out") bytes)"
}

fetch "$PROOT_URL" "$PROOT_SHA256" "$TMP/proot.deb"
fetch "$TALLOC_URL" "$TALLOC_SHA256" "$TMP/libtalloc.deb"
fetch "$SHMEM_URL" "$SHMEM_SHA256" "$TMP/libandroid-shmem.deb"

extract() {
  local deb="$1" member="$2"
  (cd "$TMP" && ar x "$deb" "$member" && xz -d -c "$member" | tar xf - -C "$TMP")
}

extract "$TMP/proot.deb" data.tar.xz
extract "$TMP/libtalloc.deb" data.tar.xz
extract "$TMP/libandroid-shmem.deb" data.tar.xz

PROOT_BIN="$TMP/data/data/com.termux/files/usr/bin/proot"
PROOT_LOADER="$TMP/data/data/com.termux/files/usr/libexec/proot/loader"
TALLOC_LIB="$TMP/data/data/com.termux/files/usr/lib/libtalloc.so.2.5.0"
SHMEM_LIB="$TMP/data/data/com.termux/files/usr/lib/libandroid-shmem.so"
[ -f "$PROOT_BIN" ] || { echo "proot não encontrado no deb"; exit 1; }
[ -f "$PROOT_LOADER" ] || { echo "loader do proot não encontrado no deb"; exit 1; }
[ -f "$TALLOC_LIB" ] || { echo "libtalloc não encontrada no deb"; exit 1; }
[ -f "$SHMEM_LIB" ] || { echo "libandroid-shmem não encontrada no deb"; exit 1; }

mkdir -p "$DEST"
# Nomes exigidos pelo Android (lib*.so) — executáveis/bibliotecas dentro de jniLibs
cp "$PROOT_BIN" "$DEST/libproot.so"
cp "$PROOT_LOADER" "$DEST/libproot-loader.so"
cp "$TALLOC_LIB" "$DEST/libtalloc.so"
cp "$SHMEM_LIB" "$DEST/libandroid-shmem.so"
chmod 755 "$DEST/libproot.so" "$DEST/libproot-loader.so" "$DEST/libtalloc.so" "$DEST/libandroid-shmem.so"

# Normaliza os ELF com patchelf (disponível no runner ubuntu-24.04; instala se faltar):
# 1) remove DT_RUNPATH=/data/data/com.termux/files/usr/lib (prefixo do Termux que
#    não existe no nosso app e poderia sombrear libs se o usuário tiver Termux);
# 2) troca DT_NEEDED "libtalloc.so.2" -> "libtalloc.so" para o linker resolver
#    direto no nativeLibraryDir do app (mais universal que depender de cópia em
#    cacheDir). A cópia cacheDir/nativelib/libtalloc.so.2 continua sendo feita
#    pelo app como fallback.
if ! command -v patchelf >/dev/null 2>&1; then
  sudo apt-get update -qq && sudo apt-get install -y -qq patchelf
fi
patchelf --remove-rpath "$DEST/libproot.so" "$DEST/libtalloc.so" "$DEST/libandroid-shmem.so"
patchelf --replace-needed libtalloc.so.2 libtalloc.so "$DEST/libproot.so"

echo "Instalado:"
ls -la "$DEST"
file "$DEST/libproot.so" || true
echo "=== Verificação de DT_NEEDED do libproot.so ==="
readelf -d "$DEST/libproot.so" | grep NEEDED
# Garantia: nada além de libtalloc.so, libandroid-shmem.so e libc.so
COUNT=$(readelf -d "$DEST/libproot.so" | grep -c NEEDED)
[ "$COUNT" = "3" ] || { echo "ERRO: proot declara $COUNT deps, esperado 3"; exit 1; }
if readelf -d "$DEST/libproot.so" | grep -q RUNPATH; then
  echo "ERRO: RUNPATH do Termux ainda presente"; exit 1
fi
[ -x "$DEST/libproot-loader.so" ] || { echo "ERRO: loader ausente"; exit 1; }
echo "fetch-proot: OK"

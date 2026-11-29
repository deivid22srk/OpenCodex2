#!/usr/bin/env bash
# Monta o rootfs Debian trixie (arm64, variante minbase) para o OpenCodex.
# Roda NATIVAMENTE em runner arm64 (ubuntu-24.04-arm) — sem emulação.
# NÃO inclui o Codex (o app baixa/atualiza o binário separadamente).
set -euo pipefail

OUT_DIR="$(pwd)"
WORK="$(mktemp -d /tmp/rootfs.XXXXXX)"
sudo rm -rf "$WORK"
sudo mkdir -p "$WORK"

echo "==> debootstrap trixie minbase (arm64)"
sudo debootstrap --variant=minbase --arch=arm64 --include=bash,coreutils trixie "$WORK" http://deb.debian.org/debian

echo "==> instalando pacotes mínimos no chroot"
sudo cp /etc/resolv.conf "$WORK/etc/resolv.conf"
sudo mount -t proc proc "$WORK/proc"
sudo chroot "$WORK" /usr/bin/env -i HOME=/root PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
  bash -eux <<'EOF'
apt-get update
apt-get install -y --no-install-recommends \
  bash coreutils ca-certificates git curl ripgrep less procps openssh-client
update-ca-certificates || true
apt-get clean
rm -rf /var/lib/apt/lists/* /var/cache/apt/archives/*.deb /var/cache/apt/pkgcache.bin /var/cache/apt/srcpkgcache.bin
rm -rf /usr/share/doc/* /usr/share/man/* /usr/share/info/* /usr/share/groff /usr/share/lintian /usr/share/bug
find /usr/share/locale -mindepth 1 -maxdepth 1 ! -name 'en*' -exec rm -rf {} + || true
find /usr/share/doc -name '*.gz' -o -name '*.pdf' -o -name '*.ps' | xargs rm -f || true
mkdir -p /root/workspace /root/.codex /tmp
EOF

sudo umount "$WORK/proc"
sudo rm -f "$WORK/etc/resolv.conf"
# dev/proc/sys vazios — o app faz bind no runtime (proot -b /dev -b /proc -b /sys)
sudo rm -rf "$WORK/dev" "$WORK/proc" "$WORK/sys"
sudo mkdir -p "$WORK/dev" "$WORK/proc" "$WORK/sys"

echo "==> empacotando (xz)"
sudo tar -c --numeric-owner --owner=0 --group=0 -Jf "$OUT_DIR/rootfs-debian-arm64.tar.xz" -C "$WORK" .
sudo chown "$(id -u):$(id -g)" "$OUT_DIR/rootfs-debian-arm64.tar.xz"

echo "==> hash"
sha256sum "$OUT_DIR/rootfs-debian-arm64.tar.xz" | tee "$OUT_DIR/rootfs-debian-arm64.tar.xz.sha256"
ls -la "$OUT_DIR"

sudo rm -rf "$WORK"
echo "CONCLUÍDO"

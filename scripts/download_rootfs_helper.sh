#!/usr/bin/env bash
# ==============================================================================
# download_rootfs_helper.sh
# Mengunduh archive rootfs resmi Alpine Linux Minirootfs (ringan ~3-4 MB)
# untuk diimpor ke layar "Linux Sandbox" di Xelosgano AI.
#
# Contoh penggunaan:
#   bash scripts/download_rootfs_helper.sh arm64-v8a
#   bash scripts/download_rootfs_helper.sh armeabi-v7a
#   bash scripts/download_rootfs_helper.sh all
# ==============================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
OUT_DIR="${OUT_DIR:-$SCRIPT_DIR/../rootfs_downloads}"
ALPINE_BRANCH="${ALPINE_BRANCH:-v3.20}"
ALPINE_VERSION="${ALPINE_VERSION:-3.20.3}"
TARGET="${1:-arm64-v8a}"

mkdir -p "$OUT_DIR"

download_alpine() {
    local abi="$1"
    local alpine_arch=""
    case "$abi" in
        arm64-v8a)   alpine_arch="aarch64" ;;
        armeabi-v7a) alpine_arch="armv7" ;;
        x86_64)      alpine_arch="x86_64" ;;
        x86)         alpine_arch="x86" ;;
        *)
            echo "ABI tidak dikenal: $abi (pilihan: arm64-v8a, armeabi-v7a, x86_64, x86, all)" >&2
            exit 1
            ;;
    esac

    local filename="alpine-minirootfs-${ALPINE_VERSION}-${alpine_arch}.tar.gz"
    local url="https://dl-cdn.alpinelinux.org/alpine/${ALPINE_BRANCH}/releases/${alpine_arch}/${filename}"
    local dest="$OUT_DIR/$filename"

    echo "[INFO] Mengunduh $url"
    curl -fL "$url" -o "$dest"
    curl -fL "${url}.sha256" -o "${dest}.sha256" || true

    if [[ -f "${dest}.sha256" ]] && command -v sha256sum >/dev/null 2>&1; then
        (cd "$OUT_DIR" && sha256sum -c "$(basename "$dest").sha256") || \
            echo "[WARN] Verifikasi SHA256 gagal atau format berbeda — cek manual: ${dest}.sha256"
    fi

    echo "[ OK ] Tersimpan di: $dest ($(du -h "$dest" | cut -f1))"
}

if [[ "$TARGET" == "all" ]]; then
    for abi in arm64-v8a armeabi-v7a x86_64 x86; do
        download_alpine "$abi"
    done
else
    download_alpine "$TARGET"
fi

echo ""
echo "Salin file .tar.gz ke HP Anda, lalu buka Xelosgano AI -> Linux Sandbox -> Impor Rootfs."

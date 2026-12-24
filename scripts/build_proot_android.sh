#!/usr/bin/env bash
# ==============================================================================
# build_proot_android.sh
# Cross-compile libproot.so, libproot-loader.so, (opsional libproot-loader32.so),
# dan libtalloc untuk Xelosgano AI (Android NDK, API 24+, aman W^X Android 10-16).
#
# Contoh penggunaan:
#   export ANDROID_NDK_HOME=/path/to/android-ndk-r26d
#   bash scripts/build_proot_android.sh                      # build arm64-v8a & armeabi-v7a
#   ABIS="arm64-v8a" bash scripts/build_proot_android.sh     # hanya arm64-v8a (HP modern)
#   ABIS="arm64-v8a armeabi-v7a x86_64 x86" bash scripts/build_proot_android.sh
#   BUILD_SHARED_TALLOC=1 bash scripts/build_proot_android.sh # hasilkan libtalloc.so terpisah
#   SKIP_DOWNLOAD=1 bash scripts/build_proot_android.sh       # gunakan source lokal di build_proot/src
#
# Output otomatis disalin ke:
#   app/src/main/jniLibs/<abi>/libproot.so
#   app/src/main/jniLibs/<abi>/libproot-loader.so
#   app/src/main/jniLibs/<abi>/libproot-loader32.so   (jika build 32-bit loader aktif)
#   app/src/main/jniLibs/<abi>/libtalloc.so           (hanya jika BUILD_SHARED_TALLOC=1)
# ==============================================================================

set -euo pipefail

# --- Konfigurasi ---
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
WORK_DIR="${WORK_DIR:-$PROJECT_ROOT/build_proot}"
SRC_DIR="$WORK_DIR/src"
JNILIBS_DIR="${JNILIBS_DIR:-$PROJECT_ROOT/app/src/main/jniLibs}"

API_LEVEL="${API_LEVEL:-24}"
ABIS="${ABIS:-arm64-v8a armeabi-v7a}"
BUILD_SHARED_TALLOC="${BUILD_SHARED_TALLOC:-0}"
SKIP_DOWNLOAD="${SKIP_DOWNLOAD:-0}"
JOBS="${JOBS:-$(nproc 2>/dev/null || echo 4)}"

# Versi source resmi (dapat di-override via environment variable)
TALLOC_VERSION="${TALLOC_VERSION:-2.4.2}"
TALLOC_URL="${TALLOC_URL:-https://www.samba.org/ftp/talloc/talloc-${TALLOC_VERSION}.tar.gz}"
PROOT_REPO="${PROOT_REPO:-https://github.com/termux/proot.git}"
PROOT_REF="${PROOT_REF:-master}"

# --- Warna log ---
info()  { printf '\033[1;36m[INFO]\033[0m %s\n' "$*"; }
ok()    { printf '\033[1;32m[ OK ]\033[0m %s\n' "$*"; }
warn()  { printf '\033[1;33m[WARN]\033[0m %s\n' "$*"; }
fail()  { printf '\033[1;31m[FAIL]\033[0m %s\n' "$*" >&2; exit 1; }

# --- 1. Validasi tools host ---
for cmd in make git curl tar; do
    command -v "$cmd" >/dev/null 2>&1 || fail "Tool wajib '$cmd' tidak ditemukan. Install terlebih dahulu."
done

# Deteksi ANDROID_NDK_HOME secara otomatis bila belum diset
if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
    for candidate in \
        "${ANDROID_NDK_ROOT:-}" \
        "${ANDROID_HOME:-}/ndk-bundle" \
        "$HOME/Android/Sdk/ndk/"* \
        "/opt/android-ndk"*; do
        if [[ -n "$candidate" && -d "$candidate/toolchains/llvm/prebuilt" ]]; then
            ANDROID_NDK_HOME="$candidate"
            break
        fi
    done
fi
[[ -n "${ANDROID_NDK_HOME:-}" && -d "$ANDROID_NDK_HOME" ]] || \
    fail "ANDROID_NDK_HOME belum diset! Unduh Android NDK (r26d atau lebih baru) lalu jalankan:\n  export ANDROID_NDK_HOME=/path/ke/android-ndk"

HOST_OS="$(uname -s | tr '[:upper:]' '[:lower:]')"
HOST_ARCH="$(uname -m)"
case "$HOST_OS" in
    linux)  HOST_TAG="linux-x86_64" ;;
    darwin)
        if [[ "$HOST_ARCH" == "arm64" ]]; then
            HOST_TAG="darwin-arm64"
            [[ -d "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$HOST_TAG" ]] || HOST_TAG="darwin-x86_64"
        else
            HOST_TAG="darwin-x86_64"
        fi
        ;;
    *) fail "OS host '$HOST_OS' belum didukung. Gunakan Linux, WSL2, atau macOS." ;;
esac

TOOLCHAIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/$HOST_TAG"
[[ -d "$TOOLCHAIN/bin" ]] || fail "Toolchain LLVM tidak ditemukan di: $TOOLCHAIN/bin"

info "Project root   : $PROJECT_ROOT"
info "NDK            : $ANDROID_NDK_HOME"
info "Toolchain      : $TOOLCHAIN"
info "API level      : $API_LEVEL"
info "Target ABIs    : $ABIS"
info "Shared talloc  : $BUILD_SHARED_TALLOC (0 = static link ke libproot.so, direkomendasikan)"

mkdir -p "$SRC_DIR" "$JNILIBS_DIR"

# --- 2. Unduh / siapkan source code talloc & termux/proot ---
TALLOC_SRC="$SRC_DIR/talloc-${TALLOC_VERSION}"
PROOT_SRC="$SRC_DIR/proot"

if [[ "$SKIP_DOWNLOAD" != "1" ]]; then
    if [[ ! -f "$TALLOC_SRC/talloc.c" ]]; then
        info "Mengunduh talloc ${TALLOC_VERSION}..."
        curl -fL "$TALLOC_URL" -o "$SRC_DIR/talloc-${TALLOC_VERSION}.tar.gz"
        tar -xzf "$SRC_DIR/talloc-${TALLOC_VERSION}.tar.gz" -C "$SRC_DIR"
    fi
    if [[ ! -f "$PROOT_SRC/src/GNUmakefile" ]]; then
        info "Meng-clone termux/proot ($PROOT_REF)..."
        git clone --depth 1 --branch "$PROOT_REF" "$PROOT_REPO" "$PROOT_SRC"
    fi
else
    [[ -f "$TALLOC_SRC/talloc.c" ]] || fail "SKIP_DOWNLOAD=1 tapi $TALLOC_SRC/talloc.c tidak ditemukan."
    [[ -f "$PROOT_SRC/src/GNUmakefile" ]] || fail "SKIP_DOWNLOAD=1 tapi $PROOT_SRC/src/GNUmakefile tidak ditemukan."
fi

# --- 3. Helper generate config.h minimal untuk cross-compile talloc di Android ---
write_talloc_config_h() {
    local out_file="$1"
    cat > "$out_file" <<'EOF'
#ifndef _TALLOC_ANDROID_CONFIG_H_
#define _TALLOC_ANDROID_CONFIG_H_

#define _GNU_SOURCE 1
#define HAVE_CONFIG_H 1
#define HAVE_STDBOOL_H 1
#define HAVE_STDINT_H 1
#define HAVE_STDARG_H 1
#define HAVE_INTTYPES_H 1
#define HAVE_LIMITS_H 1
#define HAVE_ERRNO_H 1
#define HAVE_STDIO_H 1
#define HAVE_STDLIB_H 1
#define HAVE_STRING_H 1
#define HAVE_STRINGS_H 1
#define HAVE_SYS_TYPES_H 1
#define HAVE_SYS_STAT_H 1
#define HAVE_UNISTD_H 1
#define HAVE_STRNLEN 1
#define HAVE_STRDUP 1
#define HAVE_STRNDUP 1
#define HAVE_MEMMEM 1
#define HAVE_MEMMOVE 1
#define HAVE_VA_COPY 1
#define HAVE_ASPRINTF 1
#define HAVE_VASPRINTF 1
#define HAVE_SNPRINTF 1
#define HAVE_VSNPRINTF 1
#define HAVE_CONSTRUCTOR_ATTRIBUTE 1
#define HAVE_DESTRUCTOR_ATTRIBUTE 1
#define HAVE_FALLTHROUGH_ATTRIBUTE 1
#define HAVE_VISIBILITY_ATTR 1
#define HAVE_BUILTIN_CLZ 1
#define HAVE_BUILTIN_CLZLL 1
#define HAVE_AUXV 1
#define HAVE_GETAUXVAL 1
#define HAVE_SECURE_GETENV 1
#define SIZEOF_SIZE_T __SIZEOF_SIZE_T__
#define SIZEOF_VOID_P __SIZEOF_POINTER__
#define TALLOC_BUILD_VERSION_MAJOR 2
#define TALLOC_BUILD_VERSION_MINOR 4
#define TALLOC_BUILD_VERSION_RELEASE 2

#ifndef MIN
#define MIN(a, b) ((a) < (b) ? (a) : (b))
#endif
#ifndef MAX
#define MAX(a, b) ((a) > (b) ? (a) : (b))
#endif
#ifndef _PUBLIC_
#define _PUBLIC_ __attribute__((visibility("default")))
#endif
#ifndef _PRIVATE_
#define _PRIVATE_ __attribute__((visibility("hidden")))
#endif
#ifndef PRINTF_ATTRIBUTE
#define PRINTF_ATTRIBUTE(a1, a2) __attribute__((format(printf, a1, a2)))
#endif
#ifndef _UNUSED_
#define _UNUSED_ __attribute__((unused))
#endif
#ifndef _NORETURN_
#define _NORETURN_ __attribute__((noreturn))
#endif
#ifndef _PURE_
#define _PURE_ __attribute__((pure))
#endif
#ifndef _DEPRECATED_
#define _DEPRECATED_ __attribute__((deprecated))
#endif
#ifndef discard_const_p
#define discard_const_p(type, ptr) ((type *)((uintptr_t)(ptr)))
#endif
#ifndef unlikely
#define unlikely(cond) __builtin_expect(!!(cond), 0)
#endif
#ifndef likely
#define likely(cond) __builtin_expect(!!(cond), 1)
#endif

#endif /* _TALLOC_ANDROID_CONFIG_H_ */
EOF
}

# --- 4. Fungsi build untuk tiap ABI ---
build_abi() {
    local abi="$1"
    local clang_target=""
    local extra_cflags=""
    local extra_ldflags=""
    local loader32_target=""

    case "$abi" in
        arm64-v8a)
            clang_target="aarch64-linux-android${API_LEVEL}"
            extra_cflags="-march=armv8-a"
            extra_ldflags="-Wl,-z,max-page-size=16384"
            loader32_target="armv7a-linux-androideabi${API_LEVEL}"
            ;;
        armeabi-v7a)
            clang_target="armv7a-linux-androideabi${API_LEVEL}"
            extra_cflags="-march=armv7-a -mfloat-abi=softfp -mfpu=vfpv3-d16"
            extra_ldflags=""
            ;;
        x86_64)
            clang_target="x86_64-linux-android${API_LEVEL}"
            extra_cflags=""
            extra_ldflags="-Wl,-z,max-page-size=16384"
            loader32_target="i686-linux-android${API_LEVEL}"
            ;;
        x86)
            clang_target="i686-linux-android${API_LEVEL}"
            extra_cflags="-mstackrealign"
            extra_ldflags=""
            ;;
        *)
            fail "ABI tidak dikenal: $abi"
            ;;
    esac

    local CC="$TOOLCHAIN/bin/${clang_target}-clang"
    local AR="$TOOLCHAIN/bin/llvm-ar"
    local STRIP="$TOOLCHAIN/bin/llvm-strip"
    local OBJCOPY="$TOOLCHAIN/bin/llvm-objcopy"
    local OBJDUMP="$TOOLCHAIN/bin/llvm-objdump"
    local READELF="$TOOLCHAIN/bin/llvm-readelf"

    [[ -x "$CC" ]] || fail "Compiler tidak ditemukan: $CC"

    local abi_build="$WORK_DIR/build-$abi"
    local abi_prefix="$WORK_DIR/prefix-$abi"
    local abi_out="$JNILIBS_DIR/$abi"
    rm -rf "$abi_build" "$abi_prefix"
    mkdir -p "$abi_build/talloc" "$abi_prefix/include" "$abi_prefix/lib" "$abi_out"

    info "=== [$abi] Membangun talloc ==="
    write_talloc_config_h "$abi_build/talloc/config.h"
    cp "$TALLOC_SRC/talloc.h" "$abi_prefix/include/talloc.h"

    if [[ "$BUILD_SHARED_TALLOC" == "1" ]]; then
        "$CC" -O2 -fPIC -shared \
            $extra_cflags $extra_ldflags \
            -I"$abi_build/talloc" -I"$TALLOC_SRC" \
            -DHAVE_CONFIG_H -D_GNU_SOURCE \
            -Wl,-soname,libtalloc.so \
            "$TALLOC_SRC/talloc.c" \
            -o "$abi_prefix/lib/libtalloc.so"
        cp "$abi_prefix/lib/libtalloc.so" "$abi_out/libtalloc.so"
        "$STRIP" --strip-unneeded "$abi_out/libtalloc.so" || true
        ok "[$abi] libtalloc.so selesai"
    else
        "$CC" -O2 -fPIC -c \
            $extra_cflags \
            -I"$abi_build/talloc" -I"$TALLOC_SRC" \
            -DHAVE_CONFIG_H -D_GNU_SOURCE \
            "$TALLOC_SRC/talloc.c" \
            -o "$abi_build/talloc/talloc.o"
        "$AR" rcs "$abi_prefix/lib/libtalloc.a" "$abi_build/talloc/talloc.o"
        ok "[$abi] libtalloc.a (static) selesai"
    fi

    info "=== [$abi] Membangun proot & loader (termux/proot) ==="
    local proot_work="$abi_build/proot-src"
    cp -a "$PROOT_SRC" "$proot_work"

    local talloc_link_flags="-L$abi_prefix/lib -ltalloc"
    if [[ "$BUILD_SHARED_TALLOC" != "1" ]]; then
        talloc_link_flags="$abi_prefix/lib/libtalloc.a"
    fi

    # PROOT_UNBUNDLE_LOADER wajib di Android agar loader tidak diekstrak ke /tmp (W^X).
    # Nilai aktual path akan diset saat runtime oleh LinuxBridge.kt lewat env PROOT_LOADER.
    make -C "$proot_work/src" clean >/dev/null 2>&1 || true

    make -C "$proot_work/src" -j"$JOBS" \
        V=1 \
        CC="$CC" \
        LD="$CC" \
        STRIP="$STRIP" \
        OBJCOPY="$OBJCOPY" \
        OBJDUMP="$OBJDUMP" \
        PROOT_UNBUNDLE_LOADER="/system/bin/false" \
        CPPFLAGS="-I$abi_prefix/include -D_FILE_OFFSET_BITS=64 -D_GNU_SOURCE -DHAVE_CONFIG_H -DARG_MAX=131072 -DHAVE_PROCESS_VM=0" \
        CFLAGS="-O2 -fPIE -Wall $extra_cflags" \
        LDFLAGS="-pie -Wl,-z,noexecstack $extra_ldflags $talloc_link_flags" \
        HAVE_PROCESS_VM=0 \
        proot

    # Pastikan loader juga terkompilasi sebagai file ELF mandiri
    if [[ ! -f "$proot_work/src/loader/loader" ]]; then
        make -C "$proot_work/src" -j"$JOBS" \
            CC="$CC" \
            LD="$CC" \
            STRIP="$STRIP" \
            OBJCOPY="$OBJCOPY" \
            OBJDUMP="$OBJDUMP" \
            loader/loader
    fi

    [[ -f "$proot_work/src/proot" ]] || fail "[$abi] Binary proot tidak dihasilkan!"
    cp "$proot_work/src/proot" "$abi_out/libproot.so"
    "$STRIP" --strip-unneeded "$abi_out/libproot.so" || true
    ok "[$abi] libproot.so -> $abi_out/libproot.so"

    if [[ -f "$proot_work/src/loader/loader" ]]; then
        cp "$proot_work/src/loader/loader" "$abi_out/libproot-loader.so"
        "$STRIP" --strip-unneeded "$abi_out/libproot-loader.so" || true
        ok "[$abi] libproot-loader.so -> $abi_out/libproot-loader.so"
    else
        warn "[$abi] loader/loader tidak ditemukan — cek output make di atas."
    fi

    # Opsional: build 32-bit loader untuk ABI 64-bit agar dapat menjalankan binary 32-bit
    if [[ -n "$loader32_target" && -x "$TOOLCHAIN/bin/${loader32_target}-clang" ]]; then
        info "=== [$abi] Mencoba membangun libproot-loader32.so ($loader32_target) ==="
        local CC32="$TOOLCHAIN/bin/${loader32_target}-clang"
        if make -C "$proot_work/src" \
            CC="$CC32" LD="$CC32" STRIP="$STRIP" OBJCOPY="$OBJCOPY" OBJDUMP="$OBJDUMP" \
            loader/loader-m32 >/dev/null 2>&1 && [[ -f "$proot_work/src/loader/loader-m32" ]]; then
            cp "$proot_work/src/loader/loader-m32" "$abi_out/libproot-loader32.so"
            "$STRIP" --strip-unneeded "$abi_out/libproot-loader32.so" || true
            ok "[$abi] libproot-loader32.so -> $abi_out/libproot-loader32.so"
        else
            warn "[$abi] Lewati libproot-loader32.so (opsional, hanya dibutuhkan jika menjalankan biner 32-bit)."
        fi
    fi

    # Verifikasi ELF & dependensi dinamis
    info "=== [$abi] Verifikasi ELF ==="
    for f in "$abi_out"/lib*.so; do
        [[ -e "$f" ]] || continue
        local size
        size="$(du -h "$f" | cut -f1)"
        echo "  - $(basename "$f") ($size)"
        if command -v file >/dev/null 2>&1; then
            echo "    $(file -b "$f")"
        fi
        if [[ -x "$READELF" ]]; then
            "$READELF" -d "$f" | grep -E "NEEDED|SONAME" | sed 's/^/    /' || true
        fi
    done
}

# --- 5. Eksekusi semua ABI ---
for abi in $ABIS; do
    build_abi "$abi"
done

# --- 6. Ringkasan SHA256 ---
echo ""
ok "Build selesai! Ringkasan file di $JNILIBS_DIR:"
if command -v sha256sum >/dev/null 2>&1; then
    find "$JNILIBS_DIR" -name "libproot*.so" -o -name "libtalloc*.so" | sort | xargs -r sha256sum
fi

echo ""
info "Langkah berikutnya:"
info "  1. Pastikan app/build.gradle.kts punya packaging.jniLibs.useLegacyPackaging = true (sudah aktif di proyek ini)."
info "  2. Rebuild APK di Android Studio / AI Studio."
info "  3. Unduh rootfs Linux (Alpine minirootfs .tar.gz) lalu impor di menu Linux Sandbox -> Impor Rootfs."
info "  Lihat PANDUAN_UNDUH_LINUX.md untuk detail lengkap."

# Panduan Unduh & Build Linux Sandbox (`libproot.so` + Rootfs)

Dokumen ini menjelaskan **apa saja yang harus Anda unduh nanti** agar fitur **Linux Sandbox (Root / Non-Root PRoot)** di **Xelosgano AI** berjalan penuh di perangkat Android Anda.

> **Ringkasan singkat**
> - **HP sudah Root (`su`)**: Anda **TIDAK wajib** build `libproot.so`. Cukup unduh **Rootfs Linux** (`.tar.gz`), impor lewat tombol **Impor Rootfs**, lalu pilih mode **Root (Chroot)**.
> - **HP Non-Root**: Anda perlu **`libproot.so` + `libproot-loader.so`** (hasil build dari `scripts/build_proot_android.sh`) **DAN** file **Rootfs Linux** (`.tar.gz`).

---

## 1. Daftar Wajib yang Harus Diunduh

### A. Untuk Build `libproot.so` (di PC Linux / WSL2 / macOS / GitHub Actions)

| No | Nama | Fungsi | Sumber Resmi | Ukuran (±) |
|---|---|---|---|---|
| 1 | **Android NDK (r26d atau r27)** | Cross-compiler Clang/LLVM untuk Android (API 24+) | https://developer.android.com/ndk/downloads | ~600–700 MB |
| 2 | **Source `termux/proot`** | Source code PRoot khusus Android (ptrace syscall translator + loader) | https://github.com/termux/proot | ~2 MB (otomatis di-clone oleh script) |
| 3 | **Source `talloc` 2.4.2** | Library alokasi memori yang dibutuhkan PRoot | https://www.samba.org/ftp/talloc/talloc-2.4.2.tar.gz | ~680 KB (otomatis diunduh oleh script) |

*(Catatan: `scripts/build_proot_android.sh` men-link `libtalloc.a` secara statis ke dalam `libproot.so` secara default agar tidak pernah terjadi error `library "libtalloc.so.2" not found` di Android. Jika Anda tetap butuh `libtalloc.so` terpisah, jalankan dengan `BUILD_SHARED_TALLOC=1`.)*

### B. Rootfs Linux (wajib untuk mode Root maupun Non-Root)

Pilih **satu** distro sesuai arsitektur (ABI) HP Anda:

| Arsitektur HP (`Build.SUPPORTED_ABIS`) | Pilihan Distro Ringan (Direkomendasikan) | Alternatif Debian/Ubuntu |
|---|---|---|
| **`arm64-v8a`** (hampir semua HP modern 64-bit) | Alpine Linux Minirootfs (`aarch64`) (~3,5 MB) | Ubuntu Base (`arm64`) (~30 MB) |
| **`armeabi-v7a`** (HP 32-bit lama) | Alpine Linux Minirootfs (`armv7`) (~3,2 MB) | Ubuntu Base (`armhf`) (~28 MB) |
| **`x86_64`** (emulator PC / Chromebook) | Alpine Linux Minirootfs (`x86_64`) (~3,5 MB) | Ubuntu Base (`amd64`) (~30 MB) |
| **`x86`** (emulator 32-bit) | Alpine Linux Minirootfs (`x86`) (~3,3 MB) | Ubuntu Base (`i386`) (~28 MB) |

**Link resmi:**
- **Alpine Linux Minirootfs** (paling ringan & cepat, `apk add python3 bash git curl`):
  https://alpinelinux.org/downloads/ *(bagian **MINI ROOT FILESYSTEM**)*
  Atau gunakan helper otomatis:
  ```bash
  bash scripts/download_rootfs_helper.sh arm64-v8a
  ```
- **Ubuntu Base** (opsional, untuk paket `apt`):
  https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/

> **Tips:** File rootfs harus berupa `.tar.gz` atau `.tar` yang langsung berisi folder root Linux (`bin/`, `etc/`, `lib/`, `usr/`, `root/`, `tmp/`). Jangan di-zip ulang.

---

## 2. Daftar Opsional (Tidak Wajib)

| Item | Kapan Dibutuhkan |
|---|---|
| **`libproot-loader32.so`** | Otomatis dicoba dibangun script untuk `arm64-v8a` / `x86_64` jika Anda ingin menjalankan program 32-bit di dalam Linux 64-bit. |
| **GitHub Actions (Cloud Build)** | Jika Anda **tidak punya PC Linux/WSL2**, gunakan file contoh `scripts/build_proot_workflow_example.yml` (salin ke `.github/workflows/build_proot.yml`) agar GitHub membangun `libproot.so` secara gratis. |
| **`busybox` static binary** | Opsional untuk debugging manual di mode root bila perintah dasar shell perangkat terbatas. |

---

## 3. Cara Build `libproot.so` & Alatnya

### Opsi A — Lokal (Linux / WSL2 / macOS)

1. Pasang tool host minimal:
   ```bash
   sudo apt update && sudo apt install -y build-essential git curl tar file binutils
   ```
2. Ekstrak Android NDK lalu arahkan variabel `ANDROID_NDK_HOME`:
   ```bash
   export ANDROID_NDK_HOME=$HOME/Android/Sdk/ndk/26.3.11579264
   ```
3. Jalankan script build (default membangun `arm64-v8a` dan `armeabi-v7a`):
   ```bash
   bash scripts/build_proot_android.sh
   ```
   Untuk semua ABI sekaligus:
   ```bash
   ABIS="arm64-v8a armeabi-v7a x86_64 x86" bash scripts/build_proot_android.sh
   ```
4. Jika Anda ingin mengunduh source secara manual (offline), taruh di:
   - `build_proot/src/talloc-2.4.2/` (berisi `talloc.c` dan `talloc.h`)
   - `build_proot/src/proot/` (berisi `src/GNUmakefile`)
   Lalu jalankan:
   ```bash
   SKIP_DOWNLOAD=1 bash scripts/build_proot_android.sh
   ```

### Opsi B — Tanpa PC (GitHub Actions)

1. Salin `scripts/build_proot_workflow_example.yml` ke `.github/workflows/build_proot.yml`.
2. Push ke repository GitHub Anda.
3. Buka tab **Actions** → pilih **Build PRoot Android** → klik **Run workflow**.
4. Unduh artifact **`proot-android-jnilibs`** dan ekstrak isinya ke `app/src/main/jniLibs/`.

---

## 4. Struktur Folder Akhir di Proyek Android

Setelah build selesai, pastikan struktur folder terlihat seperti ini:

```text
app/src/main/jniLibs/
├── arm64-v8a/
│   ├── libproot.so
│   ├── libproot-loader.so
│   ├── libproot-loader32.so    (opsional)
│   └── libtalloc.so            (hanya jika BUILD_SHARED_TALLOC=1)
├── armeabi-v7a/
│   ├── libproot.so
│   └── libproot-loader.so
├── x86_64/                     (opsional untuk emulator)
│   ├── libproot.so
│   └── libproot-loader.so
└── x86/                        (opsional untuk emulator)
    ├── libproot.so
    └── libproot-loader.so
```

**Kenapa harus bernama `lib*.so` dan ditaruh di `jniLibs/`?**
Android 10–16 menerapkan kebijakan keamanan **W^X** (aplikasi tidak boleh menjalankan binary dari `/data/data/<pkg>/files/`). Dengan menaruhnya di `app/src/main/jniLibs/<abi>/lib*.so` bersama konfigurasi yang **sudah aktif** di proyek ini:
- `app/build.gradle.kts` → `packaging { jniLibs { useLegacyPackaging = true } }`
- `AndroidManifest.xml` → `android:extractNativeLibs="true"`

Android otomatis mengekstrak file tersebut ke `applicationInfo.nativeLibraryDir` dengan izin eksekusi (`0755`), sehingga `LinuxBridge.kt` bisa memanggil `libproot.so` tanpa root.

---

## 5. Cara Menggunakan di Aplikasi Xelosgano AI

1. Rebuild APK setelah `app/src/main/jniLibs/` terisi.
2. Buka **Menu (⋮)** → **Linux Sandbox (Root / PRoot)** (atau dari **Tools & Mode Chat** → ikon **Linux**).
3. Cek indikator status:
   - `ABI` perangkat Anda terdeteksi otomatis.
   - Pill hijau **`libproot.so`**, **`loader`**, **`Root (su)`**, **`Rootfs`**, dan **`DNS`** menunjukkan kesiapan masing-masing.
4. Tekan **Impor Rootfs** → pilih file `alpine-minirootfs-...tar.gz` (memakai Android File Picker / SAF, **tanpa izin penyimpanan luas**).
5. Pilih mode:
   - **Auto**: memakai **Root Chroot** jika `su` tersedia, otomatis turun ke **PRoot Non-Root** jika tidak.
   - **PRoot**: selalu memakai `libproot.so` (tanpa root).
   - **Root**: selalu memakai `su` + `chroot`.
6. Coba quick command seperti `uname -a`, `whoami`, `cat /etc/os-release`, atau pasang Python:
   - Alpine: `apk add --no-cache python3 bash`
   - Debian/Ubuntu: `apt-get update && apt-get install -y python3`
7. Gunakan panel **AI Agent Linux** untuk memberi tugas otonom (misalnya: *"buat skrip Python hitung faktorial lalu jalankan"*). AI akan memanggil perintah Linux, membaca/menulis file di dalam rootfs, atau memasang paket secara bertahap hingga selesai.

---

## 6. Troubleshooting Umum

| Masalah | Penyebab & Solusi |
|---|---|
| `libproot.so belum ada di jniLibs/<abi>/` | ABI HP Anda belum dibangun. Cek ABI yang tampil di badge kanan atas layar Linux Sandbox, lalu jalankan script untuk ABI tersebut. |
| `Permission denied` saat menjalankan `libproot.so` | Pastikan `packaging.jniLibs.useLegacyPackaging = true` dan `android:extractNativeLibs="true"` tetap aktif, lalu uninstall-reinstall APK. |
| `proot error: execve("/lib/ld-musl-...")` atau crash loader | `libproot-loader.so` tidak cocok dengan ABI atau gagal terekstrak. Rebuild keduanya dari source `termux/proot` yang sama. |
| `apk` / `apt` gagal resolve domain | Tekan tombol **Fix DNS** di layar Linux Sandbox (menulis ulang `/etc/resolv.conf` dengan `1.1.1.1` & `8.8.8.8`). |
| `PRoot` lambat di beberapa HP kernel baru | Normal karena PRoot mencegat syscall via `ptrace`. Pada HP yang sudah di-root, pilih mode **Root (Chroot)** untuk kecepatan native. |
| Android 15/16 menolak memuat `.so` (16 KB page) | Script `scripts/build_proot_android.sh` sudah menambahkan `-Wl,-z,max-page-size=16384` untuk `arm64-v8a` dan `x86_64`. Pastikan menggunakan NDK r26d/r27+. |
| Catatan Google Play Store | Fitur menjalankan binary yang dibundel di `jniLibs/` aman dari larangan unduh dinamis `.dex/.so/.jar` saat runtime. Jangan pernah mengunduh `.so` executable dari internet saat aplikasi berjalan. |

---

## 7. File Terkait yang Dibuat

- **Kode Kotlin (`com.example.ai.linux`)**:
  - `LinuxModels.kt` — model mode, status runtime, hasil eksekusi, log, dan progress ekstrak.
  - `LinuxEnvironmentRepository.kt` — state `StateFlow` untuk UI dan AI Agent.
  - `LinuxTarExtractor.kt` — extractor `.tar` / `.tar.gz` murni Kotlin dengan dukungan symlink & proteksi path-traversal.
  - `LinuxBridge.kt` — engine eksekusi nyata **PRoot Non-Root** dan **Root Chroot**.
  - `LinuxObserver.kt` — loop AI Agent otonom untuk menjalankan perintah, skrip, baca/tulis file, dan install paket Linux.
  - `LinuxTerminalScreen.kt` — UI terminal Material 3, manajemen rootfs, quick commands, dan runner AI Agent.
- **Script Build & Helper**:
  - `scripts/build_proot_android.sh` — script cross-compile NDK lengkap.
  - `scripts/download_rootfs_helper.sh` — helper unduh & verifikasi SHA256 Alpine minirootfs.
  - `scripts/build_proot_workflow_example.yml` — template GitHub Actions untuk build tanpa PC.
- **Catatan File Inti**: `LlamaNativeBridge.kt`, file Kotensor, `ChatViewModel.kt`, `AgentToolExecutor.kt`, `RootShellExecutor.kt`, `RuleBasedAiHelper.kt`, dan seluruh fitur Minecraft **tidak diubah sama sekali**.

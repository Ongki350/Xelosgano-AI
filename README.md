🚀 Xelosgano AI

<p align="center">
  <img src="assets/xelosgano-ai-poster.png" width="100%" alt="Xelosgano AI Promotional Poster">
</p><p align="center">
  <b>Your Pocket AI Agent</b>
</p><p align="center">
  <a href="https://github.com/ongki350/Xelosgano-AI">
    <img src="https://img.shields.io/badge/GitHub-ongki350-black?logo=github" alt="GitHub">
  </a>
  <img src="https://img.shields.io/badge/Platform-Android-green?logo=android" alt="Android">
  <img src="https://img.shields.io/badge/AI-Offline%20%2B%20Cloud-blue" alt="Offline and Cloud AI">
</p>Xelosgano AI adalah asisten AI lokal (offline) berbasis Android yang dirancang sebagai sistem operasi mini dengan kemampuan Agent PC-Grade.

«"Xelosgano" berasal dari kata "Xelos" (masa depan/asing) dan "Gano" (pengetahuan), yang berarti "Pengetahuan Masa Depan".»

---

✨ Fitur Utama

🤖 AI Hybrid (Offline + Cloud)

- AI Lokal: Llama.cpp (GGUF) berjalan 100% offline.
- Cloud AI: Integrasi OpenRouter (GPT-4o, Claude 3.5, Gemini, dll.).
- Egaliter: Semua 52 tools tersedia untuk AI Lokal maupun Cloud (siap untuk smartphone masa depan).

🛠️ Agent PC-Grade (52 Tools)

- Loop ReAct Adaptif: Hingga 50 iterasi, dynamic planning, auto-extend, idle detection.
- Tool Batching: Read-only paralel, write/execute sekuensial.
- Subagents: Delegasi multi-level + paralel.
- Skills On-Demand: "/sdcard/Xelosgano/skills/".
- Hooks: Lifecycle otomasi ("before_tool", "after_tool", "on_error", "on_done").
- MCP: Model Context Protocol via HTTP JSON-RPC.
- Session Management: Rewind/resume/fork via JSONL.
- Permission Modes: AUTO, MANUAL, ACCEPT_EDITS, PLAN.
- Mode Aman (Sandbox): Konfirmasi sebelum "delete_file", "kill_process", "truncate_file".

🧠 Agent Memory (3 Jenis)

- Short-term: "ChatStorage" (riwayat percakapan).
- Working: "AgentPlanRepository" (rencana tugas).
- Long-term: "AgentMemoryRepository" (facts, episodes, preferences) + auto-extract heuristik.
- Tools: "remember", "recall".
- UI: Memory Viewer.

🐧 Linux Sandbox — ARM Linux Environment

Xelosgano AI menyediakan lingkungan Linux Sandbox yang memungkinkan pengguna menjalankan distribusi Linux ARM langsung dari perangkat Android melalui Root Chroot atau PRoot.

Fitur utama:

- Multiple Engine: pilihan mode Auto, PRoot, dan Root.
- ARM Compatibility: dukungan ABI "armeabi-v7a".
- Rootfs Manager: impor dan pengelolaan filesystem Linux melalui arsip ".tar" dan ".tar.gz".
- Root Chroot: menjalankan lingkungan distribusi Linux menggunakan kernel host Android.
- Storage Mount: opsi menghubungkan "/sdcard" ke lingkungan Linux.
- DNS Management: indikator status DNS dan opsi Fix DNS.
- Library Detection: pemeriksaan komponen seperti "libproot.so", loader, dan library pendukung.
- Terminal Shell: menjalankan perintah Linux dan melihat output secara langsung.

Distribusi yang telah diuji:

- Alpine Linux v3.20 — ARM.
- Ubuntu 24.04.5 LTS — ARM.

🤖 AI Agent Linux

Linux Sandbox dilengkapi AI Agent yang dapat menerima instruksi dalam bahasa alami dan menjalankan tugas melalui Terminal Shell.

Kemampuan yang telah diperlihatkan:

- Memahami instruksi pengguna dalam bahasa alami.
- Membagi tugas menjadi beberapa langkah eksekusi.
- Menjalankan perintah Linux secara bertahap.
- Membaca dan menganalisis output perintah.
- Memeriksa informasi sistem operasi melalui "/etc/os-release".
- Mengidentifikasi arsitektur dan informasi CPU menggunakan "lscpu".
- Memeriksa kapasitas penyimpanan menggunakan "df -h".
- Menampilkan log proses dan status eksekusi.

Contoh instruksi:

"Cek versi OS Linux, arsitektur CPU, dan ruang disk."

AI Agent akan menyusun langkah pemeriksaan, menjalankan perintah yang diperlukan, lalu menampilkan hasilnya di Terminal Shell.

«Catatan: Ketersediaan fitur bergantung pada ABI perangkat, engine yang dipilih, komponen pendukung, izin akses, dan rootfs yang diimpor. Tidak semua distribusi atau perintah Linux dijamin kompatibel.»

🎮 Game Studio

- Buat game HTML5/JS/Canvas dengan AI.
- Edit berdasarkan nomor baris ("[EDIT] [LINE] 112 [CONTENT] ...").
- Porting game PC → Android (HTML5/Godot).
- Preview WebView anti-black-screen (JS enabled, DOM storage, CORS).
- Export ZIP otomatis ke "/Documents/XelosganoExports/".

🎮 Minecraft PE Bridge (SteveAI 0.9.0)

Integrasi AI Agent dengan Minecraft Pocket Edition 0.9.0 melalui komunikasi jaringan RakNet UDP Protocol 16.

Fitur SteveAI:

- RakNet UDP Bridge: Komunikasi langsung dengan Minecraft PE 0.9.0.
- Entity Tracking: Membaca posisi dan Entity ID bot.
- Follow Player: Mengikuti pemain terdekat atau pemain berdasarkan nama.
- Jump: Mengontrol aksi melompat.
- Tower: Membangun struktur vertikal.
- Wall: Membangun dinding.
- House: Membangun rumah.
- Destroy: Menghancurkan blok.
- Stop: Menghentikan perintah bot.

AI Observer:

- Menerima instruksi menggunakan bahasa alami.
- Loop pengamatan setiap 2 detik.
- Mengubah instruksi menjadi perintah untuk SteveAI.
- Memantau status eksekusi dan respons bot.

Koneksi:

- Protocol: RakNet UDP (Protocol 16).
- Default Host: "127.0.0.1".
- Default Port: "19132".
- Bot Entity ID ditampilkan secara langsung.
- Monitoring ping, ACK, dan aktivitas datagram.

Contoh instruksi:
"bangun rumah di dekat pemain"

SteveAI menerima perintah melalui Bridge dan melakukan pembangunan di dalam dunia Minecraft.

Status pengembangan: SteveAI 0.9.0 Alpha Build 8.

🏛️ Minecraft PE 1.2.0 Bridge – SteveAI Integration

Integrasi Xelosgano AI dengan Minecraft Pocket Edition 1.2.0 melalui Bridge Protocol. SteveAI dapat berinteraksi dengan dunia game melalui koneksi LAN, menerima instruksi pemain, menjalankan perintah, serta berkomunikasi melalui chat dalam game.

Technical Implementation:

- Minecraft PE Protocol 137.
- RakNet v8 handshake.
- AES-256-CFB8 encryption.
- JWT authentication with ES384.
- LAN connection support (default port: "19132").
- Connection status, ping testing, and activity logs.
- Player and entity status monitoring, including Entity ID (EID), position, nearby players, and mob count.

SteveAI Controls:

- Follow – mengikuti pemain.
- Silent – menghentikan pergerakan.
- Here – menuju lokasi pemain.
- Guard – menjaga area.
- Chop – interaksi penebangan.
- Sword – kontrol interaksi menggunakan pedang.
- Jump – melompat.
- President – fitur interaksi Presiden.
- Palace – membangun Istana Negara.
- Home – kembali ke lokasi tertentu.
- Speech – interaksi pidato.
- Power – akses perintah khusus.

AI Observer:

- Observation and task execution loop dengan interval 2 detik.
- Natural-language task input untuk memberikan instruksi kepada SteveAI.
- Mendukung pemrosesan instruksi melalui Cloud AI.
- Activity log untuk memantau proses komunikasi dan aktivitas Bridge.

In-Game Interaction & Building:

- SteveAI hadir sebagai karakter di dalam dunia Minecraft.
- Mendukung interaksi melalui chat dalam game.
- Dapat menjalankan skenario pembangunan Istana Negara.
- Mendukung interaksi lingkungan dan koordinasi dengan karakter lain, seperti SteveWanitaAI.
- Menampilkan respons percakapan sesuai aktivitas dan instruksi pemain.

Command Interface:

Pemain dapat mengirimkan perintah melalui kolom Chat / perintah, termasuk perintah Minecraft seperti "/fill" dan "/time", sesuai dengan izin dan konfigurasi game.

🚧 Minecraft PE 1.12.0 Bridge — In Development

Status: Research & Development

Setelah keberhasilan pengembangan Minecraft PE 1.2.0 Bridge, Xelosgano AI melanjutkan pengembangan integrasi SteveAI menuju Minecraft Pocket Edition 1.12.0.

Versi ini menjadi target pengembangan berikutnya dengan tantangan kompatibilitas yang lebih besar karena perbedaan generasi Minecraft PE.

Current Development Progress:

- APK Analysis — analisis struktur internal APK Minecraft PE 1.12.0.
- Protocol Research — penelitian mekanisme komunikasi dan protokol jaringan.
- Authentication Research — analisis sistem autentikasi dan koneksi.
- Bridge Adaptation — penyesuaian arsitektur Bridge untuk versi target.
- Compatibility Testing — persiapan pengujian komunikasi SteveAI dengan Minecraft PE 1.12.0.

Development Goal:

Memperluas kompatibilitas SteveAI agar dapat berinteraksi dengan dunia Minecraft PE 1.12.0 melalui Xelosgano AI.

Catatan: Masih dalam tahap penelitian dan pengembangan. Kompatibilitas dan seluruh kemampuan Bridge belum dinyatakan berhasil atau selesai diuji.

🪓 SteveAI — Survival & Crafting Capabilities

SteveAI tidak hanya menerima perintah, tetapi juga dapat melakukan interaksi langsung dengan lingkungan Minecraft.

Implemented Capabilities:

- 🌳 Wood Gathering: Mengambil kayu dari pohon di dalam dunia Minecraft.
- 🛠️ Crafting Table Creation: Membuat crafting table melalui interaksi dengan sistem permainan.
- 🌍 World Interaction: Mengenali dan berinteraksi dengan objek serta lingkungan permainan.
- 💬 Natural Language Commands: Memahami instruksi pemain seperti perintah membuat item dan menjaga area.
- 🤖 Autonomous Actions: Menjalankan rangkaian tindakan berdasarkan instruksi yang diberikan melalui Xelosgano AI.

SteveAI dikembangkan sebagai AI Agent yang berorientasi pada tindakan di dalam dunia game, bukan sekadar chatbot yang memberikan jawaban teks.

🏠 Player-Like House Building

SteveAI memiliki kemampuan membangun rumah di Minecraft dengan meniru pola tindakan pemain nyata. Proses konstruksi dilakukan melalui interaksi langsung dengan dunia game, menggunakan penempatan blok secara bertahap hingga menghasilkan bangunan yang dapat digunakan.

Verified Capabilities:

- 🧱 Foundation Construction: Membentuk fondasi bangunan menggunakan cobblestone.
- 🏗️ Wall Construction: Menyusun dinding secara bertahap.
- 🪵 Roof Construction: Memasang atap menggunakan wooden planks.
- 🚪 Door Installation: Membuat akses masuk dan memasang pintu kayu.
- 🪟 Window Construction: Membuat jendela menggunakan glass.
- 🔥 Interior Lighting: Memasang torch sebagai penerangan di dalam rumah.
- 🚶 Player-Like Movement: Bergerak dan menyesuaikan posisi selama proses pembangunan.
- 🔄 Sequential Construction: Melakukan rangkaian tindakan konstruksi secara berurutan, menyerupai cara pemain membangun secara langsung.

Final Testing Evidence:

Pengujian dilakukan pada Minecraft PE 0.9.0 Alpha Build 8. Screenshot pengujian memperlihatkan proses pembangunan dari fondasi, dinding, atap, pintu, jendela, hingga penerangan interior.

SteveAI mampu menghasilkan rumah dengan struktur fisik yang dibangun melalui tindakan langsung di dalam dunia game, bukan sekadar memunculkan bangunan secara instan.

Development Approach: Player-Like Building Behavior — meniru pola interaksi dan tindakan pemain Minecraft selama proses konstruksi.

🐄 Entity Awareness & Animal Finding

SteveAI memiliki kemampuan mengenali keberadaan entitas di dunia Minecraft dan membantu pemain menemukan target tertentu.

Verified Capabilities:

- 🐄 Animal Detection: Mengidentifikasi keberadaan hewan seperti sapi.
- 📍 Entity Location Awareness: Mengetahui lokasi entitas di lingkungan permainan.
- 💬 Location Guidance: Memberikan petunjuk lokasi melalui chat dalam game.
- 🎯 Target Identification: Mengonfirmasi ketika entitas yang dicari telah ditemukan.
- 🧭 Player Assistance: Membantu mengarahkan pemain menuju entitas yang dicari.

Testing Evidence: Diuji pada Minecraft PE 0.9.0 Alpha Build 8. SteveAI berhasil membantu pemain menemukan sapi dan memberikan petunjuk lokasi melalui komunikasi dalam game.

🧪 Kotensor (On-Device Training)

- BPE Tokenizer Kustom: "GlosganoBPETokenizer" (1000+ token).
- Pre-training: Dataset teks mentah (".txt").
- Fine-tuning: Dataset ChatML (".json").
- Model Supra Mini v5: Pure Kotlin (RMSNorm, RoPE, Attention, SwiGLU).
- Foreground Service + WakeLock: Training tetap jalan saat layar mati.
- Hyperparameter: Embed Size, Num Layers, Batch Size, Epochs, Learning Rate.

📚 Fitur Lainnya

- Rule-Based AI: FAQ JSON (".gguf" di-rename).
- Vision: VLM untuk membaca gambar.
- Shared Room: Server HTTP lokal untuk chat via browser.
- Offline Translator: Kamus JSON (ID/EN).
- Music Generator: FM Synthesis + MP3.
- Dual Model Debate: Debat AI A vs AI B dengan persona system prompt.
- Godot Game Agent: Buat file ".tscn"/".gd".
- Tok/s Indicator: Kecepatan generasi token di Chat Utama.
- UI Cyberpunk Launcher + Full ChatGPT Mode.

---

🆕 Changelog v1.0.0

- ✅ Minecraft PE 0.9.0 Bridge.
- ✅ RakNet UDP Protocol 16.
- ✅ SteveAI 0.9.0 Game Agent.
- ✅ AI Observer dengan loop pengamatan 2 detik.
- ✅ Kontrol Follow, Jump, Tower, Wall, House, Destroy, Stop.
- ✅ Monitoring Entity ID, posisi bot, ping, dan aktivitas jaringan.
- ✅ Instruksi bahasa alami untuk mengendalikan bot Minecraft.
- ✅ Rebranding dari Glosgano AI → Xelosgano AI.
- ✅ 52 tools Agent PC-Grade.
- ✅ Agent Memory (long-term).
- ✅ Loop ReAct adaptif (50 iterasi).
- ✅ Verifikasi egaliter: AI Lokal & Cloud akses sama.
- ✅ Path folder: "/sdcard/Xelosgano/".

---

📦 Instalasi

1. Unduh APK dari "Releases" (../../releases).
2. Install (izinkan "Install from unknown sources").
3. Suntikkan ".so" jika perlu (APK Editor Pro).
4. Buka aplikasi → atur model GGUF → mulai chat!

⚠️ Catatan

- Butuh Root untuk fitur Agent (Root Shell, UI Automation).
- RAM minimal 4GB untuk performa optimal.
- Model GGUF 7B+ disarankan untuk Agent Lokal.

---

🙏 Kredit

Dibangun dengan Llama.cpp, Jetpack Compose, dan Kotensor.
Terima kasih kepada komunitas open-source.

---

<div align="center">Xelosgano AI — Your Pocket AI Agent 🤖📱

Developed by "ongki350" (https://github.com/ongki350)

⭐ Jika proyek ini bermanfaat, dukung dengan memberikan Star di GitHub!

</div>

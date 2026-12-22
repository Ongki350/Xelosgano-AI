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

🎮 Game Studio

- Buat game HTML5/JS/Canvas dengan AI.
- Edit berdasarkan nomor baris ("[EDIT] [LINE] 112 [CONTENT] ...").
- Porting game PC → Android (HTML5/Godot).
- Preview WebView anti-black-screen (JS enabled, DOM storage, CORS).
- Export ZIP otomatis ke "/Documents/XelosganoExports/".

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

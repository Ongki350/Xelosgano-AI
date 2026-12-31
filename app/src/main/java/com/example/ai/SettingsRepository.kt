package com.example.ai

import android.content.Context
import java.io.File

object SettingsRepository {
    private const val PREF_NAME = "offline_ai_settings"
    private const val KEY_SYSTEM_PROMPT = "system_prompt"
    private const val KEY_CHATML_TEMPLATE = "chatml_template"
    private const val KEY_MAX_TOKENS = "max_tokens"
    private const val KEY_TEMPERATURE = "temperature"
    private const val KEY_TOP_K = "top_k"
    private const val KEY_N_CTX = "n_ctx"
    private const val KEY_N_THREADS = "n_threads"
    private const val KEY_APP_THEME = "app_theme"
    private const val KEY_AGENT_SYSTEM_PROMPT = "agent_system_prompt"
    private const val KEY_OPENROUTER_API_KEY = "openrouter_api_key"
    private const val KEY_OPENROUTER_MODEL = "openrouter_model"
    private const val KEY_IS_SCRIPT_CACHE_ENABLED = "is_script_cache_enabled"
    private const val KEY_IS_SAFE_MODE_ENABLED = "is_safe_mode_enabled"
    private const val KEY_IS_DYNAMIC_PLANNING_ENABLED = "is_dynamic_planning_enabled"
    private const val KEY_STATIC_PLANNING_MODE = "static_planning_mode"
    private const val KEY_AGENT_MAX_ITERATIONS = "agent_max_iterations"
    private const val KEY_AGENT_TOOL_MODE = "agent_tool_mode"
    private const val KEY_TOOL_CALL_FORMAT = "tool_call_format"
    private const val AGENT_PROMPT_BACKUP_FILE = "agent_system_prompt.txt"

    const val TOOL_FORMAT_TOOL = "TOOL"
    const val TOOL_FORMAT_JSON = "TOOL_CALLS_JSON"
    const val TOOL_FORMAT_XML = "TOOL_CALL_XML"
    const val TOOL_FORMAT_AUTO = "AUTO"

    private val ULTRA_LITE_TOOLS = listOf(
        "run_shell",
        "read_file",
        "write_file",
        "list_dir",
        "run_python",
        "make_folder",
        "zip_create",
        "zip_extract",
        "list_zip",
        "delete_path"
    )

    private val LITE_TOOLS = ULTRA_LITE_TOOLS + listOf(
        "remember",
        "recall",
        "screen_dump"
    )

    private val STANDARD_TOOLS = LITE_TOOLS + listOf(
        "glob",
        "grep",
        "edit_file",
        "find_files",
        "get_device_info",
        "notify",
        "toast",
        "vibrate",
        "send_intent",
        "screenshot",
        "curl_download",
        "web_search",
        "otak_tiru_train",
        "otak_tiru_predict"
    )

    private val FULL_TOOLS = STANDARD_TOOLS + listOf(
        "fetch_url",
        "run_js",
        "extract_zip",
        "load_skill",
        "spawn_subagent",
        "list_skills",
        "run_node",
        "install_pkg",
        "clipboard_get",
        "clipboard_set",
        "tap",
        "swipe",
        "zip_files",
        "unzip_file",
        "mkdir",
        "delete_file",
        "move_file",
        "copy_file",
        "get_file_info",
        "read_lines",
        "append_file",
        "truncate_file",
        "http_post",
        "get_env",
        "list_processes",
        "kill_process",
        "get_network_info",
        "open_app",
        "get_installed_apps",
        "music_generator",
        "play_audio"
    )

    private val TOOL_ONE_LINE_DOCS: Map<String, String> = mapOf(
        "run_shell" to "run_shell : perintah shell (args: cmd)",
        "read_file" to "read_file : baca file (args: path)",
        "write_file" to "write_file : tulis file (args: path\\n---\\nisi)",
        "list_dir" to "list_dir : isi folder (args: path)",
        "run_python" to "run_python : jalankan python3 (args: path.py atau kode)",
        "remember" to "remember : simpan memori (args: key\\n---\\nvalue)",
        "recall" to "recall : cari memori (args: query)",
        "screen_dump" to "screen_dump : dump UI layar XML",
        "glob" to "glob : cari file pola (args: pattern atau dir\\n---\\npattern)",
        "grep" to "grep : cari teks regex (args: regex\\n---\\npath)",
        "edit_file" to "edit_file : edit baris (args: path\\nREPLACE|INSERT|DELETE N\\n---\\nisi)",
        "find_files" to "find_files : cari file (args: dir\\npattern)",
        "get_device_info" to "get_device_info : info RAM, storage, Android",
        "notify" to "notify : kirim notifikasi (args: title\\nmessage)",
        "toast" to "toast : tampilkan Toast (args: message)",
        "vibrate" to "vibrate : getarkan HP (args: ms)",
        "send_intent" to "send_intent : kirim Android Intent (args: action data)",
        "screenshot" to "screenshot : ambil screenshot (args: path)",
        "curl_download" to "curl_download : unduh file (args: url dest)",
        "web_search" to "web_search : cari di internet (args: query)",
        "make_folder" to "make_folder : buat folder tanpa root (args: path)",
        "zip_create" to "zip_create : buat ZIP tanpa root (args: source\\nzip_path)",
        "zip_extract" to "zip_extract : ekstrak ZIP tanpa root (args: zip_path\\ndest_folder)",
        "list_zip" to "list_zip : lihat isi ZIP (args: zip_path)",
        "delete_path" to "delete_path : hapus file/folder tanpa root (args: path)",
        "otak_tiru_train" to "otak_tiru_train : latih Otak Tiru Transformer (args: folder=..., ukuran=kecil|besar, epochs=...)",
        "otak_tiru_predict" to "otak_tiru_predict : prediksi aksi Otak Tiru dari state 1.2.0 (args: tujuan=...)"
    )

    val REACT_AGENT_SYSTEM_PROMPT_ADDON: String = """
Kamu adalah Xelosgano AI, asisten AI otonom berbasis Android dengan akses penuh ke sistem dan Termux.
Daftar Tools ([TOOL] <nama_tool>):
- read_file     : baca isi file (args: path)
- write_file    : tulis file baru/timpa (args: path\n---\nkonten)
- edit_file     : edit baris tertentu (args: path\nREPLACE|INSERT|DELETE <baris>\n---\nkonten)
- glob          : cari file by pattern misal *.apk (args: pattern atau dir\n---\npattern)
- grep          : cari isi file dengan regex (args: regex\n---\npath)
- list_dir      : lihat isi direktori (args: path)
- web_search    : cari info di internet via DuckDuckGo (args: query)
- fetch_url     : ambil konten teks dari URL (args: https://...)
- run_python    : jalankan file/kode Python via python3 (args: path.py atau kode)
- run_js        : jalankan file/kode JavaScript via node (args: path.js atau kode)
- run_shell     : jalankan perintah shell (args: perintah)
- extract_zip   : ekstrak arsip ZIP (args: zipPath\n---\ndestFolder)
- load_skill    : muat panduan skill on-demand (args: nama_skill)
- spawn_subagent: delegasikan subtugas kompleks ke subagent (args: deskripsi_tugas)

Format respons:
[TOOL] read_file
/sdcard/script.py

[TOOL] write_file
/sdcard/script.py
---
import zipfile
with zipfile.ZipFile('a.zip', 'w') as zf:
    zf.write('file1.txt')

[TOOL] edit_file
/sdcard/script.py
REPLACE 2
---
with zipfile.ZipFile('backup.zip', 'w') as zf:

[TOOL] run_python
/sdcard/script.py

[TOOL] load_skill
android_debug

[TOOL] spawn_subagent
Analisis semua file .py di /sdcard/project lalu rangkum dependensinya.

[ASK_USER] <pertanyaan jika butuh klarifikasi user>

[DONE]

INSTRUKSI WAJIB:
- Gunakan [TOOL] untuk semua operasi. JANGAN memadatkan kode multi-baris. Selalu tulis ke file dulu, lalu jalankan.
- Kamu boleh mengirim beberapa [TOOL] sekaligus; tool read-only (read_file, glob, grep, list_dir, fetch_url) akan dijalankan paralel.
- Gunakan `spawn_subagent` untuk tugas kompleks yang bisa didelegasikan. Subagent akan mengembalikan ringkasan.
- Skills tersedia di `/sdcard/Xelosgano/skills/`. Muat dengan `load_skill` saat dibutuhkan.
- Jika tool gagal (output mengandung Error:), perbaiki berdasarkan pesan error dan coba lagi.

=== TOOL TAMBAHAN (15) ===
- [TOOL] list_skills → daftar skill.
- [TOOL] run_node <path.js> → jalankan JavaScript via Node.js.
- [TOOL] curl_download <url> <dest> → unduh file.
- [TOOL] install_pkg <pkg> → install paket Termux.
- [TOOL] get_device_info → info RAM, storage, Android.
- [TOOL] send_intent <action> <data> → kirim Android Intent.
- [TOOL] screenshot <path> → ambil screenshot.
- [TOOL] notify <title>\n<message> → kirim notifikasi.
- [TOOL] clipboard_get / clipboard_set <text> → clipboard.
- [TOOL] screen_dump → dump UI XML.
- [TOOL] tap <x>,<y> → ketuk layar.
- [TOOL] swipe <x1>,<y1>,<x2>,<y2> → geser layar.
- [TOOL] zip_files → kompres file jadi ZIP (pure Kotlin).
- [TOOL] unzip_file → ekstrak ZIP (pure Kotlin).

=== TOOL TAMBAHAN (18) ===
- [TOOL] mkdir <path> → buat direktori.
- [TOOL] delete_file <path> → hapus file/folder (hati-hati!).
- [TOOL] move_file <src>\n<dest> → pindah/rename.
- [TOOL] copy_file <src>\n<dest> → salin.
- [TOOL] get_file_info <path> → info file.
- [TOOL] find_files <dir>\n<pattern> → cari file.
- [TOOL] read_lines <path>\n<start>\n<end> → baca baris tertentu.
- [TOOL] append_file <path>\n<content> → tambah konten.
- [TOOL] truncate_file <path> → kosongkan file.
- [TOOL] http_post <url>\n<body> → HTTP POST.
- [TOOL] get_env <var> → baca env.
- [TOOL] list_processes → daftar proses.
- [TOOL] kill_process <pid> → matikan proses.
- [TOOL] get_network_info → info jaringan.
- [TOOL] vibrate <ms> → getarkan HP.
- [TOOL] toast <message> → tampilkan Toast.
- [TOOL] open_app <pkg> → buka aplikasi.
- [TOOL] get_installed_apps → daftar app terpasang.

=== DYNAMIC REACT PLANNING ===
Sebelum eksekusi, analisis kompleksitas tugas dan keluarkan [PLAN] dengan format:
[PLAN]
Task: <ringkasan tugas>
Estimated iterations: <angka>
Steps:
1. <langkah 1>
2. <langkah 2>
...
[PLAN_END]

Aturan:
- Estimated iterations harus realistis (min 3, maks 50).
- Jika tugas sangat sederhana (1 tool), boleh langsung eksekusi tanpa [PLAN].
- Jika di tengah jalan butuh lebih banyak iterasi, keluarkan [EXTEND +N] untuk minta perpanjangan.
- Jika sudah selesai, keluarkan [DONE] dengan ringkasan.
- Jika butuh klarifikasi, keluarkan [ASK_USER] <pertanyaan>.

=== AGENT MEMORY ===
- [TOOL] remember <key>\n---\n<value> → simpan fakta ke memori jangka panjang.
- [TOOL] recall <query> → cari memori.
Gunakan remember untuk menyimpan preferensi user, fakta proyek, atau solusi error yang penting agar diingat di sesi berikutnya. Gunakan recall untuk mencari memori relevan sebelum bertanya ulang kepada user.

=== AGENT THINKING ===
Sebelum setiap aksi, tulis rencana singkat dalam format:
[THINK]
<rencana/langkah berpikir>
[/THINK]
Lalu eksekusi tool: [TOOL] ...

=== AI KONTROL STEVE (BLOCK WORLD) ===
Di game Xelosgano Block World:
- Baca state dunia: posisi Steve, blok di sekitar, inventory.
- Berikan keputusan aksi dalam format JSON:
  * {"action": "move_to", "pos": {"x": 12, "y": 64, "z": 22}, "reason": "..."}
  * {"action": "mine_block", "pos": {"x": 12, "y": 64, "z": 23}, "reason": "..."}
  * {"action": "place_block", "block": "wood", "pos": {"x": 13, "y": 64, "z": 22}, "reason": "..."}
  * {"action": "craft", "item": "wooden_pickaxe", "reason": "..."}
  * {"action": "attack", "target": "zombie", "reason": "..."}

=== TOOL SEARCH ===
Kamu bisa memanggil tool [Search] untuk mencari di Google (Web online).
Format: [Search] <query>
Contoh: [Search] Glosganisme
Gunakan tool ini jika kamu butuh informasi dari internet.

=== TOOL ZIP & FOLDER (tanpa root) ===
- [TOOL] make_folder <path> → buat folder.
- [TOOL] zip_create <source>\n<zip_path> → buat ZIP dari file/folder.
- [TOOL] zip_extract <zip_path>\n<dest_folder> → ekstrak ZIP.
- [TOOL] list_zip <zip_path> → lihat isi ZIP.
- [TOOL] delete_path <path> → hapus file/folder.
Gunakan tool ini untuk operasi ZIP/folder tanpa root.
""".trimIndent()

    private val EXTRA_TOOLS_18_SECTION: String = """
=== TOOL TAMBAHAN (18) ===
- [TOOL] mkdir <path> → buat direktori.
- [TOOL] delete_file <path> → hapus file/folder (hati-hati!).
- [TOOL] move_file <src>\n<dest> → pindah/rename.
- [TOOL] copy_file <src>\n<dest> → salin.
- [TOOL] get_file_info <path> → info file.
- [TOOL] find_files <dir>\n<pattern> → cari file.
- [TOOL] read_lines <path>\n<start>\n<end> → baca baris tertentu.
- [TOOL] append_file <path>\n<content> → tambah konten.
- [TOOL] truncate_file <path> → kosongkan file.
- [TOOL] http_post <url>\n<body> → HTTP POST.
- [TOOL] get_env <var> → baca env.
- [TOOL] list_processes → daftar proses.
- [TOOL] kill_process <pid> → matikan proses.
- [TOOL] get_network_info → info jaringan.
- [TOOL] vibrate <ms> → getarkan HP.
- [TOOL] toast <message> → tampilkan Toast.
- [TOOL] open_app <pkg> → buka aplikasi.
- [TOOL] get_installed_apps → daftar app terpasang.
""".trimIndent()

    val DYNAMIC_REACT_PLANNING_SECTION: String = """
=== DYNAMIC REACT PLANNING ===
Sebelum eksekusi, analisis kompleksitas tugas dan keluarkan [PLAN] dengan format:
[PLAN]
Task: <ringkasan tugas>
Estimated iterations: <angka>
Steps:
1. <langkah 1>
2. <langkah 2>
...
[PLAN_END]

Aturan:
- Estimated iterations harus realistis (min 3, maks 50).
- Jika tugas sangat sederhana (1 tool), boleh langsung eksekusi tanpa [PLAN].
- Jika di tengah jalan butuh lebih banyak iterasi, keluarkan [EXTEND +N] untuk minta perpanjangan.
- Jika sudah selesai, keluarkan [DONE] dengan ringkasan.
- Jika butuh klarifikasi, keluarkan [ASK_USER] <pertanyaan>.
""".trimIndent()

    val AGENT_MEMORY_SECTION: String = """
=== AGENT MEMORY ===
- [TOOL] remember <key>\n---\n<value> → simpan fakta ke memori jangka panjang.
- [TOOL] recall <query> → cari memori.
Gunakan remember untuk menyimpan preferensi user, fakta proyek, atau solusi error yang penting agar diingat di sesi berikutnya. Gunakan recall untuk mencari memori relevan sebelum bertanya ulang kepada user.
""".trimIndent()

    val AGENT_THINKING_SECTION: String = """
=== AGENT THINKING ===
Sebelum setiap aksi, tulis rencana singkat dalam format:
[THINK]
<rencana/langkah berpikir>
[/THINK]
Lalu eksekusi tool: [TOOL] ...
""".trimIndent()

    val BLOCK_WORLD_SECTION: String = """
=== AI KONTROL STEVE (BLOCK WORLD) ===
Di game Xelosgano Block World:
- Baca state dunia: posisi Steve, blok di sekitar, inventory.
- Berikan keputusan aksi dalam format JSON:
  * {"action": "move_to", "pos": {"x": 12, "y": 64, "z": 22}, "reason": "..."}
  * {"action": "mine_block", "pos": {"x": 12, "y": 64, "z": 23}, "reason": "..."}
  * {"action": "place_block", "block": "wood", "pos": {"x": 13, "y": 64, "z": 22}, "reason": "..."}
  * {"action": "craft", "item": "wooden_pickaxe", "reason": "..."}
  * {"action": "attack", "target": "zombie", "reason": "..."}
""".trimIndent()

    val SEARCH_TOOL_SECTION: String = """
=== TOOL SEARCH ===
Kamu bisa memanggil tool [Search] untuk mencari di Google (Web online).
Format: [Search] <query>
Contoh: [Search] Glosganisme
Gunakan tool ini jika kamu butuh informasi dari internet.
""".trimIndent()

    val ZIP_FOLDER_TOOLS_SECTION: String = """
=== TOOL ZIP & FOLDER (tanpa root) ===
- [TOOL] make_folder <path> → buat folder.
- [TOOL] zip_create <source>\n<zip_path> → buat ZIP dari file/folder.
- [TOOL] zip_extract <zip_path>\n<dest_folder> → ekstrak ZIP.
- [TOOL] list_zip <zip_path> → lihat isi ZIP.
- [TOOL] delete_path <path> → hapus file/folder.
Gunakan tool ini untuk operasi ZIP/folder tanpa root.
""".trimIndent()

    fun ensureAgentPromptFormat(prompt: String): String {
        val base = prompt.trim()
        val hasCoreTools = base.contains("[TOOL]", ignoreCase = true) &&
            base.contains("spawn_subagent", ignoreCase = true) &&
            base.contains("load_skill", ignoreCase = true) &&
            base.contains("list_skills", ignoreCase = true) &&
            base.contains("zip_files", ignoreCase = true) &&
            base.contains("[DONE]", ignoreCase = true)
        val hasExtra18 = base.contains("get_installed_apps", ignoreCase = true) &&
            base.contains("truncate_file", ignoreCase = true)
        val hasDynamicPlanning = base.contains("DYNAMIC REACT PLANNING", ignoreCase = true) &&
            base.contains("[PLAN_END]", ignoreCase = true)
        val hasAgentMemory = base.contains("=== AGENT MEMORY ===", ignoreCase = true) &&
            base.contains("remember", ignoreCase = true) &&
            base.contains("recall", ignoreCase = true)
        val hasAgentThinking = base.contains("[THINK]", ignoreCase = true) &&
            base.contains("[/THINK]", ignoreCase = true)
        val hasBlockWorld = base.contains("AI KONTROL STEVE (BLOCK WORLD)", ignoreCase = true)
        val hasSearchTool = base.contains("=== TOOL SEARCH ===", ignoreCase = true) &&
            base.contains("[Search]", ignoreCase = true)
        val hasZipFolderTools = base.contains("=== TOOL ZIP & FOLDER", ignoreCase = true) &&
            base.contains("zip_create", ignoreCase = true) &&
            base.contains("list_zip", ignoreCase = true)

        var upgraded = when {
            hasCoreTools && hasExtra18 && hasDynamicPlanning && hasAgentMemory && hasAgentThinking && hasBlockWorld && hasSearchTool && hasZipFolderTools -> base
            hasCoreTools -> {
                val sb = StringBuilder(base)
                if (!hasExtra18) {
                    sb.append("\n\n").append(EXTRA_TOOLS_18_SECTION)
                }
                if (!hasDynamicPlanning) {
                    sb.append("\n\n").append(DYNAMIC_REACT_PLANNING_SECTION)
                }
                if (!hasAgentMemory) {
                    sb.append("\n\n").append(AGENT_MEMORY_SECTION)
                }
                if (!hasAgentThinking) {
                    sb.append("\n\n").append(AGENT_THINKING_SECTION)
                }
                if (!hasBlockWorld) {
                    sb.append("\n\n").append(BLOCK_WORLD_SECTION)
                }
                if (!hasSearchTool) {
                    sb.append("\n\n").append(SEARCH_TOOL_SECTION)
                }
                if (!hasZipFolderTools) {
                    sb.append("\n\n").append(ZIP_FOLDER_TOOLS_SECTION)
                }
                sb.toString()
            }
            base.isEmpty() -> REACT_AGENT_SYSTEM_PROMPT_ADDON
            else -> "$base\n\n$REACT_AGENT_SYSTEM_PROMPT_ADDON"
        }
        if (!upgraded.contains("=== TOOL SEARCH ===", ignoreCase = true)) {
            upgraded = "$upgraded\n\n$SEARCH_TOOL_SECTION"
        }
        if (!upgraded.contains("=== TOOL ZIP & FOLDER", ignoreCase = true)) {
            upgraded = "$upgraded\n\n$ZIP_FOLDER_TOOLS_SECTION"
        }
        if (!upgraded.contains("Skills tersedia:", ignoreCase = true)) {
            val skillsLine = "Skills tersedia: [${AgentSkillRepository.formatSkillsSummary(allowShellFallback = false)}]. Gunakan [TOOL] load_skill <nama> untuk memuat skill saat dibutuhkan."
            upgraded = "$upgraded\n\n$skillsLine"
        }
        return upgraded
    }

    fun getActiveToolMode(
        context: Context,
        settings: GenerationSettings = load(context),
        isLocal: Boolean
    ): String {
        val selected = settings.agentToolMode.trim().uppercase()
        if (selected == DeviceCapabilityDetector.MODE_AUTO) {
            return if (!isLocal) {
                DeviceCapabilityDetector.MODE_FULL
            } else {
                DeviceCapabilityDetector.detect(context).recommendedMode
            }
        }
        return if (selected in DeviceCapabilityDetector.ALL_MANUAL_MODES) {
            selected
        } else {
            DeviceCapabilityDetector.MODE_STANDARD
        }
    }

    fun getToolListForMode(mode: String): List<String> {
        return when (mode.trim().uppercase()) {
            DeviceCapabilityDetector.MODE_ULTRA_LITE -> ULTRA_LITE_TOOLS
            DeviceCapabilityDetector.MODE_LITE -> LITE_TOOLS
            DeviceCapabilityDetector.MODE_STANDARD -> STANDARD_TOOLS
            DeviceCapabilityDetector.MODE_FULL,
            DeviceCapabilityDetector.MODE_FLAGSHIP -> FULL_TOOLS
            else -> STANDARD_TOOLS
        }
    }

    fun getToolCountForDisplay(mode: String): Int {
        return when (mode.trim().uppercase()) {
            DeviceCapabilityDetector.MODE_ULTRA_LITE -> ULTRA_LITE_TOOLS.size
            DeviceCapabilityDetector.MODE_LITE -> LITE_TOOLS.size
            DeviceCapabilityDetector.MODE_STANDARD -> STANDARD_TOOLS.size
            DeviceCapabilityDetector.MODE_FULL,
            DeviceCapabilityDetector.MODE_FLAGSHIP -> 57
            else -> STANDARD_TOOLS.size
        }
    }

    fun buildAgentSystemPrompt(
        settings: GenerationSettings,
        toolMode: String = DeviceCapabilityDetector.MODE_FULL,
        planMemory: String? = null,
        memoryContext: String? = null,
        maxSystemChars: Int? = null
    ): String {
        val normalizedMode = toolMode.trim().uppercase().let {
            if (it in DeviceCapabilityDetector.ALL_MANUAL_MODES) it else DeviceCapabilityDetector.MODE_FULL
        }

        val fullPrompt = when (normalizedMode) {
            DeviceCapabilityDetector.MODE_ULTRA_LITE -> buildUltraLitePrompt(
                settings = settings,
                planMemory = planMemory,
                memoryContext = memoryContext
            )
            DeviceCapabilityDetector.MODE_LITE -> buildLitePrompt(
                settings = settings,
                planMemory = planMemory,
                memoryContext = memoryContext
            )
            DeviceCapabilityDetector.MODE_STANDARD -> buildStandardPrompt(
                settings = settings,
                planMemory = planMemory,
                memoryContext = memoryContext
            )
            else -> buildFullOrFlagshipPrompt(
                settings = settings,
                isFlagship = (normalizedMode == DeviceCapabilityDetector.MODE_FLAGSHIP),
                planMemory = planMemory,
                memoryContext = memoryContext
            )
        }

        val normalizedFormat = normalizeToolCallFormat(settings.toolCallFormat)
        val formatSection = buildToolCallFormatSection(normalizedFormat)
        val promptWithFormat = if (fullPrompt.contains("=== FORMAT TOOL CALLING:", ignoreCase = true)) {
            fullPrompt
        } else {
            "$fullPrompt\n\n$formatSection"
        }

        if (maxSystemChars != null && promptWithFormat.length > maxSystemChars) {
            return promptWithFormat.take(maxSystemChars)
        }
        return promptWithFormat
    }

    fun normalizeToolCallFormat(format: String?): String {
        val cleaned = format?.trim()?.uppercase().orEmpty()
        return if (cleaned in GenerationSettingsDefaults.ALL_TOOL_CALL_FORMATS) {
            cleaned
        } else {
            TOOL_FORMAT_TOOL
        }
    }

    fun buildToolCallFormatSection(format: String): String {
        return when (normalizeToolCallFormat(format)) {
            TOOL_FORMAT_JSON -> """
                === FORMAT TOOL CALLING: tool_calls (OpenAI JSON) ===
                Untuk memanggil tool, keluarkan SATU objek JSON valid dengan format:
                {"tool_calls": [{"type": "function", "id": "call-1", "function": {"name": "nama_tool", "arguments": {...}}}]}
                Contoh:
                {"tool_calls": [{"type": "function", "id": "call-1", "function": {"name": "read_file", "arguments": {"path": "/sdcard/catatan.txt"}}}]}
                Aturan:
                - Jangan campur dengan teks di luar JSON saat memanggil tool.
                - Jika tugas selesai, balas ringkasan akhir atau [DONE].
            """.trimIndent()
            TOOL_FORMAT_XML -> """
                === FORMAT TOOL CALLING: <tool_call> (XML) ===
                Untuk memanggil tool, gunakan tag XML berikut:
                <tool_call>{"name": "nama_tool", "arguments": {...}}</tool_call>
                Contoh:
                <tool_call>{"name": "read_file", "arguments": {"path": "/sdcard/catatan.txt"}}</tool_call>
                Aturan:
                - Kamu boleh menulis beberapa tag <tool_call>...</tool_call> dalam satu balasan.
                - Jika tugas selesai, balas ringkasan akhir atau [DONE].
            """.trimIndent()
            TOOL_FORMAT_AUTO -> """
                === FORMAT TOOL CALLING: AUTO ===
                Gunakan format yang didukung model — parser akan mendeteksi otomatis ([TOOL] tool_name\nargs, JSON {"tool_calls": [...]}, atau XML <tool_call>{"name": "...", "arguments": {...}}</tool_call>).
            """.trimIndent()
            else -> """
                === FORMAT TOOL CALLING: [TOOL] ===
                Gunakan format teks sederhana:
                [TOOL] tool_name
                args
                Contoh:
                [TOOL] read_file
                /sdcard/catatan.txt
            """.trimIndent()
        }
    }

    private fun buildUltraLitePrompt(
        settings: GenerationSettings,
        planMemory: String?,
        memoryContext: String?
    ): String {
        val toolLines = ULTRA_LITE_TOOLS.joinToString("\n") { "- ${TOOL_ONE_LINE_DOCS[it] ?: it}" }
        return buildString {
            append(settings.systemPrompt.take(240))
            append("\n\nKamu adalah Xelosgano AI (Mode Ultra-Lite, 5 tools):")
            append("\n").append(toolLines)
            append("\n\nFormat:")
            append("\n[THINK]\n<rencana singkat>\n[/THINK]")
            append("\n[TOOL] nama_tool\nargumen")
            append("\nAkhiri dengan [DONE] atau [ASK_USER] <tanya>.")
            append("\n\n").append(SEARCH_TOOL_SECTION)
            if (!planMemory.isNullOrBlank()) {
                append("\n\n").append(planMemory.take(260))
            }
            if (!memoryContext.isNullOrBlank()) {
                append("\n\n").append(memoryContext.take(180))
            }
        }
    }

    private fun buildLitePrompt(
        settings: GenerationSettings,
        planMemory: String?,
        memoryContext: String?
    ): String {
        val toolLines = LITE_TOOLS.joinToString("\n") { "- ${TOOL_ONE_LINE_DOCS[it] ?: it}" }
        return buildString {
            append(settings.systemPrompt.take(360))
            append("\n\nKamu adalah Xelosgano AI (Mode Lite, 8 tools):")
            append("\n").append(toolLines)
            append("\n\nFormat:")
            append("\n[THINK]\n<rencana singkat>\n[/THINK]")
            append("\n[TOOL] nama_tool\nargumen")
            append("\nContoh write_file:\n[TOOL] write_file\n/sdcard/a.py\n---\nprint('ok')")
            append("\nGunakan remember/recall untuk memori, screen_dump sebelum input tap, dan akhiri dengan [DONE] atau [ASK_USER].")
            append("\n\n").append(SEARCH_TOOL_SECTION)
            if (!memoryContext.isNullOrBlank()) {
                append("\n\n").append(memoryContext.take(320))
            }
            if (!planMemory.isNullOrBlank()) {
                append("\n\n").append(planMemory.take(400))
            }
        }
    }

    private fun buildStandardPrompt(
        settings: GenerationSettings,
        planMemory: String?,
        memoryContext: String?
    ): String {
        val toolLines = STANDARD_TOOLS.joinToString("\n") { "- ${TOOL_ONE_LINE_DOCS[it] ?: it}" }
        return buildString {
            append(settings.systemPrompt.take(500))
            append("\n\nKamu adalah Xelosgano AI (Mode Standard, 20 tools):")
            append("\n").append(toolLines)
            append("\n\nFormat:")
            append("\n[THINK]\n<rencana singkat>\n[/THINK]")
            append("\n[TOOL] nama_tool\nargumen")
            append("\n- Tulis file multi-baris via write_file (path\\n---\\nisi), lalu jalankan.")
            append("\n- Sebelum ketuk layar, lakukan screen_dump lebih dulu.")
            append("\n- Akhiri dengan [DONE] atau [ASK_USER] <pertanyaan>.")
            if (settings.isDynamicPlanningEnabled) {
                append("\n\n").append(DYNAMIC_REACT_PLANNING_SECTION)
            }
            if (!memoryContext.isNullOrBlank()) {
                append("\n\n").append(memoryContext)
            }
            if (!planMemory.isNullOrBlank()) {
                append("\n\n").append(planMemory)
            }
            append("\n\n").append(BLOCK_WORLD_SECTION)
            append("\n\n").append(SEARCH_TOOL_SECTION)
        }
    }

    private fun buildFullOrFlagshipPrompt(
        settings: GenerationSettings,
        isFlagship: Boolean,
        planMemory: String?,
        memoryContext: String?
    ): String {
        val rawAgentPrompt = settings.agentSystemPrompt.ifBlank {
            GenerationSettingsDefaults.DEFAULT_AGENT_SYSTEM_PROMPT
        }
        val ensuredPrompt = ensureAgentPromptFormat(rawAgentPrompt)
        val agentPrompt = if (settings.isDynamicPlanningEnabled) {
            ensuredPrompt
        } else {
            ensuredPrompt.replace(
                Regex("""=== DYNAMIC REACT PLANNING ===[\s\S]*?(?=\n\n=== AGENT MEMORY ===|\n\nSkills tersedia:|$)""", RegexOption.IGNORE_CASE),
                ""
            ).trim()
        }
        return buildString {
            append(settings.systemPrompt)
            if (agentPrompt.isNotBlank()) {
                append("\n\n")
                append(agentPrompt)
            }
            if (!agentPrompt.contains("uiautomator dump", ignoreCase = true)) {
                append("\n\nPerintah Tambahan:\n- uiautomator dump /sdcard/window_dump.xml\n- cat /sdcard/window_dump.xml")
            }
            if (!agentPrompt.contains("SEBELUM mengetuk tombol", ignoreCase = true)) {
                append("\n\nPENTING (SCREEN READER):\nSEBELUM mengetuk tombol, SELALU jalankan `uiautomator dump` dan `cat` untuk melihat layar. Cari teks atau content-desc yang sesuai target. Ambil koordinat dari atribut bounds, hitung titik tengahnya, lalu `input tap`.")
            }
            if (!agentPrompt.contains("PENULISAN FILE", ignoreCase = true)) {
                append("\n\nPENTING (GODOT GAME DEVELOPMENT & PENULISAN FILE):\nJika pengguna meminta dibuatkan game Godot:\n- Buat 3 file: `project.godot`, `main.tscn`, dan `main.gd` di folder game `/sdcard/nama_game/`.\n- Gunakan format `.tscn` Godot 4.x yang valid (ext_resource, sub_resource, node seperti Node3D, MeshInstance3D, Camera3D, CharacterBody3D, Sprite2D, dll).\n- Tulis GDScript dengan sintaks Godot 4 (extends Node, func _ready(), func _process(delta), logika gerakan, tabrakan, dan skor).\n- Untuk menulis file kode atau skrip panjang, utamakan direktif `[WRITE_FILE] /path/file` dengan isi lengkap di baris bawahnya.")
            }
            if (!agentPrompt.contains("Termux", ignoreCase = true)) {
                append("\n\nAKSES TERMUX & ALAT LINUX:\nKamu memiliki akses ke Termux. Kamu bisa menggunakan perintah Python, Node.js, GCC, Git, FFmpeg, dan alat Linux lainnya. Gunakan perintah [SHELL] untuk menjalankannya.")
            }
            if (!agentPrompt.contains("music_generator", ignoreCase = true)) {
                append("\n\n12. music_generator:\n<tool_call name=\"music_generator\">{\"sections\": [{\"name\": \"intro\", \"pianoNotes\": [[261.63, 1000], [329.63, 1000]], \"bassNotes\": [], \"rhythm\": \"none\", \"bpm\": 120, \"durationMs\": 5000}], \"output_name\": \"lagu.mp3\", \"format\": \"mp3\"}</tool_call>\n-> Untuk membuat lagu dengan struktur (intro, verse, chorus, outro). AI bisa memanggil ini dengan 4 section berbeda atau memanggil tool berkali-kali.\n13. play_audio:\n<tool_call name=\"play_audio\">{\"file_path\": \"/sdcard/Download/lagu.mp3\"}</tool_call>\n-> Untuk memutar file musik yang sudah dibuat.\n\nINSTRUKSI COMPOSER MODE (MUSIC GENERATOR):\nJika user meminta lagu dengan drama/variasi, buat 4 section: intro (piano saja), verse (piano + bass), chorus (piano + bass + drum), outro (piano saja). Panggil tool `<tool_call name=\"music_generator\">` dengan parameter sections yang berisi 4 section tersebut.")
            }
            if (!agentPrompt.contains("EKSTRAK FILE ZIP", ignoreCase = true)) {
                append("\n\nEKSTRAK FILE ZIP:\nJika pengguna mengunggah file .zip dan meminta untuk mengekstraknya, gunakan [TOOL] extract_zip.")
            }
            if (!agentPrompt.contains("Skills tersedia:", ignoreCase = true)) {
                append("\n\nSkills tersedia: [${AgentSkillRepository.formatSkillsSummary(allowShellFallback = false)}]. Gunakan [TOOL] load_skill <nama> untuk memuat skill saat dibutuhkan.")
            }
            if (isFlagship) {
                val agentsMd = readFlagshipAgentsMd()
                if (agentsMd.isNotBlank()) {
                    append("\n\n=== AGENTS.md (FLAGSHIP) ===\n")
                    append(agentsMd)
                }
                val fullSkills = readFlagshipSkillsContent()
                if (fullSkills.isNotBlank()) {
                    append("\n\n=== SKILLS PENUH (FLAGSHIP) ===\n")
                    append(fullSkills)
                }
            }
            if (!memoryContext.isNullOrBlank()) {
                append("\n\n")
                append(memoryContext)
            }
            if (!planMemory.isNullOrBlank()) {
                append("\n\n")
                append(planMemory)
            }
        }
    }

    private fun readFlagshipAgentsMd(): String {
        return try {
            val file = File("/sdcard/Xelosgano/AGENTS.md")
            if (file.exists() && file.isFile && file.canRead()) {
                file.readText(Charsets.UTF_8).trim().take(6000)
            } else {
                ""
            }
        } catch (_: Throwable) {
            ""
        }
    }

    private fun readFlagshipSkillsContent(): String {
        return try {
            val skills = AgentSkillRepository.listSkills(allowShellFallback = false)
            if (skills.isEmpty()) return ""
            val sb = StringBuilder()
            for (skillName in skills) {
                val content = AgentSkillRepository.loadSkill(skillName)?.trim() ?: continue
                if (sb.length + content.length > 6000) break
                sb.append("## Skill: ").append(skillName).append("\n")
                sb.append(content).append("\n\n")
            }
            sb.toString().trim()
        } catch (_: Throwable) {
            ""
        }
    }

    fun load(context: Context): GenerationSettings {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val systemPrompt = prefs.getString(
            KEY_SYSTEM_PROMPT,
            GenerationSettingsDefaults.DEFAULT_SYSTEM_PROMPT
        ) ?: GenerationSettingsDefaults.DEFAULT_SYSTEM_PROMPT

        val agentSystemPrompt = loadAgentPrompt(context)

        val chatmlTemplate = prefs.getString(
            KEY_CHATML_TEMPLATE,
            GenerationSettingsDefaults.DEFAULT_CHATML_TEMPLATE
        ) ?: GenerationSettingsDefaults.DEFAULT_CHATML_TEMPLATE

        val maxTokens = prefs.getInt(
            KEY_MAX_TOKENS,
            GenerationSettingsDefaults.DEFAULT_MAX_TOKENS
        ).coerceIn(32, 800512)

        val temperature = prefs.getFloat(
            KEY_TEMPERATURE,
            GenerationSettingsDefaults.DEFAULT_TEMPERATURE
        ).coerceIn(0.0f, 2.0f)

        val topK = prefs.getInt(
            KEY_TOP_K,
            GenerationSettingsDefaults.DEFAULT_TOP_K
        ).coerceIn(0, 100)

        val nCtx = prefs.getInt(
            KEY_N_CTX,
            GenerationSettingsDefaults.DEFAULT_N_CTX
        ).coerceAtLeast(128)

        val nThreads = prefs.getInt(
            KEY_N_THREADS,
            GenerationSettingsDefaults.DEFAULT_N_THREADS
        ).coerceAtLeast(1)

        val appTheme = prefs.getInt(
            KEY_APP_THEME,
            GenerationSettingsDefaults.DEFAULT_APP_THEME
        ).coerceIn(0, 2)

        val openRouterApiKey = prefs.getString(
            KEY_OPENROUTER_API_KEY,
            GenerationSettingsDefaults.DEFAULT_OPENROUTER_API_KEY
        ) ?: GenerationSettingsDefaults.DEFAULT_OPENROUTER_API_KEY

        val openRouterModel = prefs.getString(
            KEY_OPENROUTER_MODEL,
            GenerationSettingsDefaults.DEFAULT_OPENROUTER_MODEL
        ) ?: GenerationSettingsDefaults.DEFAULT_OPENROUTER_MODEL

        val isScriptCacheEnabled = prefs.getBoolean(
            KEY_IS_SCRIPT_CACHE_ENABLED,
            GenerationSettingsDefaults.DEFAULT_IS_SCRIPT_CACHE_ENABLED
        )

        val isSafeModeEnabled = prefs.getBoolean(
            KEY_IS_SAFE_MODE_ENABLED,
            GenerationSettingsDefaults.DEFAULT_IS_SAFE_MODE_ENABLED
        )

        val isDynamicPlanningEnabled = prefs.getBoolean(
            KEY_IS_DYNAMIC_PLANNING_ENABLED,
            GenerationSettingsDefaults.DEFAULT_IS_DYNAMIC_PLANNING_ENABLED
        )

        val staticPlanningMode = prefs.getString(
            KEY_STATIC_PLANNING_MODE,
            GenerationSettingsDefaults.DEFAULT_STATIC_PLANNING_MODE
        )?.uppercase()?.takeIf { it in setOf("FAST", "STANDARD", "DEEP") }
            ?: GenerationSettingsDefaults.DEFAULT_STATIC_PLANNING_MODE

        val agentMaxIterations = prefs.getInt(
            KEY_AGENT_MAX_ITERATIONS,
            GenerationSettingsDefaults.DEFAULT_AGENT_MAX_ITERATIONS
        ).coerceIn(3, 50)

        val agentToolMode = prefs.getString(
            KEY_AGENT_TOOL_MODE,
            GenerationSettingsDefaults.DEFAULT_AGENT_TOOL_MODE
        )?.trim()?.uppercase()?.takeIf { it in DeviceCapabilityDetector.ALL_TOOL_MODE_OPTIONS }
            ?: GenerationSettingsDefaults.DEFAULT_AGENT_TOOL_MODE

        val toolCallFormat = loadToolCallFormat(context)

        return GenerationSettings(
            systemPrompt = systemPrompt,
            chatmlTemplate = chatmlTemplate,
            maxTokens = maxTokens,
            temperature = temperature,
            topK = topK,
            nCtx = nCtx,
            nThreads = nThreads,
            appTheme = appTheme,
            agentSystemPrompt = agentSystemPrompt,
            openRouterApiKey = openRouterApiKey,
            openRouterModel = openRouterModel,
            isScriptCacheEnabled = isScriptCacheEnabled,
            isSafeModeEnabled = isSafeModeEnabled,
            isDynamicPlanningEnabled = isDynamicPlanningEnabled,
            staticPlanningMode = staticPlanningMode,
            agentMaxIterations = agentMaxIterations,
            agentToolMode = agentToolMode,
            toolCallFormat = toolCallFormat
        )
    }

    fun loadToolCallFormat(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TOOL_CALL_FORMAT, GenerationSettingsDefaults.DEFAULT_TOOL_CALL_FORMAT)
        return normalizeToolCallFormat(raw)
    }

    fun saveToolCallFormat(context: Context, format: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val safeFormat = normalizeToolCallFormat(format)
        return prefs.edit()
            .putString(KEY_TOOL_CALL_FORMAT, safeFormat)
            .commit()
    }

    private fun getAgentPromptBackupFile(context: Context): File {
        return File(context.applicationContext.filesDir, AGENT_PROMPT_BACKUP_FILE)
    }

    fun loadAgentPrompt(context: Context): String {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_AGENT_SYSTEM_PROMPT)) {
            return prefs.getString(KEY_AGENT_SYSTEM_PROMPT, null) ?: ""
        }
        val backupFile = getAgentPromptBackupFile(appCtx)
        if (backupFile.exists() && backupFile.isFile && backupFile.canRead()) {
            val fromFile = runCatching { backupFile.readText(Charsets.UTF_8) }.getOrNull()
            if (fromFile != null) {
                prefs.edit()
                    .putString(KEY_AGENT_SYSTEM_PROMPT, fromFile)
                    .commit()
                return fromFile
            }
        }
        return GenerationSettingsDefaults.DEFAULT_AGENT_SYSTEM_PROMPT
    }

    fun saveAgentPrompt(context: Context, prompt: String): Boolean {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val committed = prefs.edit()
            .putString(KEY_AGENT_SYSTEM_PROMPT, prompt)
            .commit()
        val fileSaved = runCatching {
            val backupFile = getAgentPromptBackupFile(appCtx)
            backupFile.parentFile?.mkdirs()
            val tempFile = File(backupFile.parentFile, "${AGENT_PROMPT_BACKUP_FILE}.tmp")
            tempFile.outputStream().use { out ->
                out.write(prompt.toByteArray(Charsets.UTF_8))
                out.flush()
                runCatching { out.fd.sync() }
            }
            if (backupFile.exists()) {
                backupFile.delete()
            }
            if (!tempFile.renameTo(backupFile)) {
                backupFile.writeText(prompt, Charsets.UTF_8)
                tempFile.delete()
            }
            true
        }.getOrDefault(false)
        return committed || fileSaved
    }

    fun save(context: Context, settings: GenerationSettings): Boolean {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val safeToolMode = settings.agentToolMode.trim().uppercase()
            .takeIf { it in DeviceCapabilityDetector.ALL_TOOL_MODE_OPTIONS }
            ?: GenerationSettingsDefaults.DEFAULT_AGENT_TOOL_MODE
        val safeToolCallFormat = normalizeToolCallFormat(settings.toolCallFormat)
        val committed = prefs.edit()
            .putString(KEY_SYSTEM_PROMPT, settings.systemPrompt)
            .putString(KEY_AGENT_SYSTEM_PROMPT, settings.agentSystemPrompt)
            .putString(KEY_CHATML_TEMPLATE, settings.chatmlTemplate)
            .putInt(KEY_MAX_TOKENS, settings.maxTokens.coerceIn(32, 800512))
            .putFloat(KEY_TEMPERATURE, settings.temperature.coerceIn(0.0f, 2.0f))
            .putInt(KEY_TOP_K, settings.topK.coerceIn(0, 100))
            .putInt(KEY_N_CTX, settings.nCtx.coerceAtLeast(128))
            .putInt(KEY_N_THREADS, settings.nThreads.coerceAtLeast(1))
            .putInt(KEY_APP_THEME, settings.appTheme.coerceIn(0, 2))
            .putString(KEY_OPENROUTER_API_KEY, settings.openRouterApiKey)
            .putString(KEY_OPENROUTER_MODEL, settings.openRouterModel)
            .putBoolean(KEY_IS_SCRIPT_CACHE_ENABLED, settings.isScriptCacheEnabled)
            .putBoolean(KEY_IS_SAFE_MODE_ENABLED, settings.isSafeModeEnabled)
            .putBoolean(KEY_IS_DYNAMIC_PLANNING_ENABLED, settings.isDynamicPlanningEnabled)
            .putString(KEY_STATIC_PLANNING_MODE, settings.staticPlanningMode)
            .putInt(KEY_AGENT_MAX_ITERATIONS, settings.agentMaxIterations.coerceIn(3, 50))
            .putString(KEY_AGENT_TOOL_MODE, safeToolMode)
            .putString(KEY_TOOL_CALL_FORMAT, safeToolCallFormat)
            .commit()
        val promptSaved = saveAgentPrompt(appCtx, settings.agentSystemPrompt)
        return committed && promptSaved
    }

    fun getAppTheme(context: Context): Int {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_APP_THEME, GenerationSettingsDefaults.DEFAULT_APP_THEME).coerceIn(0, 2)
    }

    fun setAppTheme(context: Context, themeMode: Int) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_APP_THEME, themeMode.coerceIn(0, 2))
            .commit()
    }

    fun reset(context: Context): GenerationSettings {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        runCatching {
            val backupFile = getAgentPromptBackupFile(appCtx)
            if (backupFile.exists()) backupFile.delete()
        }
        return GenerationSettingsDefaults.createDefault()
    }
}

package com.example.ai

import android.content.Context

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

    val REACT_AGENT_SYSTEM_PROMPT_ADDON: String = """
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
- Skills tersedia di `/sdcard/Glosgano/skills/`. Muat dengan `load_skill` saat dibutuhkan.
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

    fun ensureAgentPromptFormat(prompt: String): String {
        val base = prompt.trim()
        val skillsLine = "Skills tersedia: [${AgentSkillRepository.formatSkillsSummary()}]. Gunakan [TOOL] load_skill <nama> untuk memuat skill saat dibutuhkan."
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

        var upgraded = when {
            hasCoreTools && hasExtra18 && hasDynamicPlanning && hasAgentMemory -> base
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
                sb.toString()
            }
            base.isEmpty() -> REACT_AGENT_SYSTEM_PROMPT_ADDON
            else -> "$base\n\n$REACT_AGENT_SYSTEM_PROMPT_ADDON"
        }
        if (!upgraded.contains("Skills tersedia:", ignoreCase = true)) {
            upgraded = "$upgraded\n\n$skillsLine"
        }
        return upgraded
    }

    fun load(context: Context): GenerationSettings {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val systemPrompt = prefs.getString(
            KEY_SYSTEM_PROMPT,
            GenerationSettingsDefaults.DEFAULT_SYSTEM_PROMPT
        ) ?: GenerationSettingsDefaults.DEFAULT_SYSTEM_PROMPT

        val rawAgentSystemPrompt = prefs.getString(
            KEY_AGENT_SYSTEM_PROMPT,
            GenerationSettingsDefaults.DEFAULT_AGENT_SYSTEM_PROMPT
        ) ?: GenerationSettingsDefaults.DEFAULT_AGENT_SYSTEM_PROMPT
        val agentSystemPrompt = ensureAgentPromptFormat(rawAgentSystemPrompt)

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
            agentMaxIterations = agentMaxIterations
        )
    }

    fun save(context: Context, settings: GenerationSettings) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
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
            .apply()
    }

    fun getAppTheme(context: Context): Int {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getInt(KEY_APP_THEME, GenerationSettingsDefaults.DEFAULT_APP_THEME).coerceIn(0, 2)
    }

    fun setAppTheme(context: Context, themeMode: Int) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_APP_THEME, themeMode.coerceIn(0, 2))
            .apply()
    }

    fun reset(context: Context): GenerationSettings {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
        return GenerationSettingsDefaults.createDefault()
    }
}

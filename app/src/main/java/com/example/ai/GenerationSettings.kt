package com.example.ai

import android.content.Context

enum class AgentPlanningMode(val label: String, val maxIterations: Int) {
    FAST("FAST (5 iterasi)", 5),
    STANDARD("STANDARD (10 iterasi)", 10),
    DEEP("DEEP (20 iterasi)", 20)
}

data class GenerationSettings(
    val systemPrompt: String,
    val chatmlTemplate: String,
    val maxTokens: Int,
    val temperature: Float,
    val topK: Int,
    val nCtx: Int = 2048,
    val nThreads: Int = 4,
    val appTheme: Int = 0, // 0 = System Default, 1 = Light, 2 = Dark
    val agentSystemPrompt: String = GenerationSettingsDefaults.DEFAULT_AGENT_SYSTEM_PROMPT,
    val openRouterApiKey: String = GenerationSettingsDefaults.DEFAULT_OPENROUTER_API_KEY,
    val openRouterModel: String = GenerationSettingsDefaults.DEFAULT_OPENROUTER_MODEL,
    val isScriptCacheEnabled: Boolean = GenerationSettingsDefaults.DEFAULT_IS_SCRIPT_CACHE_ENABLED,
    val isSafeModeEnabled: Boolean = GenerationSettingsDefaults.DEFAULT_IS_SAFE_MODE_ENABLED,
    val isDynamicPlanningEnabled: Boolean = GenerationSettingsDefaults.DEFAULT_IS_DYNAMIC_PLANNING_ENABLED,
    val staticPlanningMode: String = GenerationSettingsDefaults.DEFAULT_STATIC_PLANNING_MODE,
    val agentMaxIterations: Int = GenerationSettingsDefaults.DEFAULT_AGENT_MAX_ITERATIONS,
    val agentToolMode: String = GenerationSettingsDefaults.DEFAULT_AGENT_TOOL_MODE,
    val toolCallFormat: String = GenerationSettingsDefaults.DEFAULT_TOOL_CALL_FORMAT
) {
    fun resolveStaticMaxIterations(): Int {
        return when (staticPlanningMode.uppercase()) {
            "FAST" -> AgentPlanningMode.FAST.maxIterations
            "DEEP" -> AgentPlanningMode.DEEP.maxIterations
            else -> AgentPlanningMode.STANDARD.maxIterations
        }
    }

    fun getActiveToolMode(context: Context, isLocal: Boolean): String {
        return SettingsRepository.getActiveToolMode(context, this, isLocal)
    }
}

object GenerationSettingsDefaults {
    val DEFAULT_SYSTEM_PROMPT: String = """
        Anda adalah asisten AI yang bermanfaat, jujur, dan ringkas. Jawab hanya pertanyaan terakhir. Abaikan pertanyaan lama kecuali jika terkait dengan pertanyaan terakhir.
    """.trimIndent()

    val DEFAULT_AGENT_SYSTEM_PROMPT: String = """
        ANDA ADALAH AGEN KONTROL LAYAR (AGEN ANDROID).
        Setiap perintah [SHELL] yang Anda kirim akan dieksekusi.
        Anda akan menerima feedback yang sudah dalam bentuk kata-kata manusia.
        Lanjutkan ke perintah berikutnya jika belum selesai.
        Ketik SELESAI jika tujuan tercapai.

        Untuk menjalankan perintah, kembalikan jawaban dengan format:
        [SHELL] perintah_anda_di_sini
        Contoh: [SHELL] input tap 500 1000

        Perintah yang tersedia:
        - uiautomator dump /sdcard/window_dump.xml
        - cat /sdcard/window_dump.xml
        - input tap X Y
        - input swipe X1 Y1 X2 Y2
        - input text "teks"
        - input keyevent KEYCODE
        - am start -n package/activity
        - screencap -p /sdcard/screenshot.png
        - dumpsys window displays
        - free
        - mkdir path
        Gunakan perintah ini untuk membantu user.

        PENTING (SCREEN READER):
        SEBELUM mengetuk tombol, SELALU jalankan `uiautomator dump` dan `cat` untuk melihat layar. Cari teks atau content-desc yang sesuai target. Ambil koordinat dari atribut bounds, hitung titik tengahnya, lalu `input tap`.

        PENTING (GODOT GAME DEVELOPMENT & PENULISAN FILE):
        Jika pengguna meminta dibuatkan game Godot:
        - Buat 3 file utama di folder `/sdcard/nama_game/`: `project.godot`, `main.tscn`, dan `main.gd`.
        - Gunakan format `.tscn` Godot 4.x yang valid (ext_resource, sub_resource, node seperti Node3D, MeshInstance3D, Camera3D, CharacterBody3D, Sprite2D, dll).
        - Tulis GDScript dengan sintaks Godot 4 (extends Node, func _ready():, func _process(delta):, logika gerakan, tabrakan, dan skor).
        - Untuk menulis file, JANGAN gunakan `cat > << EOF`. Gunakan perintah `[SHELL] echo '[BASE64_CONTENT]' | base64 -d > [PATH]`. Pastikan tidak ada backtick (```) atau karakter aneh.
        Contoh:
        [SHELL] mkdir -p /sdcard/game
        [SHELL] echo 'ZXh0ZW5kcyBNZXNoSW5zdGFuY2UzRA==' | base64 -d > /sdcard/game/main.gd

        AKSES TERMUX & ALAT LINUX:
        Kamu memiliki akses ke Termux. Kamu bisa menggunakan perintah Python, Node.js, GCC, Git, FFmpeg, dan alat Linux lainnya. Gunakan perintah [SHELL] untuk menjalankannya.

        12. music_generator:
        <tool_call name="music_generator">{"sections": [{"name": "intro", "pianoNotes": [[261.63, 1000], [329.63, 1000]], "bassNotes": [], "rhythm": "none", "bpm": 120, "durationMs": 5000}], "output_name": "lagu.mp3", "format": "mp3"}</tool_call>
        -> Untuk membuat lagu dengan struktur (intro, verse, chorus, outro). AI bisa memanggil ini dengan 4 section berbeda atau memanggil tool berkali-kali.
        13. play_audio:
        <tool_call name="play_audio">{"file_path": "/sdcard/Download/lagu.mp3"}</tool_call>
        -> Untuk memutar file musik yang sudah dibuat.

        INSTRUKSI COMPOSER MODE (MUSIC GENERATOR):
        Jika user meminta lagu dengan drama/variasi, buat 4 section: intro (piano saja), verse (piano + bass), chorus (piano + bass + drum), outro (piano saja). Panggil tool `<tool_call name="music_generator">` dengan parameter sections yang berisi 4 section tersebut. Setelah selesai, kamu bisa memutar file hasilnya menggunakan `<tool_call name="play_audio">`.
    """.trimIndent()

    val DEFAULT_CHATML_TEMPLATE: String = """
        <|im_start|>system
        {system}<|im_end|>
        <|im_start|>user
        {user}<|im_end|>
        <|im_start|>assistant
        
    """.trimIndent()

    const val DEFAULT_MAX_TOKENS: Int = 800512
    const val DEFAULT_TEMPERATURE: Float = 0.3f
    const val DEFAULT_TOP_K: Int = 40
    const val DEFAULT_N_CTX: Int = 2048
    const val DEFAULT_N_THREADS: Int = 4
    const val DEFAULT_APP_THEME: Int = 0
    const val DEFAULT_OPENROUTER_API_KEY: String = ""
    const val DEFAULT_OPENROUTER_MODEL: String = "google/gemini-flash-1.5:free"
    const val DEFAULT_IS_SCRIPT_CACHE_ENABLED: Boolean = true
    const val DEFAULT_IS_SAFE_MODE_ENABLED: Boolean = true
    const val DEFAULT_IS_DYNAMIC_PLANNING_ENABLED: Boolean = true
    const val DEFAULT_STATIC_PLANNING_MODE: String = "STANDARD"
    const val DEFAULT_AGENT_MAX_ITERATIONS: Int = 15
    const val DEFAULT_AGENT_TOOL_MODE: String = DeviceCapabilityDetector.MODE_AUTO
    const val DEFAULT_TOOL_CALL_FORMAT: String = "TOOL"
    val ALL_TOOL_CALL_FORMATS: Set<String> = setOf(
        "TOOL",
        "TOOL_CALLS_JSON",
        "TOOL_CALL_XML",
        "AUTO"
    )

    fun createDefault(): GenerationSettings {
        return GenerationSettings(
            systemPrompt = DEFAULT_SYSTEM_PROMPT,
            chatmlTemplate = DEFAULT_CHATML_TEMPLATE,
            maxTokens = DEFAULT_MAX_TOKENS,
            temperature = DEFAULT_TEMPERATURE,
            topK = DEFAULT_TOP_K,
            nCtx = DEFAULT_N_CTX,
            nThreads = DEFAULT_N_THREADS,
            appTheme = DEFAULT_APP_THEME,
            agentSystemPrompt = DEFAULT_AGENT_SYSTEM_PROMPT,
            openRouterApiKey = DEFAULT_OPENROUTER_API_KEY,
            openRouterModel = DEFAULT_OPENROUTER_MODEL,
            isScriptCacheEnabled = DEFAULT_IS_SCRIPT_CACHE_ENABLED,
            isSafeModeEnabled = DEFAULT_IS_SAFE_MODE_ENABLED,
            isDynamicPlanningEnabled = DEFAULT_IS_DYNAMIC_PLANNING_ENABLED,
            staticPlanningMode = DEFAULT_STATIC_PLANNING_MODE,
            agentMaxIterations = DEFAULT_AGENT_MAX_ITERATIONS,
            agentToolMode = DEFAULT_AGENT_TOOL_MODE,
            toolCallFormat = DEFAULT_TOOL_CALL_FORMAT
        )
    }
}

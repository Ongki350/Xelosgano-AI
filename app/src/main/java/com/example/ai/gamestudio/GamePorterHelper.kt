package com.example.ai.gamestudio

import android.content.Context
import com.example.ai.GameAgentHelper
import java.util.Locale

data class PortingTemplateFiles(
    val files: Map<String, String>,
    val primaryFileName: String,
    val summaryText: String
)

object GamePorterHelper {

    const val PLATFORM_HTML5_CANVAS = "HTML5/Canvas"
    const val PLATFORM_GODOT_MOBILE = "Godot Mobile"

    val TARGET_PLATFORMS = listOf(
        PLATFORM_HTML5_CANVAS,
        PLATFORM_GODOT_MOBILE
    )

    const val GAME_PORTER_SYSTEM_PROMPT =
        "Kamu adalah Asisten Porting Game. Tugasmu adalah membantu pengguna mengubah game PC menjadi game Android. Analisis kode yang diberikan, identifikasi bagian yang tidak kompatibel (input, grafis, memori), dan berikan solusi. Jika diminta, buatkan template HTML5/JS atau Godot Mobile yang setara dengan logika game PC tersebut. JANGAN pernah mengklaim bisa mengonversi file .exe langsung menjadi .apk. Jelaskan bahwa pengguna harus menggunakan Godot Export atau Cordova untuk build akhir."

    fun detectSourceLanguage(pcCode: String): String {
        val lower = pcCode.lowercase(Locale.ROOT)
        return when {
            "extends " in lower || "func _process" in lower || "func _physics_process" in lower || "gdscript" in lower ->
                "GDScript (Godot PC)"
            "using unityengine" in lower || "monobehaviour" in lower || "void update(" in lower || "input.getkey" in lower ->
                "C# (Unity / .NET)"
            "import pygame" in lower || "def " in lower && ("pygame" in lower || "tkinter" in lower || "self." in lower) ->
                "Python (Pygame / Desktop)"
            else -> "Kode Game PC Umum"
        }
    }

    fun analyzePcCode(pcCode: String, targetPlatform: String): String {
        if (pcCode.isBlank()) {
            return "Tempelkan kode game PC (GDScript, C#, atau Python) terlebih dahulu untuk dianalisis."
        }

        val detectedLang = detectSourceLanguage(pcCode)
        val lower = pcCode.lowercase(Locale.ROOT)
        val issues = mutableListOf<String>()
        val recommendations = mutableListOf<String>()

        // 1. Deteksi Input Keyboard / Mouse PC
        val hasKeyboardOrMouse = listOf(
            "input.is_action_pressed", "input.is_key_pressed", "key_", "ui_left", "ui_right",
            "input.getkey", "input.getaxis", "input.getmousebutton", "pygame.key", "k_left",
            "k_right", "k_up", "k_down", "k_space", "keydown", "wasd", "mouse_position"
        ).any { it in lower }

        if (hasKeyboardOrMouse) {
            issues.add("Input Desktop (Keyboard/Mouse) terdeteksi pada logika kontrol.")
            if (targetPlatform == PLATFORM_GODOT_MOBILE) {
                recommendations.add("Ganti input keyboard dengan TouchScreenButton / Virtual Joystick dan tangani InputEventScreenTouch / InputEventScreenDrag di _input(event).")
            } else {
                recommendations.add("Ganti event keyboard/mouse menjadi kontrol sentuh (touchstart, touchmove, touchend) dan tombol virtual di layar HTML5.")
            }
        } else {
            recommendations.add("Pastikan seluruh interaksi pengguna mendukung layar sentuh (minimum area tombol 48dp / 48px).")
        }

        // 2. Deteksi Resolusi Layar / Window PC
        val hasDesktopDisplay = listOf(
            "screen.setresolution", "displayserver", "os.window_size", "pygame.display.set_mode",
            "1920", "1280", "1080", "fullscreen", "get_viewport()"
        ).any { it in lower }

        if (hasDesktopDisplay) {
            issues.add("Pengaturan resolusi tetap / window desktop terdeteksi.")
        }
        if (targetPlatform == PLATFORM_GODOT_MOBILE) {
            recommendations.add("Aktifkan Stretch Mode 'canvas_items' dengan Aspect 'expand' atau 'keep' di Project Settings Godot agar adaptif di berbagai rasio layar HP.")
        } else {
            recommendations.add("Gunakan meta viewport (user-scalable=no) serta skala Canvas responsif (CSS max-width: 100vw) agar pas di orientasi Portrait maupun Landscape Android.")
        }

        // 3. Deteksi Manajemen Memori, Loop, & Grafis
        val hasLoopOrHeavyAssets = listOf(
            "while true", "time.sleep", "load(", "preload(", "instantiate(", "new gameobject",
            "shader", "particle", "clock.tick", "image.load"
        ).any { it in lower }

        if ("while true" in lower || "time.sleep" in lower) {
            issues.add("Blocking loop (while True / sleep) berisiko membuat UI Android freeze / ANR.")
            recommendations.add(
                if (targetPlatform == PLATFORM_GODOT_MOBILE) {
                    "Pindahkan logika frame ke _process(delta) atau _physics_process(delta) tanpa sleep."
                } else {
                    "Gunakan requestAnimationFrame() berbasis delta time (dt) dan hindari loop sinkron."
                }
            )
        }
        if (hasLoopOrHeavyAssets) {
            recommendations.add("Terapkan object pooling untuk proyektil/musuh, kompres tekstur/sprite ke format WebP, dan batasi ukuran tekstur agar hemat RAM HP.")
        }

        // 4. Deteksi File System Desktop
        if ("c:\\" in lower || "/home/" in lower || "res://" !in lower && "open(" in lower) {
            issues.add("Akses path file lokal desktop terdeteksi.")
            recommendations.add("Gunakan user:// pada Godot Mobile atau localStorage / IndexedDB pada HTML5 untuk menyimpan skor & save data.")
        }

        val buildNote = if (targetPlatform == PLATFORM_GODOT_MOBILE) {
            "Catatan Build Akhir: File .exe PC TIDAK dapat dikonversi langsung menjadi .apk. Gunakan Godot Export Template (Android) dengan Android SDK & keystore untuk menghasilkan file .apk/.aab."
        } else {
            "Catatan Build Akhir: File .exe PC TIDAK dapat dikonversi langsung menjadi .apk. Setelah game HTML5/Canvas selesai diedit dan diuji, bungkus menjadi .apk menggunakan Apache Cordova atau Capacitor."
        }

        return buildString {
            appendLine("=== Analisis Porting ($targetPlatform) ===")
            appendLine("Bahasa Sumber Terdeteksi: $detectedLang")
            appendLine()
            if (issues.isNotEmpty()) {
                appendLine("Bagian Tidak Kompatibel / Perlu Penyesuaian:")
                issues.forEachIndexed { idx, item ->
                    appendLine("${idx + 1}. $item")
                }
                appendLine()
            }
            appendLine("Rekomendasi Solusi Android:")
            recommendations.forEachIndexed { idx, rec ->
                appendLine("${idx + 1}. $rec")
            }
            appendLine()
            append(buildNote)
        }
    }

    suspend fun analyzePcCodeWithAi(
        context: Context,
        pcCode: String,
        targetPlatform: String,
        useCloudAi: Boolean
    ): String {
        if (pcCode.isBlank()) {
            throw IllegalArgumentException("Tempelkan kode game PC terlebih dahulu sebelum analisis.")
        }
        val staticSummary = analyzePcCode(pcCode, targetPlatform)
        val prompt = buildString {
            appendLine("Target Platform Android: $targetPlatform")
            appendLine("Ringkasan pra-analisis statis:")
            appendLine(staticSummary)
            appendLine()
            appendLine("Kode Game PC yang ingin di-port:")
            appendLine("```")
            appendLine(pcCode.take(6000))
            appendLine("```")
            appendLine()
            appendLine("Berikan analisis mendalam mengenai bagian yang tidak kompatibel (input, resolusi/grafis, memori/performa, penyimpanan) dan langkah solusi konkret untuk target $targetPlatform. Tegaskan bahwa .exe tidak bisa langsung diubah ke .apk dan arahkan ke Godot Export atau Cordova.")
        }
        return GameAgentHelper.generateWithSelectedAi(
            context = context,
            useCloudAi = useCloudAi,
            systemPrompt = GAME_PORTER_SYSTEM_PROMPT,
            userPrompt = prompt
        )
    }

    @JvmOverloads
    fun convertToAndroidTemplate(
        pcCode: String,
        projectName: String,
        targetPlatform: String = PLATFORM_HTML5_CANVAS
    ): String {
        val safeTitle = projectName.trim().ifBlank { "PortedGame" }
        val lower = pcCode.lowercase(Locale.ROOT)
        val speedMatch = Regex("(?:speed|kecepatan)\\s*[:=]\\s*(\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE).find(pcCode)
        val speedVal = speedMatch?.groupValues?.get(1)?.toFloatOrNull()?.coerceIn(1f, 20f) ?: 5f
        val hasJump = "jump" in lower || "lompat" in lower || "gravity" in lower
        val hasScore = "score" in lower || "skor" in lower || "point" in lower

        return if (targetPlatform == PLATFORM_GODOT_MOBILE) {
            buildString {
                appendLine("[FILE] game_main.gd")
                appendLine("extends CharacterBody2D")
                appendLine("")
                appendLine("# Template Godot Mobile hasil porting dari logika game PC: $safeTitle")
                appendLine("const SPEED: float = ${speedVal * 50f}")
                if (hasJump) {
                    appendLine("const JUMP_VELOCITY: float = -420.0")
                    appendLine("var gravity: float = ProjectSettings.get_setting(\"physics/2d/default_gravity\")")
                }
                if (hasScore) {
                    appendLine("var score: int = 0")
                }
                appendLine("var touch_move_dir: float = 0.0")
                appendLine("")
                appendLine("func _input(event: InputEvent) -> void:")
                appendLine("\tif event is InputEventScreenTouch:")
                appendLine("\t\tif event.pressed:")
                appendLine("\t\t\tvar screen_w := get_viewport_rect().size.x")
                appendLine("\t\t\ttouch_move_dir = -1.0 if event.position.x < screen_w * 0.5 else 1.0")
                if (hasJump) {
                    appendLine("\t\t\tif is_on_floor() and event.position.y < get_viewport_rect().size.y * 0.45:")
                    appendLine("\t\t\t\tvelocity.y = JUMP_VELOCITY")
                }
                appendLine("\t\telse:")
                appendLine("\t\t\ttouch_move_dir = 0.0")
                appendLine("")
                appendLine("func _physics_process(delta: float) -> void:")
                if (hasJump) {
                    appendLine("\tif not is_on_floor():")
                    appendLine("\t\tvelocity.y += gravity * delta")
                }
                appendLine("\tvar direction := touch_move_dir")
                appendLine("\tvelocity.x = direction * SPEED")
                appendLine("\tmove_and_slide()")
                appendLine("")
                appendLine("[FILE] godot_mobile_notes.txt")
                appendLine("Proyek Godot Mobile: $safeTitle")
                appendLine("1. Project Settings -> Display -> Window -> Stretch Mode = canvas_items, Aspect = expand.")
                appendLine("2. Input Devices -> Pointing -> Emulate Touch From Mouse = ON (untuk tes), gunakan TouchScreenButton untuk D-Pad.")
                appendLine("3. Build akhir ke Android APK/AAB menggunakan Godot Export (menu Project -> Export -> Android di Godot Editor), bukan konversi langsung .exe ke .apk.")
            }.trimEnd()
        } else {
            val html = """
<!DOCTYPE html>
<html lang="id">
<head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
    <title>$safeTitle (Android Port)</title>
    <style>
        * { box-sizing: border-box; margin: 0; padding: 0; }
        body {
            background: #070B14;
            color: #FFFFFF;
            font-family: monospace;
            display: flex;
            flex-direction: column;
            align-items: center;
            justify-content: center;
            min-height: 100vh;
            touch-action: none;
            overflow: hidden;
        }
        #hud {
            width: 100%;
            max-width: 420px;
            display: flex;
            justify-content: space-between;
            padding: 10px 14px;
            color: #00F0FF;
            font-weight: bold;
        }
        canvas {
            border: 2px solid #00F0FF;
            border-radius: 10px;
            background: #0D1426;
            max-width: 95vw;
        }
        #touchControls {
            margin-top: 12px;
            display: flex;
            gap: 12px;
        }
        button {
            background: #111C38;
            color: #00F0FF;
            border: 1px solid #00F0FF;
            border-radius: 8px;
            padding: 12px 20px;
            font-size: 15px;
            font-weight: bold;
        }
    </style>
</head>
<body>
    <div id="hud">
        <span>$safeTitle</span>
        <span id="scoreLabel">Skor: 0</span>
    </div>
    <canvas id="gameCanvas" width="360" height="440"></canvas>
    <div id="touchControls">
        <button id="btnLeft">&lt; Kiri</button>
        ${if (hasJump) "<button id=\"btnAction\">Lompat</button>" else "<button id=\"btnAction\">Aksi</button>"}
        <button id="btnRight">Kanan &gt;</button>
    </div>
    <script src="game.js"></script>
</body>
</html>
            """.trimIndent()

            val js = """
// Template HTML5/Canvas hasil porting dari game PC ($safeTitle)
const canvas = document.getElementById("gameCanvas");
const ctx = canvas.getContext("2d");
const scoreLabel = document.getElementById("scoreLabel");

const player = {
    x: 160,
    y: ${if (hasJump) "360" else "390"},
    w: 36,
    h: 36,
    vx: 0,
    vy: 0,
    speed: $speedVal,
    onGround: true
};

let score = 0;
let moveDir = 0;
let target = { x: 170, y: 80, r: 14 };

function triggerAction() {
    ${if (hasJump) """
    if (player.onGround) {
        player.vy = -10.5;
        player.onGround = false;
    }
    """.trimIndent() else """
    player.y = Math.max(40, player.y - 24);
    """.trimIndent()}
}

function bindHold(id, dir) {
    const el = document.getElementById(id);
    el.addEventListener("touchstart", (e) => { e.preventDefault(); moveDir = dir; });
    el.addEventListener("touchend", () => { moveDir = 0; });
    el.addEventListener("mousedown", () => { moveDir = dir; });
    el.addEventListener("mouseup", () => { moveDir = 0; });
}

bindHold("btnLeft", -1);
bindHold("btnRight", 1);
document.getElementById("btnAction").addEventListener("click", triggerAction);
document.getElementById("btnAction").addEventListener("touchstart", (e) => {
    e.preventDefault();
    triggerAction();
});

function update() {
    player.x = Math.max(0, Math.min(canvas.width - player.w, player.x + moveDir * player.speed));
    ${if (hasJump) """
    player.vy += 0.45;
    player.y += player.vy;
    if (player.y >= 360) {
        player.y = 360;
        player.vy = 0;
        player.onGround = true;
    }
    """.trimIndent() else ""}
    target.y += 2.2;
    if (target.y > canvas.height + target.r) {
        target.y = -target.r;
        target.x = 20 + Math.random() * (canvas.width - 40);
    }
    const dx = (player.x + player.w / 2) - target.x;
    const dy = (player.y + player.h / 2) - target.y;
    if (Math.hypot(dx, dy) < player.w / 2 + target.r) {
        score += 1;
        scoreLabel.textContent = "Skor: " + score;
        target.y = -target.r;
        target.x = 20 + Math.random() * (canvas.width - 40);
    }
}

function draw() {
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = "#00F0FF";
    ctx.fillRect(player.x, player.y, player.w, player.h);

    ctx.fillStyle = "#FF007F";
    ctx.beginPath();
    ctx.arc(target.x, target.y, target.r, 0, Math.PI * 2);
    ctx.fill();
}

function loop() {
    update();
    draw();
    requestAnimationFrame(loop);
}
loop();
            """.trimIndent()

            "[FILE] index.html\n$html\n\n[FILE] game.js\n$js"
        }
    }

    suspend fun convertToAndroidTemplateWithAi(
        context: Context,
        pcCode: String,
        projectName: String,
        targetPlatform: String,
        useCloudAi: Boolean
    ): PortingTemplateFiles {
        if (pcCode.isBlank()) {
            throw IllegalArgumentException("Tempelkan kode game PC terlebih dahulu sebelum membuat template.")
        }

        val formatInstruction = if (targetPlatform == PLATFORM_GODOT_MOBILE) {
            """
            Target: Godot Mobile (GDScript 4.x).
            Pisahkan output dengan marker persis berikut:
            [FILE] game_main.gd
            ...kode GDScript lengkap dengan input sentuh (InputEventScreenTouch / TouchScreenButton) yang mereplikasi logika game PC...
            [FILE] godot_mobile_notes.txt
            ...ringkasan pengaturan Display/Stretch, Export Android (Godot Export), dan daftar penyesuaian...
            """.trimIndent()
        } else {
            """
            Target: HTML5/Canvas + JavaScript siap dimainkan di WebView Android (dan dapat dibungkus dengan Cordova).
            Pisahkan output dengan marker persis berikut:
            [FILE] index.html
            ...kode HTML lengkap dengan viewport mobile, tombol sentuh layar, dan <script src="game.js"></script>...
            [FILE] game.js
            ...kode JS Canvas lengkap yang memindahkan logika gerakan, skor, dan mekanik dari kode PC...
            """.trimIndent()
        }

        val prompt = buildString {
            appendLine("Nama Proyek: $projectName")
            appendLine(formatInstruction)
            appendLine()
            appendLine("Kode Game PC sumber:")
            appendLine("```")
            appendLine(pcCode.take(6000))
            appendLine("```")
        }

        val rawResponse = GameAgentHelper.generateWithSelectedAi(
            context = context,
            useCloudAi = useCloudAi,
            systemPrompt = GAME_PORTER_SYSTEM_PROMPT,
            userPrompt = prompt
        )

        return saveTemplateOutputToProject(
            context = context,
            projectName = projectName,
            targetPlatform = targetPlatform,
            rawTemplateOutput = rawResponse
        )
    }

    fun saveTemplateOutputToProject(
        context: Context,
        projectName: String,
        targetPlatform: String,
        rawTemplateOutput: String
    ): PortingTemplateFiles {
        val safeProject = GameAgentHelper.sanitizeProjectFolder(projectName)
        return if (targetPlatform == PLATFORM_GODOT_MOBILE) {
            val extracted = extractMultiFileMarkers(rawTemplateOutput)
            val gdCode = extracted["game_main.gd"]
                ?: extractFirstCodeFence(rawTemplateOutput, listOf("gdscript", "gd", "python"))
                ?: rawTemplateOutput.trim()
            val notes = extracted["godot_mobile_notes.txt"]
                ?: "Gunakan Godot Export (Android) dengan Android SDK untuk membuild .apk/.aab. File .exe tidak bisa dikonversi langsung ke .apk."

            GameAgentHelper.writeProjectFile(context, safeProject, "game_main.gd", gdCode)
            GameAgentHelper.writeProjectFile(context, safeProject, "godot_mobile_notes.txt", notes)

            PortingTemplateFiles(
                files = mapOf(
                    "game_main.gd" to gdCode,
                    "godot_mobile_notes.txt" to notes
                ),
                primaryFileName = "game_main.gd",
                summaryText = "Template Godot Mobile disimpan ke '$safeProject' (game_main.gd & godot_mobile_notes.txt)."
            )
        } else {
            val parsed = GameAgentHelper.parseGeneratedNewGame(rawTemplateOutput)
            GameAgentHelper.writeProjectFile(context, safeProject, "index.html", parsed.indexHtml)
            GameAgentHelper.writeProjectFile(context, safeProject, "game.js", parsed.gameJs)

            PortingTemplateFiles(
                files = mapOf(
                    "index.html" to parsed.indexHtml,
                    "game.js" to parsed.gameJs
                ),
                primaryFileName = "index.html",
                summaryText = "Template HTML5/Canvas disimpan ke '$safeProject' (index.html & game.js)."
            )
        }
    }

    private fun extractMultiFileMarkers(text: String): Map<String, String> {
        val normalized = text.replace("\r\n", "\n").replace("\r", "\n")
        val regex = Regex("(?im)^\\[FILE\\]\\s*([^\\n]+)$")
        val matches = regex.findAll(normalized).toList()
        if (matches.isEmpty()) return emptyMap()

        val result = linkedMapOf<String, String>()
        for (i in matches.indices) {
            val m = matches[i]
            val name = GameAgentHelper.sanitizeFileName(m.groupValues[1].trim())
            val start = m.range.last + 1
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else normalized.length
            var body = normalized.substring(start, end).trim()
            if (body.startsWith("```") && body.endsWith("```")) {
                val lines = body.split("\n")
                if (lines.size >= 2) {
                    body = lines.drop(1).dropLast(1).joinToString("\n").trim()
                }
            }
            result[name] = body
        }
        return result
    }

    private fun extractFirstCodeFence(text: String, langs: List<String>): String? {
        for (lang in langs) {
            val match = Regex("(?is)```$lang\\s*\\n(.*?)```").find(text)
            if (match != null) return match.groupValues[1].trim()
        }
        val generic = Regex("(?is)```\\s*\\n(.*?)```").find(text)
        return generic?.groupValues?.get(1)?.trim()
    }

    @JvmOverloads
    fun generatePortingChecklist(targetPlatform: String = PLATFORM_HTML5_CANVAS): List<String> {
        val common = listOf(
            "Ganti kontrol keyboard & mouse ke input touchscreen (tombol virtual / gesture swipe).",
            "Sesuaikan resolusi & aspek rasio layar HP (Portrait / Landscape responsif).",
            "Kompres aset gambar ke format WebP dan perkecil ukuran audio untuk hemat RAM & APK.",
            "Optimalkan game loop berbasis delta time dan batasi jumlah partikel/objek aktif.",
            "Ganti path file desktop ke penyimpanan aman Android (user:// atau localStorage)."
        )
        val platformSpecific = if (targetPlatform == PLATFORM_GODOT_MOBILE) {
            listOf(
                "Atur Stretch Mode 'canvas_items' di Godot Project Settings untuk layar Android.",
                "Pasang Android Build Template & siapkan Keystore di Godot Export.",
                "Build final .apk / .aab melalui Godot Export Android (bukan konversi langsung .exe ke .apk)."
            )
        } else {
            listOf(
                "Uji game HTML5/Canvas langsung di menu Preview Game (WebView) dengan kontrol sentuh.",
                "Tambahkan meta viewport & CSS touch-action: none agar layar tidak ikut ter-scroll.",
                "Bungkus proyek HTML5/JS ke Android .apk menggunakan Apache Cordova atau Capacitor (bukan konversi langsung .exe ke .apk)."
            )
        }
        return common + platformSpecific
    }
}

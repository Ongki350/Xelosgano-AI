package com.example.ai

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class FileEdit(
    val fileName: String,
    val lineNumber: Int,
    val newContent: String,
    val operation: String
)

data class ParsedNewGame(
    val indexHtml: String,
    val gameJs: String
)

data class GameEditResult(
    val edits: List<FileEdit>,
    val applied: Boolean,
    val rawResponse: String
)

object GameAgentHelper {

    const val GAME_STUDIO_SYSTEM_PROMPT = """Kamu adalah asisten pembuat game HTML/JS. Jika user meminta membuat game baru, tulis kode HTML/JS lengkap. Jika user meminta edit, JANGAN tulis ulang seluruh kode. Cukup balas dengan format:
[EDIT] nama_file.html
[LINE] 112
[ACTION] REPLACE
[CONTENT]
kode_baru_kamu
Gunakan format ini untuk setiap perubahan."""

    private const val NEW_GAME_INSTRUCTION = """Kamu adalah developer game HTML5/Canvas/JavaScript.
Buat game web interaktif yang langsung bisa dimainkan di browser/WebView mobile (dukung sentuhan layar/touch dan tombol di layar).
Pisahkan kode menjadi dua bagian persis dengan header berikut:
[FILE] index.html
...kode HTML lengkap yang memanggil <script src="game.js"></script>...
[FILE] game.js
...kode JavaScript/Canvas lengkap..."""

    private val localGenMutex = Mutex()

    fun sanitizeProjectFolder(projectFolder: String): String {
        val cleaned = projectFolder.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
        return if (cleaned.isBlank() || cleaned == "." || cleaned == "..") {
            "my_game"
        } else {
            cleaned
        }
    }

    fun sanitizeFileName(fileName: String): String {
        val base = fileName.trim()
            .replace("\\", "/")
            .substringAfterLast("/")
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (base.isBlank() || base == "." || base == "..") {
            "index.html"
        } else {
            base
        }
    }

    fun getGamesRootDir(context: Context): File {
        val root = File(context.filesDir, "games")
        if (!root.exists()) {
            root.mkdirs()
        }
        return root
    }

    fun getProjectDir(context: Context, projectFolder: String): File {
        val dir = File(getGamesRootDir(context), sanitizeProjectFolder(projectFolder))
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun listProjects(context: Context): List<String> {
        val root = getGamesRootDir(context)
        return root.listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    fun listProjectFiles(context: Context, projectFolder: String): List<String> {
        val dir = getProjectDir(context, projectFolder)
        val existing = dir.listFiles()
            ?.filter { it.isFile }
            ?.map { it.name }
            ?.sortedWith(compareBy<String> {
                when (it) {
                    "index.html" -> 0
                    "game.js" -> 1
                    else -> 2
                }
            }.thenBy { it })
            ?: emptyList()
        return if (existing.isEmpty()) listOf("index.html", "game.js") else existing
    }

    fun readProjectFile(context: Context, projectFolder: String, fileName: String): String {
        val file = File(getProjectDir(context, projectFolder), sanitizeFileName(fileName))
        return if (file.exists() && file.isFile) {
            file.readText(Charsets.UTF_8)
        } else {
            ""
        }
    }

    fun writeProjectFile(
        context: Context,
        projectFolder: String,
        fileName: String,
        content: String
    ) {
        val file = File(getProjectDir(context, projectFolder), sanitizeFileName(fileName))
        file.parentFile?.mkdirs()
        file.writeText(content, Charsets.UTF_8)
    }

    fun formatCodeWithLineNumbers(content: String): String {
        if (content.isEmpty()) return ""
        val lines = content.split("\n")
        val padWidth = lines.size.toString().length.coerceAtLeast(2)
        return lines.mapIndexed { idx, line ->
            val num = (idx + 1).toString().padStart(padWidth, ' ')
            "$num | $line"
        }.joinToString("\n")
    }

    fun parseAiResponseToFileEdit(aiResponse: String): List<FileEdit> {
        if (aiResponse.isBlank()) return emptyList()

        val normalized = aiResponse.replace("\r\n", "\n").replace("\r", "\n")
        val lines = normalized.split("\n")

        val edits = mutableListOf<FileEdit>()
        var currentFile: String? = null
        var currentLine: Int? = null
        var currentOp = "REPLACE"
        var inContent = false
        val contentLines = mutableListOf<String>()

        fun flushBlock() {
            val file = currentFile?.trim().orEmpty()
            val lineNum = currentLine
            if (file.isNotEmpty() && lineNum != null && lineNum >= 1) {
                val cleanedLines = stripOptionalMarkdownFence(contentLines)
                while (cleanedLines.isNotEmpty() && cleanedLines.last().isBlank()) {
                    cleanedLines.removeAt(cleanedLines.lastIndex)
                }
                val op = normalizeOperation(currentOp)
                val joined = cleanedLines.joinToString("\n")
                if (op == "DELETE" || cleanedLines.isNotEmpty()) {
                    edits.add(
                        FileEdit(
                            fileName = sanitizeFileName(file),
                            lineNumber = lineNum,
                            newContent = joined,
                            operation = op
                        )
                    )
                }
            }
            currentFile = null
            currentLine = null
            currentOp = "REPLACE"
            inContent = false
            contentLines.clear()
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            val upper = trimmed.uppercase(Locale.ROOT)

            when {
                upper.startsWith("[EDIT]") -> {
                    flushBlock()
                    currentFile = trimmed.substring(6).trim().trim('`', '"', '\'')
                }

                upper.startsWith("[LINE]") && currentFile != null && !inContent -> {
                    val rawNum = trimmed.substring(6).trim()
                    val match = Regex("(\\d+)").find(rawNum)
                    currentLine = match?.groupValues?.get(1)?.toIntOrNull()
                }

                upper.startsWith("[ACTION]") && currentFile != null && !inContent -> {
                    val rawAction = trimmed.substring(8).trim()
                    currentOp = normalizeOperation(rawAction)
                }

                upper.startsWith("[CONTENT]") && currentFile != null -> {
                    inContent = true
                    val inlineAfterTag = rawLine.substringAfter("]", "").trimStart()
                    if (inlineAfterTag.isNotEmpty()) {
                        contentLines.add(inlineAfterTag)
                    }
                }

                inContent -> {
                    contentLines.add(rawLine)
                }
            }
        }
        flushBlock()

        return edits
    }

    private fun normalizeOperation(rawOp: String): String {
        val upper = rawOp.trim().uppercase(Locale.ROOT)
        return when {
            upper.contains("DELETE") || upper.contains("REMOVE") -> "DELETE"
            upper.contains("INSERT") || upper.contains("ADD") -> "INSERT"
            else -> "REPLACE"
        }
    }

    private fun stripOptionalMarkdownFence(rawLines: List<String>): MutableList<String> {
        val result = rawLines.toMutableList()
        while (result.isNotEmpty() && result.first().isBlank()) {
            result.removeAt(0)
        }
        while (result.isNotEmpty() && result.last().isBlank()) {
            result.removeAt(result.lastIndex)
        }
        if (result.size >= 2 &&
            result.first().trim().startsWith("```") &&
            result.last().trim().startsWith("```")
        ) {
            result.removeAt(0)
            result.removeAt(result.lastIndex)
        }
        return result
    }

    fun applyEditsToFiles(
        context: Context,
        projectFolder: String,
        edits: List<FileEdit>
    ): Boolean {
        if (edits.isEmpty()) return false
        return applyEditsToDirectory(getProjectDir(context, projectFolder), edits)
    }

    fun applyEditsToDirectory(
        projectDir: File,
        edits: List<FileEdit>
    ): Boolean {
        if (edits.isEmpty()) return false
        if (!projectDir.exists()) {
            projectDir.mkdirs()
        }
        var anyApplied = false

        val grouped = edits.groupBy { sanitizeFileName(it.fileName) }
        for ((safeName, fileEdits) in grouped) {
            val targetFile = File(projectDir, safeName)
            val currentText = if (targetFile.exists()) {
                targetFile.readText(Charsets.UTF_8).replace("\r\n", "\n").replace("\r", "\n")
            } else {
                ""
            }

            val mutableLines = if (currentText.isEmpty() && !targetFile.exists()) {
                mutableListOf()
            } else {
                currentText.split("\n").toMutableList()
            }

            // Terapkan dari nomor baris terbesar ke terkecil agar nomor baris lain tidak bergeser
            val sortedEdits = fileEdits.sortedByDescending { it.lineNumber }
            for (edit in sortedEdits) {
                val op = normalizeOperation(edit.operation)
                val targetIndex = edit.lineNumber - 1
                val replacementLines = edit.newContent
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .split("\n")

                when (op) {
                    "DELETE" -> {
                        if (targetIndex in mutableLines.indices) {
                            mutableLines.removeAt(targetIndex)
                            anyApplied = true
                        }
                    }

                    "INSERT" -> {
                        val insertIdx = targetIndex.coerceIn(0, mutableLines.size)
                        mutableLines.addAll(insertIdx, replacementLines)
                        anyApplied = true
                    }

                    else -> { // REPLACE
                        if (targetIndex in mutableLines.indices) {
                            mutableLines.removeAt(targetIndex)
                            mutableLines.addAll(targetIndex, replacementLines)
                            anyApplied = true
                        } else if (edit.lineNumber >= 1) {
                            mutableLines.addAll(replacementLines)
                            anyApplied = true
                        }
                    }
                }
            }

            if (anyApplied) {
                targetFile.parentFile?.mkdirs()
                targetFile.writeText(mutableLines.joinToString("\n"), Charsets.UTF_8)
            }
        }

        return anyApplied
    }

    fun parseGeneratedNewGame(aiResponse: String): ParsedNewGame {
        val normalized = aiResponse.replace("\r\n", "\n").replace("\r", "\n")

        // 1. Cek format eksplisit [FILE] index.html & [FILE] game.js
        val fileMarkerRegex = Regex("(?im)^\\[FILE\\]\\s*([^\\n]+)$")
        val matches = fileMarkerRegex.findAll(normalized).toList()
        var htmlCode = ""
        var jsCode = ""

        if (matches.isNotEmpty()) {
            for (i in matches.indices) {
                val match = matches[i]
                val fname = match.groupValues[1].trim().lowercase(Locale.ROOT)
                val start = match.range.last + 1
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else normalized.length
                val bodyLines = stripOptionalMarkdownFence(
                    normalized.substring(start, end).trimStart('\n').split("\n")
                )
                val body = bodyLines.joinToString("\n").trim()
                if (fname.endsWith(".html") || fname.endsWith(".htm")) {
                    htmlCode = body
                } else if (fname.endsWith(".js")) {
                    jsCode = body
                }
            }
        }

        // 2. Fallback markdown ```html / ```javascript blocks
        if (htmlCode.isBlank()) {
            val htmlFence = Regex("(?is)```html\\s*\\n(.*?)```").find(normalized)
            if (htmlFence != null) {
                htmlCode = htmlFence.groupValues[1].trim()
            }
        }
        if (jsCode.isBlank()) {
            val jsFence = Regex("(?is)```(?:javascript|js)\\s*\\n(.*?)```").find(normalized)
            if (jsFence != null) {
                jsCode = jsFence.groupValues[1].trim()
            }
        }

        // 3. Fallback jika AI langsung menulis <!DOCTYPE html> / <html>
        if (htmlCode.isBlank()) {
            val htmlDocMatch = Regex("(?is)(<!DOCTYPE html>.*?</html>|<html.*?>.*?</html>)").find(normalized)
            if (htmlDocMatch != null) {
                htmlCode = htmlDocMatch.groupValues[1].trim()
            }
        }

        if (htmlCode.isBlank()) {
            htmlCode = normalized.trim()
        }

        // Pastikan index.html memuat game.js jika game.js ada dan belum di-include
        if (jsCode.isNotBlank() && !htmlCode.contains("game.js", ignoreCase = true)) {
            htmlCode = if (htmlCode.contains("</body>", ignoreCase = true)) {
                htmlCode.replaceFirst(
                    Regex("(?i)</body>"),
                    "    <script src=\"game.js\"></script>\n</body>"
                )
            } else {
                "$htmlCode\n<script src=\"game.js\"></script>"
            }
        }

        if (jsCode.isBlank()) {
            jsCode = "// Tambahan skrip game (game.js)\nconsole.log('Game Studio ready');"
        }

        return ParsedNewGame(indexHtml = htmlCode, gameJs = jsCode)
    }

    fun createStarterTemplate(
        context: Context,
        projectFolder: String,
        gameTitle: String = "Neon Dodger"
    ) {
        val safeTitle = gameTitle.ifBlank { "Neon Dodger" }
        val starterHtml = """
<!DOCTYPE html>
<html lang="id">
<head>
    <meta charset="UTF-8" />
    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
    <title>$safeTitle</title>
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
            overflow: hidden;
            touch-action: none;
        }
        #hud {
            width: 100%;
            max-width: 420px;
            display: flex;
            justify-content: space-between;
            padding: 10px 14px;
            color: #00F0FF;
            font-size: 15px;
            font-weight: bold;
        }
        canvas {
            border: 2px solid #00F0FF;
            border-radius: 10px;
            background: #0D1426;
            max-width: 95vw;
            box-shadow: 0 0 18px rgba(0, 240, 255, 0.25);
        }
        #controls {
            margin-top: 12px;
            display: flex;
            gap: 16px;
        }
        button {
            background: #111C38;
            color: #00F0FF;
            border: 1px solid #00F0FF;
            border-radius: 8px;
            padding: 12px 24px;
            font-size: 16px;
            font-weight: bold;
        }
    </style>
</head>
<body>
    <div id="hud">
        <span>$safeTitle</span>
        <span id="scoreText">Skor: 0</span>
    </div>
    <canvas id="gameCanvas" width="360" height="460"></canvas>
    <div id="controls">
        <button id="btnLeft">&lt; Kiri</button>
        <button id="btnRestart">Restart</button>
        <button id="btnRight">Kanan &gt;</button>
    </div>
    <script src="game.js"></script>
</body>
</html>
        """.trimIndent()

        val starterJs = """
const canvas = document.getElementById("gameCanvas");
const ctx = canvas.getContext("2d");
const scoreEl = document.getElementById("scoreText");

let player = { x: 160, y: 410, w: 40, h: 18, speed: 6 };
let blocks = [];
let score = 0;
let gameOver = false;
let moveDir = 0;

function spawnBlock() {
    blocks.push({
        x: Math.random() * (canvas.width - 28),
        y: -24,
        size: 26,
        speed: 2.8 + Math.min(4, score * 0.05)
    });
}

function resetGame() {
    player.x = 160;
    blocks = [];
    score = 0;
    gameOver = false;
    scoreEl.textContent = "Skor: 0";
}

document.getElementById("btnLeft").addEventListener("touchstart", () => moveDir = -1);
document.getElementById("btnLeft").addEventListener("touchend", () => moveDir = 0);
document.getElementById("btnLeft").addEventListener("mousedown", () => moveDir = -1);
document.getElementById("btnLeft").addEventListener("mouseup", () => moveDir = 0);

document.getElementById("btnRight").addEventListener("touchstart", () => moveDir = 1);
document.getElementById("btnRight").addEventListener("touchend", () => moveDir = 0);
document.getElementById("btnRight").addEventListener("mousedown", () => moveDir = 1);
document.getElementById("btnRight").addEventListener("mouseup", () => moveDir = 0);

document.getElementById("btnRestart").addEventListener("click", resetGame);

canvas.addEventListener("touchmove", (e) => {
    const rect = canvas.getBoundingClientRect();
    const touchX = e.touches[0].clientX - rect.left;
    player.x = Math.max(0, Math.min(canvas.width - player.w, touchX - player.w / 2));
});

let frame = 0;
function loop() {
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    if (!gameOver) {
        player.x = Math.max(0, Math.min(canvas.width - player.w, player.x + moveDir * player.speed));
        if (frame % 32 === 0) spawnBlock();
        frame++;

        ctx.fillStyle = "#00F0FF";
        ctx.fillRect(player.x, player.y, player.w, player.h);

        ctx.fillStyle = "#FF007F";
        for (let i = blocks.length - 1; i >= 0; i--) {
            const b = blocks[i];
            b.y += b.speed;
            ctx.fillRect(b.x, b.y, b.size, b.size);

            if (
                b.x < player.x + player.w &&
                b.x + b.size > player.x &&
                b.y < player.y + player.h &&
                b.y + b.size > player.y
            ) {
                gameOver = true;
            } else if (b.y > canvas.height) {
                blocks.splice(i, 1);
                score++;
                scoreEl.textContent = "Skor: " + score;
            }
        }
    } else {
        ctx.fillStyle = "#FFFFFF";
        ctx.font = "bold 24px monospace";
        ctx.textAlign = "center";
        ctx.fillText("GAME OVER", canvas.width / 2, canvas.height / 2);
        ctx.font = "15px monospace";
        ctx.fillStyle = "#00F0FF";
        ctx.fillText("Tekan Restart", canvas.width / 2, canvas.height / 2 + 30);
    }
    requestAnimationFrame(loop);
}
loop();
        """.trimIndent()

        writeProjectFile(context, projectFolder, "index.html", starterHtml)
        writeProjectFile(context, projectFolder, "game.js", starterJs)
    }

    suspend fun createGameWithAi(
        context: Context,
        projectFolder: String,
        gameIdea: String,
        useCloudAi: Boolean
    ): ParsedNewGame {
        val systemPrompt = "$GAME_STUDIO_SYSTEM_PROMPT\n\n$NEW_GAME_INSTRUCTION"
        val userPrompt = "Buat game baru HTML/JS Canvas dengan konsep: $gameIdea"
        val raw = generateWithSelectedAi(
            context = context,
            useCloudAi = useCloudAi,
            systemPrompt = systemPrompt,
            userPrompt = userPrompt
        )
        val parsed = parseGeneratedNewGame(raw)
        writeProjectFile(context, projectFolder, "index.html", parsed.indexHtml)
        writeProjectFile(context, projectFolder, "game.js", parsed.gameJs)
        return parsed
    }

    suspend fun editGameWithAi(
        context: Context,
        projectFolder: String,
        editCommand: String,
        useCloudAi: Boolean
    ): GameEditResult {
        val indexContent = readProjectFile(context, projectFolder, "index.html")
        val jsContent = readProjectFile(context, projectFolder, "game.js")

        if (indexContent.isBlank() && jsContent.isBlank()) {
            throw IllegalStateException("Proyek '$projectFolder' belum memiliki file. Buat game baru atau template terlebih dahulu.")
        }

        val promptBuilder = StringBuilder()
        promptBuilder.appendLine("Berikut isi file game saat ini beserta nomor barisnya:")
        if (indexContent.isNotBlank()) {
            promptBuilder.appendLine("=== FILE: index.html ===")
            promptBuilder.appendLine(formatCodeWithLineNumbers(indexContent))
            promptBuilder.appendLine()
        }
        if (jsContent.isNotBlank()) {
            promptBuilder.appendLine("=== FILE: game.js ===")
            promptBuilder.appendLine(formatCodeWithLineNumbers(jsContent))
            promptBuilder.appendLine()
        }
        promptBuilder.appendLine("Instruksi edit dari user:")
        promptBuilder.appendLine(editCommand.trim())
        promptBuilder.appendLine()
        promptBuilder.appendLine("Ingat: JANGAN tulis ulang seluruh file. Balas HANYA dengan blok [EDIT] / [LINE] / [ACTION] / [CONTENT].")

        val rawResponse = generateWithSelectedAi(
            context = context,
            useCloudAi = useCloudAi,
            systemPrompt = GAME_STUDIO_SYSTEM_PROMPT,
            userPrompt = promptBuilder.toString()
        )
        val edits = parseAiResponseToFileEdit(rawResponse)
        val applied = applyEditsToFiles(context, projectFolder, edits)
        return GameEditResult(
            edits = edits,
            applied = applied,
            rawResponse = rawResponse
        )
    }

    suspend fun generateWithSelectedAi(
        context: Context,
        useCloudAi: Boolean,
        systemPrompt: String,
        userPrompt: String
    ): String {
        val settings = SettingsRepository.load(context)

        if (useCloudAi) {
            if (settings.openRouterApiKey.isBlank()) {
                throw IllegalStateException("API Key OpenRouter belum diatur. Atur di Pengaturan Lanjutan atau gunakan AI Lokal.")
            }
            return OpenRouterRepository.generate(
                prompt = userPrompt,
                apiKey = settings.openRouterApiKey,
                model = settings.openRouterModel,
                systemPrompt = systemPrompt
            )
        }

        val handle = ModelHandleHolder.handle
        if (!LlamaNativeBridge.isNativeLibLoaded) {
            throw IllegalStateException(
                LlamaNativeBridge.nativeLoadError ?: "Native library AI Lokal belum dimuat."
            )
        }
        if (handle == 0L) {
            throw IllegalStateException(
                "Model AI Lokal (.gguf) belum dimuat. Muat model di Pengaturan Model atau pilih AI Cloud."
            )
        }

        return localGenMutex.withLock {
            withContext(Dispatchers.IO) {
                val formattedPrompt = ChatTemplate.applyChatML(
                    template = settings.chatmlTemplate,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt
                )

                val sb = StringBuilder()
                var streamErr: Throwable? = null
                val callback = object : TokenCallback {
                    override fun onToken(token: String) {
                        sb.append(token)
                    }

                    override fun onComplete(fullText: String) {
                        if (fullText.isNotEmpty() && sb.isEmpty()) {
                            sb.append(fullText)
                        }
                    }

                    override fun onError(error: Throwable) {
                        streamErr = error
                    }
                }

                try {
                    LlamaNativeBridge.nativeGenerateStreaming(
                        handle = handle,
                        prompt = formattedPrompt,
                        maxTokens = settings.maxTokens.coerceAtLeast(512),
                        temperature = settings.temperature,
                        topK = settings.topK,
                        callback = callback
                    )
                } catch (_: UnsatisfiedLinkError) {
                    return@withContext LlamaNativeBridge.nativeGenerate(
                        handle = handle,
                        prompt = formattedPrompt,
                        maxTokens = settings.maxTokens.coerceAtLeast(512),
                        temperature = settings.temperature,
                        topK = settings.topK
                    ).trim()
                } catch (t: Throwable) {
                    streamErr = t
                }

                if (streamErr != null && sb.isEmpty()) {
                    return@withContext LlamaNativeBridge.nativeGenerate(
                        handle = handle,
                        prompt = formattedPrompt,
                        maxTokens = settings.maxTokens.coerceAtLeast(512),
                        temperature = settings.temperature,
                        topK = settings.topK
                    ).trim()
                }

                val out = sb.toString().trim()
                if (out.isEmpty() && streamErr != null) {
                    throw streamErr!!
                }
                out
            }
        }
    }
}

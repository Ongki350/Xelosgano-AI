package com.example.ai.minecraft120

import android.content.Context
import android.util.Log
import com.example.ai.BlockWorldGameHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * AI Observer loop (interval 2 detik) untuk Minecraft PE 1.2.0 Bridge (protokol 137).
 */
object Minecraft120Observer {
    private const val TAG = "Minecraft120Observer"

    private val SYSTEM_PROMPT = """
Kamu mengontrol SteveAI di Minecraft PE 1.2.0 (protokol 137, AES-256-CFB8).
Perintah yang tersedia:
- follow (ikuti pemain)
- stop (diam)
- come (datang ke pemain)
- guard (jaga & serang monster)
- chop (tebang pohon dengan A*)
- equip_sword (pegang pedang)
- jump (melompat)
- pos (laporkan posisi)
- jadi_presiden (aktifkan mode Presiden)
- bangun_istana (bangun Istana Negara 21x15x12 Quartz+Brick via /fill)
- bangun_rumah (rancang rumah BARU lalu bangun; tulis gaya yang diminta di field "message")
- pulang (kembali ke Istana Negara)
- pidato (pidato Presiden)
- hormat (memberi hormat)
- kuasa:<kata> dengan kata: siang, malam, cerah, hujan, bansos, senjata, usir_monster
- chat (kirim pesan lewat field "message")
- done (tugas selesai)

Balas HANYA dengan SATU objek JSON valid (tanpa teks tambahan):
{"action":"follow","player":"","message":"","reason":"mengikuti pemain terdekat"}
Atau jika selesai:
{"action":"done","completed":true,"reason":"[DONE] tugas selesai"}
""".trimIndent()

    suspend fun runObserverLoop(
        context: Context,
        task: String,
        intervalMs: Long = 2000L,
        preferCloudAi: Boolean? = null
    ) = withContext(Dispatchers.IO) {
        val effectiveTask = task.trim().ifBlank { "ikuti pemain lalu jaga" }
        Minecraft120Repository.setCurrentTask(effectiveTask)
        Minecraft120Repository.setError(null)
        Minecraft120Repository.setObserverRunning(true)
        Minecraft120Repository.addLog("AI Observer 1.2.0 dimulai — Tugas: $effectiveTask")

        try {
            // Tugas membangun rumah langsung ke perancang, tidak bergantung pilihan AI
            if (POLA_BANGUN.containsMatchIn(effectiveTask)) {
                rancangLaluBangun(context, effectiveTask, preferCloudAi)
                delay(1000L)
                while (Minecraft120Bot.isBusy() && Minecraft120Repository.isObserverRunning.value) delay(1000L)
                Minecraft120Repository.updateCommand("AI: bangun_rumah")
                return@withContext
            }
            while (currentCoroutineContext().isActive && Minecraft120Repository.isObserverRunning.value) {
                if (Minecraft120Bot.isBusy()) {
                    delay(intervalMs.coerceAtLeast(1000L))
                    continue
                }
                try {
                    val state = Minecraft120Bot.getState()
                    val lastCmd = Minecraft120Repository.lastCommand
                    val lastResp = Minecraft120Repository.lastResponse
                    val hybridTiru = Minecraft120Bot.isModeTiru()
                    val activeSystemPrompt = if (hybridTiru) {
                        """
Mode Tiru (Otak Tiru Transformer) SEDANG AKTIF mengendalikan gerakan tingkat rendah SteveAI.
JANGAN mengendalikan langkah kaki/berhenti langsung. Tugasmu HANYA menentukan tujuan tingkat tinggi (tujuanTiru):
Pilihan tujuan: tebang, tambang, bangun, pulang, lawan, jelajah, istirahat.
Balas HANYA SATU objek JSON valid:
{"action":"set_tujuan","tujuan":"jelajah","message":"","reason":"alasan singkat"}
Atau jika selesai:
{"action":"done","completed":true,"reason":"[DONE] tugas selesai"}
                        """.trimIndent()
                    } else {
                        SYSTEM_PROMPT
                    }
                    val userPrompt = buildString {
                        appendLine("Tugas user: $effectiveTask")
                        appendLine()
                        appendLine("State SteveAI 1.2.0:")
                        appendLine(state.toPromptSummary())
                        if (lastCmd.isNotBlank()) {
                            appendLine()
                            appendLine("Perintah terakhir: $lastCmd | Respon: $lastResp")
                        }
                        appendLine()
                        append(
                            if (hybridTiru) {
                                "Tentukan 1 tujuanTiru JSON berikutnya untuk Otak Tiru."
                            } else {
                                "Tentukan 1 perintah JSON berikutnya untuk SteveAI."
                            }
                        )
                    }

                    val rawAi = BlockWorldGameHelper.generateDecisionWithAi(
                        context = context,
                        systemPrompt = activeSystemPrompt,
                        userPrompt = userPrompt,
                        preferCloudAi = preferCloudAi
                    )
                    val decisionJson = BlockWorldGameHelper.extractDecisionJson(rawAi)
                    val doneMarker = rawAi.contains("[DONE]", ignoreCase = true) ||
                        decisionJson.contains("[DONE]", ignoreCase = true) ||
                        BlockWorldGameHelper.isTaskCompleted(decisionJson)

                    val obj = runCatching { JSONObject(decisionJson) }.getOrNull()
                    val action = obj?.optString("action", if (hybridTiru) "set_tujuan" else "stop")?.trim()?.lowercase().orEmpty()
                    val playerArg = obj?.optString("player", "")?.trim().orEmpty()
                    val messageArg = obj?.optString("message", "")?.trim().orEmpty()
                    val tujuanArg = obj?.optString("tujuan", "")?.trim()?.lowercase().orEmpty()
                    val reason = obj?.optString("reason", decisionJson.take(100))?.trim().orEmpty()

                    if (hybridTiru && action != "done") {
                        val mappedTujuan = when {
                            tujuanArg in com.example.ai.kotensor.otaktiru.OtakTiruFitur.TUJUAN -> tujuanArg
                            action in com.example.ai.kotensor.otaktiru.OtakTiruFitur.TUJUAN -> action
                            action in setOf("chop", "tebang") -> "tebang"
                            action in setOf("mine", "tambang") -> "tambang"
                            action in setOf("build", "bangun", "bangun_rumah", "bangun_istana") -> "bangun"
                            action in setOf("home", "pulang") -> "pulang"
                            action in setOf("guard", "jaga", "fight", "lawan") -> "lawan"
                            action in setOf("stop", "diam", "rest", "istirahat") -> "istirahat"
                            else -> "jelajah"
                        }
                        Minecraft120Bot.setTujuanTiru(mappedTujuan)
                        if (action == "chat" && messageArg.isNotBlank()) {
                            Minecraft120Bot.sendChat(messageArg)
                        }
                        Minecraft120Repository.updateCommand("AI Tiru: tujuan=$mappedTujuan")
                        Minecraft120Repository.updateResponse(reason.ifBlank { "Tujuan diatur ke $mappedTujuan" })
                        Minecraft120Repository.addLog("AI 1.2.0 (Hybrid Tiru) → tujuan=$mappedTujuan: $reason")
                    } else {
                        Minecraft120Repository.updateCommand("AI: $action${if (playerArg.isNotBlank()) " ($playerArg)" else ""}")
                        when {
                            action == "follow" || action == "ikuti" -> Minecraft120Bot.follow(playerArg)
                            action == "stop" || action == "diam" -> Minecraft120Bot.stop()
                            action == "come" || action == "sini" -> Minecraft120Bot.come()
                            action == "guard" || action == "jaga" -> Minecraft120Bot.guard()
                            action == "chop" || action == "tebang" -> Minecraft120Bot.chop()
                            action == "equip_sword" || action == "pedang" -> Minecraft120Bot.equipSword()
                            action == "jump" || action == "lompat" -> Minecraft120Bot.jump()
                            action == "pos" || action == "posisi" -> Minecraft120Bot.reportPosition()
                            action == "jadi_presiden" || action == "presiden" -> Minecraft120Bot.jadiPresiden()
                            action == "bangun_istana" || action == "istana" -> Minecraft120Bot.bangunIstana()
                            action == "bangun_rumah" || action == "rumah" ->
                                rancangLaluBangun(context, "$effectiveTask. $messageArg", preferCloudAi)
                            action == "pulang" -> Minecraft120Bot.pulang()
                            action == "pidato" -> Minecraft120Bot.pidato()
                            action == "hormat" -> Minecraft120Bot.hormat()
                            action.startsWith("kuasa:") -> {
                                val power = action.removePrefix("kuasa:").trim()
                                Minecraft120Bot.kuasa(power)
                            }
                            action == "chat" && messageArg.isNotBlank() -> Minecraft120Bot.sendChat(messageArg)
                            action == "done" -> Minecraft120Bot.stop()
                            else -> Minecraft120Bot.stop()
                        }
                        Minecraft120Repository.updateResponse(reason.ifBlank { "OK: $action" })
                        Minecraft120Repository.addLog("AI 1.2.0 → $action: $reason")
                    }

                    if (doneMarker || action == "done") {
                        Minecraft120Repository.addLog("AI Observer 1.2.0 selesai ([DONE])")
                        break
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Minecraft120Observer error: ${t.message}", t)
                    val msg = t.message ?: "Gagal menjalankan langkah AI Observer 1.2.0"
                    Minecraft120Repository.setError(msg)
                    Minecraft120Repository.addLog("Error AI Observer 1.2.0: $msg", isError = true)
                    if (t is IllegalStateException &&
                        (msg.contains("belum dimuat") || msg.contains("belum diatur"))
                    ) {
                        break
                    }
                }
                delay(intervalMs.coerceAtLeast(1000L))
            }
        } finally {
            Minecraft120Repository.setObserverRunning(false)
            Minecraft120Repository.addLog("AI Observer 1.2.0 berhenti")
        }
    }

    private val POLA_BANGUN = Regex(
        """\b(buat\w*|bikin\w*|bangun\w*|dirikan)\b.*\b(rumah|pondok|vila|villa|kastil|menara|gedung|toko|masjid|gereja|candi|pura|sekolah|jembatan|benteng)\b""",
        RegexOption.IGNORE_CASE
    )

    private val rumahSebelumnya = mutableListOf<String>()

    /** Panggilan AI kedua: khusus mengarang denah. Kalau gagal dibaca, pakai denah acak. */
    private suspend fun rancangLaluBangun(context: Context, permintaan: String, preferCloudAi: Boolean?) {
        Minecraft120Repository.addLog("AI merancang rumah... dijawab oleh: ${BlockWorldGameHelper.sumberAi(context, preferCloudAi)}")
        val jawaban = runCatching {
            BlockWorldGameHelper.generateDecisionWithAi(
                context = context,
                systemPrompt = Minecraft120Rancang.PROMPT,
                userPrompt = "Permintaan: $permintaan\n" +
                    "Harus berbeda dari yang sudah pernah dibuat: ${rumahSebelumnya.takeLast(5).joinToString().ifBlank { "-" }}\n" +
                    "Variasi nomor ${(1..999).random()}.",
                preferCloudAi = preferCloudAi,
                maksToken = 1200
            )
        }.getOrElse {
            Minecraft120Repository.addLog("AI gagal merancang: ${it.message}", isError = true)
            ""
        }
        val dariAi = Minecraft120Rancang.baca(jawaban)
        if (dariAi == null) {
            Minecraft120Repository.addLog("Denah AI tidak terbaca, pakai denah acak. Jawaban: ${jawaban.take(200)}", isError = true)
        }
        val rancangan = dariAi ?: Minecraft120Rancang.acak(ukuran = Minecraft120Rancang.ukuran(permintaan))
        rumahSebelumnya.add(rancangan.nama)
        Minecraft120Repository.addLog("Denah: ${rancangan.nama}, ${rancangan.bagian.size} bagian")
        if (!Minecraft120Repository.isObserverRunning.value) return   // tombol Stop ditekan
        Minecraft120Bot.bangunRumah(rancangan)
    }

    fun stopObserverLoop() {
        Minecraft120Repository.setObserverRunning(false)
    }
}

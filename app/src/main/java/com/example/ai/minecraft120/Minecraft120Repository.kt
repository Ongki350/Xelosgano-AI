package com.example.ai.minecraft120

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class TrackedPlayer120(
    val eid: Long,
    val name: String,
    val x: Float,
    val y: Float,
    val z: Float
)

data class TrackedMob120(
    val eid: Long,
    val typeId: Int,
    val name: String,
    val x: Float,
    val y: Float,
    val z: Float
)

data class DroppedItem120(
    val eid: Long,
    val itemId: Int,
    val x: Float,
    val y: Float,
    val z: Float
)

data class BuildProgress120(
    val label: String,
    val current: Int,
    val total: Int,
    val message: String
)

data class BotState120(
    val connected: Boolean = false,
    val loggedIn: Boolean = false,
    val encryptionActive: Boolean = false,
    val host: String = Minecraft120Repository.DEFAULT_HOST,
    val port: Int = Minecraft120Repository.DEFAULT_PORT,
    val botName: String = "SteveAI",
    val eid: Long = 0L,
    val raknetVersion: Int = 8,
    val x: Float = 0f,
    val y: Float = 64f,
    val z: Float = 0f,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val players: List<TrackedPlayer120> = emptyList(),
    val nearestPlayer: String = "-",
    val nearestDistance: Float = -1f,
    val mobs: List<TrackedMob120> = emptyList(),
    val nearestMob: String = "-",
    val nearestMobDistance: Float = -1f,
    val mode: String = "diam",
    val presiden: Boolean = false,
    val operator: Boolean = false,
    val istana: Boolean = false,
    val istanaStatus: String = "belum ada",
    val tasSummary: String = "kosong",
    val activeCommand: String = "idle",
    val queueSize: Int = 0,
    val pendingAckCount: Int = 0,
    val pingMs: Long = -1L,
    val statusMessage: String = "Belum terhubung",
    val modeTiru: Boolean = false,
    val tujuanTiru: String = "jelajah",
    val otakTiruLoaded: Boolean = false,
    val otakTiruAccuracy: Float = 0f,
    val lastPrediksiText: String = ""
) {
    fun toPromptSummary(): String {
        val posStr = String.format(Locale.US, "(%.1f, %.1f, %.1f)", x, y, z)
        val playersStr = if (players.isEmpty()) {
            "tidak ada pemain"
        } else {
            players.joinToString(", ") {
                "${it.name} @ (${String.format(Locale.US, "%.1f,%.1f,%.1f", it.x, it.y, it.z)})"
            }
        }
        val mobsStr = if (mobs.isEmpty()) {
            "tidak ada mob terdekat"
        } else {
            "$nearestMob (${String.format(Locale.US, "%.1f", nearestMobDistance)}m), total=${mobs.size}"
        }
        return buildString {
            appendLine("Terhubung: $connected | Login: $loggedIn | AES-256: $encryptionActive | EID: $eid | Protokol: 137")
            appendLine("Posisi: $posStr | Mode: $mode | Aksi: $activeCommand")
            if (modeTiru) {
                appendLine("Mode Tiru: AKTIF | Tujuan Tiru: $tujuanTiru | Prediksi: ${lastPrediksiText.ifBlank { "-" }}")
            }
            appendLine("Presiden: ${if (presiden) "ya" else "tidak"} | Operator: ${if (operator) "ya" else "tidak"} | Istana: $istanaStatus")
            appendLine("Pemain terdekat: $nearestPlayer (${if (nearestDistance >= 0f) String.format(Locale.US, "%.1f", nearestDistance) + "m" else "-"})")
            appendLine("Daftar pemain: $playersStr")
            appendLine("Mob: $mobsStr | Tas: $tasSummary")
            appendLine("Antrean: $queueSize | Ping: ${if (pingMs >= 0) "${pingMs}ms" else "-"}")
        }.trim()
    }
}

data class LogEntry120(
    val id: Long,
    val timestamp: String,
    val message: String,
    val isError: Boolean = false
)

/**
 * Repository StateFlow thread-safe untuk Minecraft PE 1.2.0 Bridge (protokol 137).
 */
object Minecraft120Repository {
    const val DEFAULT_HOST = "127.0.0.1"
    const val DEFAULT_PORT = 19132
    private const val MAX_LOGS = 120

    private val logIdGen = AtomicLong(1L)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Volatile
    private var stateSnapshot: BotState120 = BotState120()

    @Volatile
    var lastCommand: String = ""
        private set

    @Volatile
    var lastResponse: String = ""
        private set

    private val _botState = MutableStateFlow(BotState120())
    val botState: StateFlow<BotState120> = _botState.asStateFlow()

    private val _lastCommandFlow = MutableStateFlow("")
    val lastCommandFlow: StateFlow<String> = _lastCommandFlow.asStateFlow()

    private val _lastResponseFlow = MutableStateFlow("")
    val lastResponseFlow: StateFlow<String> = _lastResponseFlow.asStateFlow()

    private val _isObserverRunning = MutableStateFlow(false)
    val isObserverRunning: StateFlow<Boolean> = _isObserverRunning.asStateFlow()

    private val _currentTask = MutableStateFlow("ikuti pemain lalu jaga")
    val currentTask: StateFlow<String> = _currentTask.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _progress = MutableStateFlow<BuildProgress120?>(null)
    val progress: StateFlow<BuildProgress120?> = _progress.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry120>>(emptyList())
    val logs: StateFlow<List<LogEntry120>> = _logs.asStateFlow()

    fun updateState(state: BotState120) {
        stateSnapshot = state
        _botState.value = state
    }

    fun getState(): BotState120 = stateSnapshot

    fun updateCommand(command: String) {
        lastCommand = command
        _lastCommandFlow.value = command
    }

    fun updateResponse(response: String) {
        lastResponse = response
        _lastResponseFlow.value = response
    }

    fun setObserverRunning(running: Boolean) {
        _isObserverRunning.value = running
    }

    fun setCurrentTask(task: String) {
        _currentTask.value = task
    }

    fun setError(error: String?) {
        _lastError.value = error
    }

    fun updateProgress(label: String, current: Int, total: Int, message: String) {
        _progress.value = BuildProgress120(label, current, total.coerceAtLeast(1), message)
    }

    fun clearProgress() {
        _progress.value = null
    }

    fun addLog(message: String, isError: Boolean = false) {
        val ts = synchronized(timeFmt) { timeFmt.format(Date()) }
        val entry = LogEntry120(
            id = logIdGen.getAndIncrement(),
            timestamp = ts,
            message = message,
            isError = isError
        )
        _logs.value = (_logs.value + entry).takeLast(MAX_LOGS)
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}

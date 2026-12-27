package com.example.ai.minecraft090

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class TrackedPlayer090(
    val eid: Int,
    val name: String,
    val x: Float,
    val y: Float,
    val z: Float
)

data class PlacedBlock090(
    val x: Int,
    val y: Int,
    val z: Int,
    val blockId: Int = Minecraft090Packet.BATU,
    val meta: Int = 0
)

data class BotState090(
    val connected: Boolean = false,
    val loggedIn: Boolean = false,
    val host: String = Minecraft090Repository.DEFAULT_HOST,
    val port: Int = Minecraft090Repository.DEFAULT_PORT,
    val botName: String = "SteveAI",
    val eid: Int = 0,
    val raknetVersion: Int = 5,
    val x: Float = 0f,
    val y: Float = 64f,
    val z: Float = 0f,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val players: List<TrackedPlayer090> = emptyList(),
    val nearestPlayer: String = "-",
    val nearestDistance: Float = -1f,
    val targetPlayer: String = "",
    val placedBlocks: List<PlacedBlock090> = emptyList(),
    val rumahStatus: String = "belum ada",
    val activeCommand: String = "idle",
    val queueSize: Int = 0,
    val pendingAckCount: Int = 0,
    val pingMs: Long = -1L,
    val statusMessage: String = "Belum terhubung"
) {
    fun toPromptSummary(): String {
        val posStr = String.format(Locale.US, "(%.1f, %.1f, %.1f)", x, y, z)
        val playersStr = if (players.isEmpty()) {
            "tidak ada pemain terdeteksi"
        } else {
            players.joinToString(", ") {
                "${it.name} @ (${String.format(Locale.US, "%.1f,%.1f,%.1f", it.x, it.y, it.z)})"
            }
        }
        val nearestStr = if (nearestDistance >= 0f && nearestPlayer != "-") {
            "$nearestPlayer (${String.format(Locale.US, "%.1f", nearestDistance)} blok)"
        } else {
            "-"
        }
        return buildString {
            appendLine("Terhubung: $connected | Login: $loggedIn | EID: $eid | Protokol: 16")
            appendLine("Posisi SteveAI: $posStr | Aksi aktif: $activeCommand")
            appendLine("Pemain terdekat: $nearestStr")
            appendLine("Daftar pemain: $playersStr")
            appendLine("Bangunan terpasang: ${placedBlocks.size} blok | Rumah: $rumahStatus")
            appendLine("Antrean perintah: $queueSize | Ping: ${if (pingMs >= 0) "${pingMs}ms" else "-"}")
        }.trim()
    }
}

data class LogEntry090(
    val id: Long,
    val timestamp: String,
    val message: String,
    val isError: Boolean = false
)

/**
 * Thread-safe repository for Minecraft PE 0.9.0 Bridge (protocol 16).
 */
object Minecraft090Repository {
    const val DEFAULT_HOST = "127.0.0.1"
    const val DEFAULT_PORT = 19132
    private const val MAX_LOGS = 120

    private val logIdGen = AtomicLong(1L)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Volatile
    private var stateSnapshot: BotState090 = BotState090()

    @Volatile
    var lastCommand: String = ""
        private set

    @Volatile
    var lastResponse: String = ""
        private set

    @Volatile
    var rumah: String = "belum ada"
        private set

    private val _botState = MutableStateFlow(BotState090())
    val botState: StateFlow<BotState090> = _botState.asStateFlow()

    private val _lastCommandFlow = MutableStateFlow("")
    val lastCommandFlow: StateFlow<String> = _lastCommandFlow.asStateFlow()

    private val _lastResponseFlow = MutableStateFlow("")
    val lastResponseFlow: StateFlow<String> = _lastResponseFlow.asStateFlow()

    private val _rumahFlow = MutableStateFlow("belum ada")
    val rumahFlow: StateFlow<String> = _rumahFlow.asStateFlow()

    private val _isObserverRunning = MutableStateFlow(false)
    val isObserverRunning: StateFlow<Boolean> = _isObserverRunning.asStateFlow()

    private val _currentTask = MutableStateFlow("bangun rumah di dekat pemain")
    val currentTask: StateFlow<String> = _currentTask.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry090>>(emptyList())
    val logs: StateFlow<List<LogEntry090>> = _logs.asStateFlow()

    fun updateState(state: BotState090) {
        stateSnapshot = state
        _botState.value = state
    }

    fun getState(): BotState090 = stateSnapshot

    fun updateCommand(command: String) {
        lastCommand = command
        _lastCommandFlow.value = command
    }

    fun updateResponse(response: String) {
        lastResponse = response
        _lastResponseFlow.value = response
    }

    fun updateRumah(status: String) {
        rumah = status
        _rumahFlow.value = status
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

    fun addLog(message: String, isError: Boolean = false) {
        val ts = synchronized(timeFmt) { timeFmt.format(Date()) }
        val entry = LogEntry090(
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

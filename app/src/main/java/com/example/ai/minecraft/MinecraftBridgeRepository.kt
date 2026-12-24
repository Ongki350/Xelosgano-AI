package com.example.ai.minecraft

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class TrackedPlayer(
    val eid: Int,
    val name: String,
    val x: Float,
    val y: Float,
    val z: Float
)

data class PlacedBlockCoord(
    val x: Int,
    val y: Int,
    val z: Int,
    val blockId: Int = MinecraftPEPacket.BLOCK_COBBLESTONE
)

data class BotState(
    val connected: Boolean = false,
    val loggedIn: Boolean = false,
    val host: String = MinecraftBridgeRepository.DEFAULT_HOST,
    val port: Int = MinecraftBridgeRepository.DEFAULT_PORT,
    val botName: String = "SteveAI",
    val eid: Int = 0,
    val x: Float = 0f,
    val y: Float = 64f,
    val z: Float = 0f,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val players: List<TrackedPlayer> = emptyList(),
    val nearestPlayer: String = "-",
    val nearestDistance: Float = -1f,
    val targetPlayer: String = "",
    val placedBlocks: List<PlacedBlockCoord> = emptyList(),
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
            appendLine("Terhubung: $connected | Login: $loggedIn | EID: $eid")
            appendLine("Posisi SteveAI: $posStr | Aksi aktif: $activeCommand")
            appendLine("Pemain terdekat: $nearestStr")
            appendLine("Daftar pemain: $playersStr")
            appendLine("Bangunan terpasang (cobblestone): ${placedBlocks.size} blok")
            appendLine("Antrean perintah: $queueSize | Ping: ${if (pingMs >= 0) "${pingMs}ms" else "-"}")
        }.trim()
    }
}

data class MinecraftBridgeLogEntry(
    val id: Long,
    val timestamp: String,
    val message: String,
    val isError: Boolean = false
)

data class BridgeProgress(
    val task: String,
    val current: Int,
    val total: Int,
    val message: String
)

/**
 * Thread-safe repository holding live SteveAI state, last command, last response,
 * AI observer flags, and activity logs using @Volatile snapshots + StateFlow.
 */
object MinecraftBridgeRepository {
    const val DEFAULT_HOST = "127.0.0.1"
    const val DEFAULT_PORT = 19132
    private const val MAX_LOGS = 120

    private val logIdGen = AtomicLong(1L)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Volatile
    var botStateSnapshot: BotState = BotState()
        private set

    @Volatile
    var lastCommand: String = ""
        private set

    @Volatile
    var lastResponse: String = ""
        private set

    private val _botState = MutableStateFlow(BotState())
    val botState: StateFlow<BotState> = _botState.asStateFlow()

    private val _lastCommandFlow = MutableStateFlow("")
    val lastCommandFlow: StateFlow<String> = _lastCommandFlow.asStateFlow()

    private val _lastResponseFlow = MutableStateFlow("")
    val lastResponseFlow: StateFlow<String> = _lastResponseFlow.asStateFlow()

    private val _isObserverRunning = MutableStateFlow(false)
    val isObserverRunning: StateFlow<Boolean> = _isObserverRunning.asStateFlow()

    private val _currentTask = MutableStateFlow("ikuti pemain terdekat lalu lompat")
    val currentTask: StateFlow<String> = _currentTask.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _logs = MutableStateFlow<List<MinecraftBridgeLogEntry>>(emptyList())
    val logs: StateFlow<List<MinecraftBridgeLogEntry>> = _logs.asStateFlow()

    private val _progress = MutableStateFlow<BridgeProgress?>(null)
    val progress: StateFlow<BridgeProgress?> = _progress.asStateFlow()

    fun updateBotState(state: BotState) {
        botStateSnapshot = state
        _botState.value = state
    }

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

    fun updateProgress(task: String, current: Int, total: Int, message: String) {
        _progress.value = BridgeProgress(task, current, total, message)
    }

    fun clearProgress() {
        _progress.value = null
    }

    fun addLog(message: String, isError: Boolean = false) {
        val ts = synchronized(timeFmt) { timeFmt.format(Date()) }
        val entry = MinecraftBridgeLogEntry(
            id = logIdGen.getAndIncrement(),
            timestamp = ts,
            message = message,
            isError = isError
        )
        val updated = (_logs.value + entry).takeLast(MAX_LOGS)
        _logs.value = updated
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}

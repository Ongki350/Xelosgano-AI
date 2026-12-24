package com.example.ai.games

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GodotLogEntry(
    val timestamp: String,
    val direction: String, // "TX", "RX", "SYS", "ERR"
    val summary: String,
    val detail: String = ""
)

object GodotBridgeRepository {
    private const val MAX_LOGS = 60
    private val lock = Any()

    @Volatile
    private var lastCommandRef: GodotCommand? = null

    @Volatile
    private var lastResponseRef: GodotResponse? = null

    @Volatile
    private var lastStateRef: GodotState? = null

    private val _serverUrl = MutableStateFlow(GodotBridgeClient.DEFAULT_URL)
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private val _isConnected = MutableStateFlow<Boolean?>(null)
    val isConnected: StateFlow<Boolean?> = _isConnected.asStateFlow()

    private val _isObserverRunning = MutableStateFlow(false)
    val isObserverRunning: StateFlow<Boolean> = _isObserverRunning.asStateFlow()

    private val _lastCommand = MutableStateFlow<GodotCommand?>(null)
    val lastCommand: StateFlow<GodotCommand?> = _lastCommand.asStateFlow()

    private val _lastResponse = MutableStateFlow<GodotResponse?>(null)
    val lastResponse: StateFlow<GodotResponse?> = _lastResponse.asStateFlow()

    private val _lastState = MutableStateFlow<GodotState?>(null)
    val lastState: StateFlow<GodotState?> = _lastState.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _currentTask = MutableStateFlow("jelajahi dunia dan kumpulkan kayu")
    val currentTask: StateFlow<String> = _currentTask.asStateFlow()

    private val _logs = MutableStateFlow<List<GodotLogEntry>>(emptyList())
    val logs: StateFlow<List<GodotLogEntry>> = _logs.asStateFlow()

    private fun nowTime(): String {
        return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
    }

    fun setServerUrl(url: String) {
        synchronized(lock) {
            _serverUrl.value = url
        }
    }

    fun setConnected(connected: Boolean?) {
        synchronized(lock) {
            _isConnected.value = connected
        }
    }

    fun setObserverRunning(running: Boolean) {
        synchronized(lock) {
            _isObserverRunning.value = running
        }
    }

    fun setCurrentTask(task: String) {
        synchronized(lock) {
            _currentTask.value = task
        }
    }

    fun setError(error: String?) {
        synchronized(lock) {
            _lastError.value = error
        }
    }

    fun updateCommand(command: GodotCommand) {
        synchronized(lock) {
            lastCommandRef = command
            _lastCommand.value = command
            appendLogLocked(
                GodotLogEntry(
                    timestamp = nowTime(),
                    direction = "TX",
                    summary = "POST /command → ${command.action}",
                    detail = command.toJsonString()
                )
            )
        }
    }

    fun updateResponse(response: GodotResponse) {
        synchronized(lock) {
            lastResponseRef = response
            _lastResponse.value = response
            if (response.state != null) {
                lastStateRef = response.state
                _lastState.value = response.state
            }
            if (!response.success) {
                _lastError.value = response.message
            } else {
                _lastError.value = null
            }
            appendLogLocked(
                GodotLogEntry(
                    timestamp = nowTime(),
                    direction = if (response.success) "RX" else "ERR",
                    summary = "${if (response.success) "OK" else "FAIL"}: ${response.message}",
                    detail = response.rawBody.take(240)
                )
            )
        }
    }

    fun updateState(state: GodotState) {
        synchronized(lock) {
            lastStateRef = state
            _lastState.value = state
        }
    }

    fun getLastCommand(): GodotCommand? = lastCommandRef

    fun getLastResponse(): GodotResponse? = lastResponseRef

    fun getLastState(): GodotState? = lastStateRef

    fun addSystemLog(summary: String, detail: String = "", isError: Boolean = false) {
        synchronized(lock) {
            appendLogLocked(
                GodotLogEntry(
                    timestamp = nowTime(),
                    direction = if (isError) "ERR" else "SYS",
                    summary = summary,
                    detail = detail
                )
            )
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            _logs.value = emptyList()
        }
    }

    private fun appendLogLocked(entry: GodotLogEntry) {
        val current = _logs.value
        val next = (listOf(entry) + current).take(MAX_LOGS)
        _logs.value = next
    }
}

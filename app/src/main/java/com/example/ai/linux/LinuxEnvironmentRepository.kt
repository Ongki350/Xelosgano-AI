package com.example.ai.linux

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * StateFlow repository untuk layar Linux Sandbox & AI Agent Linux Observer.
 * Terpisah penuh dari File Inti dan fitur Minecraft.
 */
object LinuxEnvironmentRepository {
    private const val MAX_LOGS = 250

    private val _runtimeInfo = MutableStateFlow(LinuxRuntimeInfo())
    val runtimeInfo: StateFlow<LinuxRuntimeInfo> = _runtimeInfo.asStateFlow()

    private val _selectedMode = MutableStateFlow(LinuxMode.AUTO)
    val selectedMode: StateFlow<LinuxMode> = _selectedMode.asStateFlow()

    private val _workingDir = MutableStateFlow("/root")
    val workingDir: StateFlow<String> = _workingDir.asStateFlow()

    private val _bindHostStorage = MutableStateFlow(false)
    val bindHostStorage: StateFlow<Boolean> = _bindHostStorage.asStateFlow()

    private val _isExecuting = MutableStateFlow(false)
    val isExecuting: StateFlow<Boolean> = _isExecuting.asStateFlow()

    private val _installProgress = MutableStateFlow(RootfsInstallProgress())
    val installProgress: StateFlow<RootfsInstallProgress> = _installProgress.asStateFlow()

    private val _lastResult = MutableStateFlow<LinuxExecResult?>(null)
    val lastResult: StateFlow<LinuxExecResult?> = _lastResult.asStateFlow()

    private val _logs = MutableStateFlow<List<LinuxLogEntry>>(emptyList())
    val logs: StateFlow<List<LinuxLogEntry>> = _logs.asStateFlow()

    private val _isObserverRunning = MutableStateFlow(false)
    val isObserverRunning: StateFlow<Boolean> = _isObserverRunning.asStateFlow()

    private val _currentTask = MutableStateFlow("cek versi OS Linux, arsitektur CPU, dan ruang disk")
    val currentTask: StateFlow<String> = _currentTask.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun updateRuntimeInfo(info: LinuxRuntimeInfo) {
        _runtimeInfo.value = info
    }

    fun setSelectedMode(mode: LinuxMode) {
        _selectedMode.value = mode
    }

    fun setWorkingDir(dir: String) {
        val clean = dir.trim().ifBlank { "/root" }
        _workingDir.value = if (clean.startsWith("/")) clean else "/$clean"
    }

    fun setBindHostStorage(enabled: Boolean) {
        _bindHostStorage.value = enabled
    }

    fun setExecuting(running: Boolean) {
        _isExecuting.value = running
    }

    fun setInstallProgress(progress: RootfsInstallProgress) {
        _installProgress.value = progress
    }

    fun updateLastResult(result: LinuxExecResult) {
        _lastResult.value = result
    }

    fun setObserverRunning(running: Boolean) {
        _isObserverRunning.value = running
    }

    fun setCurrentTask(task: String) {
        _currentTask.value = task
    }

    fun setError(message: String?) {
        _lastError.value = message
    }

    fun addLog(
        text: String,
        isError: Boolean = false,
        isCommand: Boolean = false,
        exitCode: Int? = null,
        durationMs: Long? = null
    ) {
        val entry = LinuxLogEntry(
            text = text,
            isError = isError,
            isCommand = isCommand,
            exitCode = exitCode,
            durationMs = durationMs
        )
        val current = _logs.value
        _logs.value = if (current.size >= MAX_LOGS) {
            current.drop(current.size - MAX_LOGS + 1) + entry
        } else {
            current + entry
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}

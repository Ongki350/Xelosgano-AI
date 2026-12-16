package com.example.ai

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

data class ChatListState(
    val sessions: List<ChatSession> = emptyList(),
    val isLoading: Boolean = false,
    val selectedExecutionMode: String = "CUSTOM",
    val selectedProfile: String = "general",
    val availableProfiles: List<String> = listOf("general", "whatsapp", "facebook"),
    val activeProfileTemplateCount: Int = 0,
    val newTaskInput: String = "",
    val isTaskRunning: Boolean = false
)

data class DangerousCommandPrompt(
    val toolName: String,
    val command: String
)

data class ChatDetailState(
    val session: ChatSession? = null,
    val isGenerating: Boolean = false,
    val streamingText: String? = null,
    val error: String? = null,
    val attachedFileName: String? = null,
    val attachedFileContent: String? = null,
    val attachedFilePath: String? = null,
    val attachedFileSizeBytes: Long? = null,
    val isZipAttachment: Boolean = false,
    val lastAttachedZipPath: String? = null,
    val attachedImageBytes: ByteArray? = null,
    val attachedImageWidth: Int = 0,
    val attachedImageHeight: Int = 0,
    val attachedImageUri: Uri? = null,
    val selectedKitab: String? = null,
    val availableKitabs: List<String> = emptyList(),
    val isRetrievalOnlyMode: Boolean = false,
    val rootAgentEnabled: Boolean = false,
    val isRootAvailable: Boolean = false,
    val isTaskRunning: Boolean = false,
    val newTaskInput: String = "",
    val isWebSearchEnabled: Boolean = false,
    val isSearchingWeb: Boolean = false,
    val isTurboModeEnabled: Boolean = false,
    val isCloudAiEnabled: Boolean = false,
    val isTtsEnabled: Boolean = false,
    val isTranslatorEnabled: Boolean = false,
    val isDebating: Boolean = false,
    val debateRounds: Int = 3,
    val debateProgress: String? = null,
    val debateSystemPromptA: String = DualModelDebateHelper.DEFAULT_SYSTEM_PROMPT_A,
    val debateSystemPromptB: String = DualModelDebateHelper.DEFAULT_SYSTEM_PROMPT_B,
    val pendingDangerousCommand: DangerousCommandPrompt? = null,
    val agentPlanEstimatedIterations: Int? = null,
    val agentPlanSteps: List<String> = emptyList(),
    val agentCurrentIteration: Int = 0,
    val agentCurrentMaxIterations: Int = 0,
    val agentIsAiEstimate: Boolean = false,
    val agentExtendNotice: String? = null,
    val canContinueAgent: Boolean = false
)

class ChatViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val PREF_DEBATE = "dual_model_debate_prefs"
        private const val KEY_DEBATE_ROUNDS = "debate_rounds"
    }

    private val _listState = MutableStateFlow(ChatListState())
    val listState: StateFlow<ChatListState> = _listState.asStateFlow()

    private val _detailState = MutableStateFlow(ChatDetailState())
    val detailState: StateFlow<ChatDetailState> = _detailState.asStateFlow()

    private var currentGenerationJob: Job? = null
    private var ttsManager: TtsManager? = null
    private var dangerousCommandDeferred: kotlinx.coroutines.CompletableDeferred<Boolean>? = null

    fun resolveDangerousCommand(allowed: Boolean) {
        _detailState.update { it.copy(pendingDangerousCommand = null) }
        val deferred = dangerousCommandDeferred
        dangerousCommandDeferred = null
        deferred?.complete(allowed)
    }

    private suspend fun requestDangerousCommandApproval(toolName: String, command: String): Boolean {
        dangerousCommandDeferred?.complete(false)
        val deferred = kotlinx.coroutines.CompletableDeferred<Boolean>()
        dangerousCommandDeferred = deferred
        _detailState.update {
            it.copy(
                pendingDangerousCommand = DangerousCommandPrompt(toolName = toolName, command = command),
                streamingText = "🛡️ Mode Aman: Menunggu konfirmasi Anda untuk perintah shell..."
            )
        }
        return try {
            deferred.await()
        } finally {
            _detailState.update { it.copy(pendingDangerousCommand = null) }
            if (dangerousCommandDeferred === deferred) {
                dangerousCommandDeferred = null
            }
        }
    }

    init {
        VectorStore.init(getApplication())
        checkRootStatus()
        ttsManager = TtsManager().apply { init(getApplication()) }
        val savedDebateRounds = getApplication<Application>()
            .getSharedPreferences(PREF_DEBATE, Context.MODE_PRIVATE)
            .getInt(KEY_DEBATE_ROUNDS, 3)
            .coerceIn(1, DualModelDebateHelper.MAX_DEBATE_ROUNDS)
        _detailState.update {
            it.copy(
                isTranslatorEnabled = OfflineTranslatorHelper.isEnabled(getApplication()),
                debateRounds = savedDebateRounds
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            OfflineTranslatorHelper.loadDictionary(getApplication())
            val profiles = CommandDictionary.loadAvailableProfiles(getApplication())
            val templates = CommandDictionary.loadProfile(getApplication(), _listState.value.selectedProfile)
            _listState.update {
                it.copy(
                    availableProfiles = profiles,
                    activeProfileTemplateCount = templates.size
                )
            }
        }
    }

    fun toggleTts() {
        _detailState.update {
            val newState = !it.isTtsEnabled
            if (!newState) {
                ttsManager?.stop()
            }
            it.copy(isTtsEnabled = newState)
        }
    }

    fun toggleTranslator() {
        val newState = !OfflineTranslatorHelper.isEnabled(getApplication())
        OfflineTranslatorHelper.setEnabled(getApplication(), newState)
        _detailState.update { it.copy(isTranslatorEnabled = newState) }
    }

    fun checkRootStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            val hasRoot = RootShellExecutor.checkRoot()
            _detailState.update { it.copy(isRootAvailable = hasRoot) }
        }
    }

    fun toggleRootAgent() {
        _detailState.update {
            if (!it.isRootAvailable) {
                it.copy(
                    rootAgentEnabled = false,
                    error = "Akses Root (su) tidak terdeteksi di perangkat ini."
                )
            } else {
                it.copy(rootAgentEnabled = !it.rootAgentEnabled)
            }
        }
    }

    fun toggleWebSearch() {
        _detailState.update { it.copy(isWebSearchEnabled = !it.isWebSearchEnabled) }
    }

    fun toggleTurboMode() {
        _detailState.update {
            if (!it.isRootAvailable) {
                it.copy(
                    isTurboModeEnabled = false,
                    error = "Root tidak tersedia. Turbo Mode membutuhkan akses Root."
                )
            } else {
                it.copy(isTurboModeEnabled = !it.isTurboModeEnabled)
            }
        }
    }

    fun toggleCloudAi() {
        _detailState.update { it.copy(isCloudAiEnabled = !it.isCloudAiEnabled) }
    }

    fun setCloudAiEnabled(enabled: Boolean) {
        _detailState.update { it.copy(isCloudAiEnabled = enabled) }
    }

    suspend fun applyTurboBoost() = withContext(Dispatchers.IO) {
        try {
            RootShellExecutor.execute(
                "for i in 0 1 2 3 4 5 6 7; do echo performance > /sys/devices/system/cpu/cpu\$i/cpufreq/scaling_governor 2>/dev/null; done; sync; echo 3 > /proc/sys/vm/drop_caches"
            )
        } catch (t: Throwable) {
            Log.e("ChatViewModel", "Gagal apply turbo boost", t)
        }
    }

    suspend fun revertTurboBoost() = withContext(Dispatchers.IO) {
        try {
            RootShellExecutor.execute(
                "for i in 0 1 2 3 4 5 6 7; do echo schedutil > /sys/devices/system/cpu/cpu\$i/cpufreq/scaling_governor 2>/dev/null; done"
            )
        } catch (t: Throwable) {
            Log.e("ChatViewModel", "Gagal revert turbo boost", t)
        }
    }

    fun setRootAgentEnabled(enabled: Boolean) {
        _detailState.update {
            if (enabled && !it.isRootAvailable) {
                it.copy(
                    rootAgentEnabled = false,
                    error = "Akses Root (su) tidak terdeteksi di perangkat ini."
                )
            } else {
                it.copy(rootAgentEnabled = enabled)
            }
        }
    }

    fun stopRootAgent() {
        dangerousCommandDeferred?.complete(false)
        dangerousCommandDeferred = null
        _detailState.update {
            it.copy(
                rootAgentEnabled = false,
                isGenerating = false,
                isDebating = false,
                debateProgress = null,
                streamingText = null,
                isTaskRunning = false,
                pendingDangerousCommand = null,
                canContinueAgent = false
            )
        }
        _listState.update { it.copy(isTaskRunning = false) }
        currentGenerationJob?.cancel()
        currentGenerationJob = null
    }

    fun continueAgentTask() {
        val current = _detailState.value
        val activeSession = current.session ?: return
        if (current.isGenerating) return
        if (!current.rootAgentEnabled && current.isRootAvailable) {
            _detailState.update { it.copy(rootAgentEnabled = true) }
        }
        _detailState.update { it.copy(canContinueAgent = false) }
        sendMessage(
            sessionId = activeSession.id,
            userText = "Lanjutkan tugas sebelumnya dari progres terakhir hingga selesai. Jika masih butuh iterasi tambahan gunakan [EXTEND +N], lalu akhiri dengan [DONE].",
            filterKitab = current.selectedKitab,
            isAgentContinuation = true
        )
    }

    fun updateNewTaskInput(text: String) {
        _listState.update { it.copy(newTaskInput = text) }
        _detailState.update { it.copy(newTaskInput = text) }
    }

    fun addTask(description: String, targetSessionId: String? = null) {
        val trimmed = description.trim()
        if (trimmed.isEmpty()) return

        val sId = targetSessionId ?: _detailState.value.session?.id ?: return
        val currentSessions = _listState.value.sessions.toMutableList()
        val index = currentSessions.indexOfFirst { it.id == sId }
        val targetSession = if (index >= 0) currentSessions[index] else _detailState.value.session ?: return

        val newTask = AgentTask(
            id = UUID.randomUUID().toString(),
            description = trimmed,
            isCompleted = false
        )
        val updatedQueue = targetSession.taskQueue + newTask
        val updatedSession = targetSession.copy(
            taskQueue = updatedQueue,
            updatedAt = System.currentTimeMillis()
        )

        if (index >= 0) {
            currentSessions[index] = updatedSession
        }
        _listState.update { it.copy(sessions = currentSessions, newTaskInput = "") }
        _detailState.update {
            if (it.session?.id == sId) {
                it.copy(session = updatedSession, newTaskInput = "")
            } else {
                it.copy(newTaskInput = "")
            }
        }
        viewModelScope.launch {
            ChatStorage.saveSessions(getApplication(), currentSessions)
        }
    }

    fun removeTask(taskId: String, targetSessionId: String? = null) {
        val sId = targetSessionId ?: _detailState.value.session?.id ?: return
        val currentSessions = _listState.value.sessions.toMutableList()
        val index = currentSessions.indexOfFirst { it.id == sId }
        val targetSession = if (index >= 0) currentSessions[index] else _detailState.value.session ?: return

        val updatedQueue = targetSession.taskQueue.filterNot { it.id == taskId }
        val newIndex = targetSession.currentTaskIndex.coerceAtMost(maxOf(0, updatedQueue.size - 1))
        val updatedSession = targetSession.copy(
            taskQueue = updatedQueue,
            currentTaskIndex = if (updatedQueue.isEmpty()) 0 else newIndex,
            updatedAt = System.currentTimeMillis()
        )

        if (index >= 0) {
            currentSessions[index] = updatedSession
        }
        _listState.update { it.copy(sessions = currentSessions) }
        _detailState.update {
            if (it.session?.id == sId) {
                it.copy(session = updatedSession)
            } else it
        }
        viewModelScope.launch {
            ChatStorage.saveSessions(getApplication(), currentSessions)
        }
    }

    fun clearTasks(targetSessionId: String? = null) {
        val sId = targetSessionId ?: _detailState.value.session?.id ?: return
        val currentSessions = _listState.value.sessions.toMutableList()
        val index = currentSessions.indexOfFirst { it.id == sId }
        val targetSession = if (index >= 0) currentSessions[index] else _detailState.value.session ?: return

        val updatedSession = targetSession.copy(
            taskQueue = emptyList(),
            currentTaskIndex = 0,
            updatedAt = System.currentTimeMillis()
        )

        if (index >= 0) {
            currentSessions[index] = updatedSession
        }
        _listState.update { it.copy(sessions = currentSessions) }
        _detailState.update {
            if (it.session?.id == sId) {
                it.copy(session = updatedSession)
            } else it
        }
        viewModelScope.launch {
            ChatStorage.saveSessions(getApplication(), currentSessions)
        }
    }

    fun stopTaskQueue() {
        _listState.update { it.copy(isTaskRunning = false) }
        _detailState.update { it.copy(isTaskRunning = false) }
    }

    fun startTaskQueue(sessionId: String) {
        val session = _listState.value.sessions.find { it.id == sessionId }
            ?: _detailState.value.session
            ?: return

        if (session.taskQueue.isEmpty()) {
            _detailState.update { it.copy(error = "Daftar antrean tugas masih kosong. Tambahkan tugas terlebih dahulu.") }
            return
        }

        _listState.update { it.copy(isTaskRunning = true) }
        _detailState.update {
            it.copy(
                rootAgentEnabled = true,
                isTaskRunning = true,
                error = null
            )
        }

        var currentTasks = session.taskQueue
        var targetIndex = session.currentTaskIndex
        if (targetIndex >= currentTasks.size || currentTasks.all { it.isCompleted }) {
            currentTasks = currentTasks.map { it.copy(isCompleted = false) }
            targetIndex = 0
            val resetSession = session.copy(taskQueue = currentTasks, currentTaskIndex = 0)
            val updatedList = _listState.value.sessions.map { if (it.id == sessionId) resetSession else it }
            _listState.update { it.copy(sessions = updatedList) }
            _detailState.update { it.copy(session = resetSession) }
            viewModelScope.launch {
                ChatStorage.saveSessions(getApplication(), updatedList)
            }
        }

        val firstTask = currentTasks[targetIndex]
        val taskPrompt = "Tugas ${targetIndex + 1}: ${firstTask.description}. Berikan perintah [SHELL] untuk mengeksekusinya."

        sendMessage(sessionId, taskPrompt)
    }

    suspend fun loadSessions() {
        _listState.update { it.copy(isLoading = true) }
        val loaded = withContext(Dispatchers.IO) {
            ChatStorage.loadSessions(getApplication())
        }
        _listState.update {
            it.copy(
                sessions = loaded,
                isLoading = false
            )
        }
        val currentDetailId = _detailState.value.session?.id
        if (currentDetailId != null) {
            val updatedDetailSession = loaded.find { it.id == currentDetailId }
            if (updatedDetailSession != null) {
                _detailState.update { it.copy(session = updatedDetailSession) }
            }
        }
    }

    fun refreshAvailableKitabs() {
        viewModelScope.launch {
            val kitabs = try {
                withContext(Dispatchers.IO) {
                    VectorStore.init(getApplication())
                    VectorStore.getIndexedFiles()
                }
            } catch (_: Throwable) {
                emptyList()
            }
            _detailState.update { state ->
                val validSelected = if (state.selectedKitab != null && state.selectedKitab in kitabs) {
                    state.selectedKitab
                } else {
                    null
                }
                state.copy(
                    availableKitabs = kitabs,
                    selectedKitab = validSelected
                )
            }
        }
    }

    fun setSelectedKitab(kitab: String?) {
        _detailState.update { it.copy(selectedKitab = kitab) }
    }

    fun setRetrievalOnlyMode(enabled: Boolean) {
        _detailState.update { it.copy(isRetrievalOnlyMode = enabled) }
    }

    fun toggleRetrievalOnlyMode() {
        _detailState.update { it.copy(isRetrievalOnlyMode = !it.isRetrievalOnlyMode) }
    }

    fun setExecutionMode(mode: String) {
        _listState.update { it.copy(selectedExecutionMode = mode) }
    }

    fun setProfile(profile: String) {
        val norm = profile.lowercase().trim().ifEmpty { "general" }
        viewModelScope.launch {
            val templates = CommandDictionary.loadProfile(getApplication(), norm)
            _listState.update {
                it.copy(
                    selectedProfile = norm,
                    activeProfileTemplateCount = templates.size
                )
            }
        }
    }

    fun loadAvailableProfiles() {
        viewModelScope.launch {
            val profiles = CommandDictionary.loadAvailableProfiles(getApplication())
            _listState.update { it.copy(availableProfiles = profiles) }
        }
    }

    fun createNewSession(): String {
        val now = System.currentTimeMillis()
        val mode = _listState.value.selectedExecutionMode
        val profile = _listState.value.selectedProfile
        val newSession = ChatSession(
            id = UUID.randomUUID().toString(),
            title = "Percakapan Baru",
            messages = emptyList(),
            createdAt = now,
            updatedAt = now,
            executionMode = mode,
            profileName = profile,
            taskQueue = emptyList(),
            currentTaskIndex = 0
        )
        val updatedList = listOf(newSession) + _listState.value.sessions
        _listState.update { it.copy(sessions = updatedList) }

        val kitabs = try {
            VectorStore.init(getApplication())
            VectorStore.getIndexedFiles()
        } catch (_: Throwable) {
            emptyList()
        }

        _detailState.update {
            it.copy(
                session = newSession,
                streamingText = null,
                error = null,
                attachedFileName = null,
                attachedFileContent = null,
                selectedKitab = null,
                availableKitabs = kitabs,
                isTaskRunning = false,
                agentPlanEstimatedIterations = null,
                agentPlanSteps = emptyList(),
                agentCurrentIteration = 0,
                agentCurrentMaxIterations = 0,
                agentIsAiEstimate = false,
                agentExtendNotice = null,
                canContinueAgent = false
            )
        }

        viewModelScope.launch {
            ChatStorage.saveSessions(getApplication(), updatedList)
        }
        return newSession.id
    }

    fun openSession(sessionId: String) {
        viewModelScope.launch {
            val kitabs = try {
                withContext(Dispatchers.IO) {
                    VectorStore.init(getApplication())
                    VectorStore.getIndexedFiles()
                }
            } catch (_: Throwable) {
                emptyList()
            }

            val existing = _listState.value.sessions.find { it.id == sessionId }
            if (existing != null) {
                _detailState.update { state ->
                    val validSelected = if (state.selectedKitab != null && state.selectedKitab in kitabs) {
                        state.selectedKitab
                    } else {
                        null
                    }
                    state.copy(
                        session = existing,
                        error = null,
                        availableKitabs = kitabs,
                        selectedKitab = validSelected,
                        agentPlanEstimatedIterations = null,
                        agentPlanSteps = emptyList(),
                        agentCurrentIteration = 0,
                        agentCurrentMaxIterations = 0,
                        agentIsAiEstimate = false,
                        agentExtendNotice = null,
                        canContinueAgent = false
                    )
                }
            } else {
                val allSessions = ChatStorage.loadSessions(getApplication())
                _listState.update { it.copy(sessions = allSessions) }
                val target = allSessions.find { it.id == sessionId }
                _detailState.update { state ->
                    val validSelected = if (state.selectedKitab != null && state.selectedKitab in kitabs) {
                        state.selectedKitab
                    } else {
                        null
                    }
                    state.copy(
                        session = target,
                        error = null,
                        availableKitabs = kitabs,
                        selectedKitab = validSelected,
                        agentPlanEstimatedIterations = null,
                        agentPlanSteps = emptyList(),
                        agentCurrentIteration = 0,
                        agentCurrentMaxIterations = 0,
                        agentIsAiEstimate = false,
                        agentExtendNotice = null,
                        canContinueAgent = false
                    )
                }
            }
        }
    }

    fun attachFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val attachmentData = withContext(Dispatchers.IO) {
                    val name = FileTextReader.getFileName(context, uri)
                    val mimeType = try {
                        context.contentResolver.getType(uri)?.lowercase()
                    } catch (_: Throwable) {
                        null
                    }
                    val isZip = name.lowercase().endsWith(".zip") ||
                        (mimeType != null && mimeType.contains("zip"))

                    if (isZip) {
                        val attachmentsDir = File(context.cacheDir, "attachments").apply { mkdirs() }
                        val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            .ifBlank { "archive.zip" }
                        val destFile = File(attachmentsDir, "${System.currentTimeMillis()}_$safeName")
                        val inputStream = if (uri.scheme == "file") {
                            java.io.FileInputStream(File(uri.path ?: ""))
                        } else {
                            context.contentResolver.openInputStream(uri)
                        } ?: throw IOException("Tidak dapat membaca file ZIP dari URI")

                        inputStream.use { input ->
                            java.io.FileOutputStream(destFile).use { output ->
                                input.copyTo(output)
                            }
                        }

                        val sizeBytes = destFile.length()
                        val zipPath = destFile.absolutePath
                        val zipContextText =
                            "User melampirkan file ZIP di: $zipPath (ukuran: ${formatAttachmentSize(sizeBytes)})"
                        AttachmentLoadResult(
                            name = name,
                            content = zipContextText,
                            zipPath = zipPath,
                            sizeBytes = sizeBytes,
                            isZip = true
                        )
                    } else {
                        val content = FileTextReader.readTextFromUri(context, uri)
                        val sizeBytes = queryUriFileSize(context, uri)
                        AttachmentLoadResult(
                            name = name,
                            content = content,
                            zipPath = null,
                            sizeBytes = sizeBytes,
                            isZip = false
                        )
                    }
                }

                _detailState.update {
                    it.copy(
                        attachedFileName = attachmentData.name,
                        attachedFileContent = attachmentData.content,
                        attachedFilePath = attachmentData.zipPath,
                        attachedFileSizeBytes = attachmentData.sizeBytes,
                        isZipAttachment = attachmentData.isZip,
                        lastAttachedZipPath = attachmentData.zipPath ?: it.lastAttachedZipPath,
                        error = null
                    )
                }
            } catch (t: Throwable) {
                _detailState.update {
                    it.copy(error = "Gagal baca file: ${t.message}")
                }
            }
        }
    }

    fun clearAttachment() {
        _detailState.update {
            it.copy(
                attachedFileName = null,
                attachedFileContent = null,
                attachedFilePath = null,
                attachedFileSizeBytes = null,
                isZipAttachment = false
            )
        }
    }

    fun attachImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val rgbData = withContext(Dispatchers.IO) {
                    val inputStream = if (uri.scheme == "file") {
                        java.io.FileInputStream(java.io.File(uri.path ?: ""))
                    } else {
                        context.contentResolver.openInputStream(uri)
                    } ?: throw IOException("Tidak dapat membaca gambar dari URI")
                    val originalBitmap = BitmapFactory.decodeStream(inputStream)
                    inputStream.close()
                    if (originalBitmap == null) {
                        throw IOException("Gagal mendecode gambar")
                    }

                    // Resize ke ukuran yang wajar untuk VLM (maksimal 768px pada sisi terpanjang)
                    val maxDim = 768
                    val width = originalBitmap.width
                    val height = originalBitmap.height
                    val scaledBitmap = if (width > maxDim || height > maxDim) {
                        val scale = maxDim.toFloat() / maxOf(width, height)
                        val newW = (width * scale).toInt().coerceAtLeast(1)
                        val newH = (height * scale).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(originalBitmap, newW, newH, true)
                    } else {
                        originalBitmap
                    }

                    val finalW = scaledBitmap.width
                    val finalH = scaledBitmap.height
                    val pixels = IntArray(finalW * finalH)
                    scaledBitmap.getPixels(pixels, 0, finalW, 0, 0, finalW, finalH)

                    val rgbBytes = ByteArray(finalW * finalH * 3)
                    var byteIdx = 0
                    for (p in pixels) {
                        val r = (p shr 16) and 0xFF
                        val g = (p shr 8) and 0xFF
                        val b = p and 0xFF
                        rgbBytes[byteIdx++] = r.toByte()
                        rgbBytes[byteIdx++] = g.toByte()
                        rgbBytes[byteIdx++] = b.toByte()
                    }
                    Triple(rgbBytes, finalW, finalH)
                }

                _detailState.update {
                    it.copy(
                        attachedImageBytes = rgbData.first,
                        attachedImageWidth = rgbData.second,
                        attachedImageHeight = rgbData.third,
                        attachedImageUri = uri,
                        error = null
                    )
                }
            } catch (t: Throwable) {
                Log.e("ChatViewModel", "Gagal memuat gambar", t)
                _detailState.update {
                    it.copy(error = "Gagal memuat gambar: ${t.message ?: "Unknown error"}")
                }
            }
        }
    }

    fun attachBitmap(context: Context, bitmap: Bitmap) {
        viewModelScope.launch {
            try {
                val rgbData = withContext(Dispatchers.IO) {
                    val maxDim = 768
                    val width = bitmap.width
                    val height = bitmap.height
                    val scaledBitmap = if (width > maxDim || height > maxDim) {
                        val scale = maxDim.toFloat() / maxOf(width, height)
                        val newW = (width * scale).toInt().coerceAtLeast(1)
                        val newH = (height * scale).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(bitmap, newW, newH, true)
                    } else {
                        bitmap
                    }

                    val finalW = scaledBitmap.width
                    val finalH = scaledBitmap.height
                    val pixels = IntArray(finalW * finalH)
                    scaledBitmap.getPixels(pixels, 0, finalW, 0, 0, finalW, finalH)

                    val rgbBytes = ByteArray(finalW * finalH * 3)
                    var byteIdx = 0
                    for (p in pixels) {
                        val r = (p shr 16) and 0xFF
                        val g = (p shr 8) and 0xFF
                        val b = p and 0xFF
                        rgbBytes[byteIdx++] = r.toByte()
                        rgbBytes[byteIdx++] = g.toByte()
                        rgbBytes[byteIdx++] = b.toByte()
                    }

                    val cacheFile = java.io.File(context.cacheDir, "camera_capture_${System.currentTimeMillis()}.jpg")
                    java.io.FileOutputStream(cacheFile).use { out ->
                        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    val fileUri = Uri.fromFile(cacheFile)

                    Triple(rgbBytes, finalW, finalH) to fileUri
                }

                _detailState.update {
                    it.copy(
                        attachedImageBytes = rgbData.first.first,
                        attachedImageWidth = rgbData.first.second,
                        attachedImageHeight = rgbData.first.third,
                        attachedImageUri = rgbData.second,
                        error = null
                    )
                }
            } catch (t: Throwable) {
                Log.e("ChatViewModel", "Gagal memproses foto kamera", t)
                _detailState.update {
                    it.copy(error = "Gagal memproses foto kamera: ${t.message ?: "Unknown error"}")
                }
            }
        }
    }

    fun clearAttachedImage() {
        _detailState.update {
            it.copy(
                attachedImageBytes = null,
                attachedImageWidth = 0,
                attachedImageHeight = 0,
                attachedImageUri = null
            )
        }
    }

    private fun buildRagContext(relevantChunks: List<VectorChunk>): String {
        val ragBuilder = StringBuilder()
        ragBuilder.append("=== KONTEKS DARI KITAB GLOSGANISME ===\n\n")
        relevantChunks.forEachIndexed { idx, chunk ->
            val sourceLabel = "${chunk.kitabName}, ${chunk.bab} ${chunk.ayat}".trim()
            ragBuilder.append("[Sumber ${idx + 1} — $sourceLabel]\n")
            ragBuilder.append(chunk.text.trim())
            ragBuilder.append("\n\n")
        }
        ragBuilder.append("=== AKHIR KONTEKS ===")
        return ragBuilder.toString()
    }

    fun sendMessage(
        sessionId: String,
        userText: String,
        filterKitab: String? = _detailState.value.selectedKitab,
        useCloud: Boolean? = null,
        isAgentContinuation: Boolean = false
    ) {
        val trimmedText = userText.trim()
        if (trimmedText.isEmpty() || _detailState.value.isGenerating) return

        val handle = ModelHandleHolder.handle
        val embeddingHandle = ModelHandleHolder.embeddingHandle
        val visionHandle = ModelHandleHolder.visionHandle
        val currentDetail = _detailState.value
        val attachedImgBytes = currentDetail.attachedImageBytes
        val attachedImgW = currentDetail.attachedImageWidth
        val attachedImgH = currentDetail.attachedImageHeight
        val isVisionReady = attachedImgBytes != null && visionHandle != 0L
        val isRetrievalOnly = currentDetail.isRetrievalOnlyMode || (handle == 0L && embeddingHandle != 0L)
        val isCloudActive = useCloud ?: currentDetail.isCloudAiEnabled
        val isRuleBasedActive = RuleBasedRepository.isRuleBasedLoaded

        if (!isCloudActive && !isRuleBasedActive) {
            if (attachedImgBytes != null && visionHandle == 0L) {
                try {
                    android.widget.Toast.makeText(
                        getApplication(),
                        "Fitur Vision tidak tersedia di perangkat ini (32-bit). Silakan gunakan HP 64-bit.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                } catch (_: Throwable) {
                }
                _detailState.update {
                    it.copy(
                        error = "Fitur Vision tidak tersedia di perangkat ini (32-bit). Silakan gunakan HP 64-bit."
                    )
                }
                return
            }

            if (!isRetrievalOnly && handle == 0L && !isVisionReady) {
                if (embeddingHandle != 0L) {
                    _detailState.update { it.copy(isRetrievalOnlyMode = true) }
                } else {
                    _detailState.update {
                        it.copy(error = "Model belum dimuat. Buka pengaturan Model dulu.")
                    }
                    return
                }
            }

            if (isRetrievalOnly && embeddingHandle == 0L) {
                _detailState.update {
                    it.copy(error = "Model embedding belum dimuat. Buka pengaturan Model untuk memuat Model Embedding.")
                }
                return
            }
        }

        val activeFilterKitab = filterKitab ?: currentDetail.selectedKitab
        val attachedFileName = currentDetail.attachedFileName
        val attachedFilePath = currentDetail.attachedFilePath
        val attachedFileSizeBytes = currentDetail.attachedFileSizeBytes
        val isZipAttachment = currentDetail.isZipAttachment
        val activeZipPath = attachedFilePath ?: currentDetail.lastAttachedZipPath
        val isExtractIntent = trimmedText.contains("ekstrak", ignoreCase = true) ||
            trimmedText.contains("unzip", ignoreCase = true)

        val resolvedAttachmentContent = when {
            isZipAttachment && attachedFilePath != null -> {
                val baseFolderName = (attachedFileName ?: "archive")
                    .substringBeforeLast('.')
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .ifBlank { "zip_extracted" }
                val sizeLabel = formatAttachmentSize(attachedFileSizeBytes ?: 0L)
                buildString {
                    append("User melampirkan file ZIP di: $attachedFilePath (ukuran: $sizeLabel)")
                    if (isExtractIntent) {
                        append("\nInstruksi Ekstrak: User meminta mengekstrak file ZIP. Gunakan perintah [SHELL] unzip -o \"$attachedFilePath\" -d \"/sdcard/Download/extracted_$baseFolderName\" (atau folder tujuan yang diminta user).")
                    }
                }
            }

            isExtractIntent && activeZipPath != null && currentDetail.attachedFileContent.isNullOrBlank() -> {
                "User melampirkan file ZIP di: $activeZipPath\nInstruksi Ekstrak: User meminta mengekstrak file ZIP. Gunakan perintah [SHELL] unzip -o \"$activeZipPath\" -d \"/sdcard/Download/extracted_zip\" (atau folder tujuan yang diminta user)."
            }

            else -> currentDetail.attachedFileContent
        }

        val currentSessions = _listState.value.sessions.toMutableList()
        val sessionIndex = currentSessions.indexOfFirst { it.id == sessionId }
        val baseSession = if (sessionIndex >= 0) {
            currentSessions[sessionIndex]
        } else {
            currentDetail.session ?: return
        }

        val now = System.currentTimeMillis()
        val attachmentDisplayName = when {
            attachedFileName != null && isZipAttachment && attachedFileSizeBytes != null ->
                "$attachedFileName (${formatAttachmentSize(attachedFileSizeBytes)})"
            attachedFileName != null -> attachedFileName
            attachedImgBytes != null -> "📷 Gambar (${attachedImgW}x${attachedImgH})"
            else -> null
        }
        val userMessage = ChatMessage(
            id = now,
            role = "user",
            content = trimmedText,
            timestamp = now,
            attachmentName = attachmentDisplayName,
            attachmentContent = resolvedAttachmentContent
        )

        val newTitle = if (baseSession.title == "Percakapan Baru") {
            trimmedText.take(30)
        } else {
            baseSession.title
        }

        val sessionWithUserMsg = baseSession.copy(
            title = newTitle,
            messages = baseSession.messages + userMessage,
            updatedAt = now
        )

        if (sessionIndex >= 0) {
            currentSessions[sessionIndex] = sessionWithUserMsg
        } else {
            currentSessions.add(0, sessionWithUserMsg)
        }
        val sortedAfterUser = currentSessions.sortedByDescending { it.updatedAt }

        _listState.update { it.copy(sessions = sortedAfterUser) }
        _detailState.update {
            it.copy(
                session = sessionWithUserMsg,
                isGenerating = true,
                streamingText = "",
                error = null,
                attachedFileName = null,
                attachedFileContent = null,
                attachedFilePath = null,
                attachedFileSizeBytes = null,
                isZipAttachment = false,
                attachedImageBytes = null,
                attachedImageWidth = 0,
                attachedImageHeight = 0,
                attachedImageUri = null,
                canContinueAgent = false,
                agentExtendNotice = if (isAgentContinuation) it.agentExtendNotice else null,
                agentPlanEstimatedIterations = if (isAgentContinuation) it.agentPlanEstimatedIterations else null,
                agentPlanSteps = if (isAgentContinuation) it.agentPlanSteps else emptyList(),
                agentCurrentIteration = if (isAgentContinuation) it.agentCurrentIteration else 0,
                agentCurrentMaxIterations = if (isAgentContinuation) it.agentCurrentMaxIterations else 0,
                agentIsAiEstimate = if (isAgentContinuation) it.agentIsAiEstimate else false
            )
        }

        val isRootAgentActive = currentDetail.rootAgentEnabled ||
            currentDetail.isTaskRunning ||
            isAgentContinuation ||
            (isExtractIntent && activeZipPath != null && currentDetail.isRootAvailable)

        currentGenerationJob = viewModelScope.launch {
            ChatStorage.saveSessions(getApplication(), sortedAfterUser)

            val settings = SettingsRepository.load(getApplication())
            val memoryContext = withContext(Dispatchers.IO) {
                AgentMemoryRepository.getRelevantForPrompt(getApplication(), trimmedText)
            }

            // 0. Cek Rule-Based AI (FAQ / Tanya Jawab)
            if (RuleBasedRepository.isRuleBasedLoaded) {
                val startTime = System.currentTimeMillis()
                val ruleBasedAnswer = RuleBasedAiHelper.answer(
                    question = trimmedText,
                    entries = RuleBasedRepository.entries
                )
                val replyTime = System.currentTimeMillis()
                val durationSeconds = (replyTime - startTime) / 1000f
                val estimatedTokens = if (ruleBasedAnswer.isBlank()) 0 else (ruleBasedAnswer.trim().length / 4).coerceAtLeast(1)
                val tokPerSec = if (durationSeconds > 0f) estimatedTokens / durationSeconds else 0f
                val assistantMessage = ChatMessage(
                    id = replyTime,
                    role = "assistant",
                    content = ruleBasedAnswer,
                    timestamp = replyTime,
                    tokenCount = estimatedTokens,
                    tokensPerSecond = tokPerSec
                )

                val finalSession = sessionWithUserMsg.copy(
                    messages = sessionWithUserMsg.messages + assistantMessage,
                    updatedAt = replyTime
                )

                val latestList = _listState.value.sessions.map {
                    if (it.id == sessionId) finalSession else it
                }.sortedByDescending { it.updatedAt }

                _listState.update { it.copy(sessions = latestList) }
                _detailState.update {
                    it.copy(
                        session = finalSession,
                        streamingText = null,
                        isGenerating = false,
                        error = null,
                        attachedFileName = null,
                        attachedFileContent = null
                    )
                }

                if (_detailState.value.isTtsEnabled) {
                    ttsManager?.speak(ruleBasedAnswer)
                }

                ChatStorage.saveSessions(getApplication(), latestList)
                return@launch
            }

            // 1. Cek Permanent Script Cache (hanya jika diaktifkan di Pengaturan)
            if (settings.isScriptCacheEnabled) {
                val cacheStartTime = System.currentTimeMillis()
                val cachedAnswer = ScriptCacheRepository.getCachedAnswer(getApplication(), trimmedText)
                if (cachedAnswer != null) {
                    val replyTime = System.currentTimeMillis()
                    val durationSeconds = (replyTime - cacheStartTime) / 1000f
                    val estimatedTokens = if (cachedAnswer.isBlank()) 0 else (cachedAnswer.trim().length / 4).coerceAtLeast(1)
                    val tokPerSec = if (durationSeconds > 0f) estimatedTokens / durationSeconds else 0f
                    val assistantMessage = ChatMessage(
                        id = replyTime,
                        role = "assistant",
                        content = cachedAnswer,
                        timestamp = replyTime,
                        fromCache = true,
                        tokenCount = estimatedTokens,
                        tokensPerSecond = tokPerSec
                    )

                    val finalSession = sessionWithUserMsg.copy(
                        messages = sessionWithUserMsg.messages + assistantMessage,
                        updatedAt = replyTime
                    )

                    val latestList = _listState.value.sessions.map {
                        if (it.id == sessionId) finalSession else it
                    }.sortedByDescending { it.updatedAt }

                    _listState.update { it.copy(sessions = latestList) }
                    _detailState.update {
                        it.copy(
                            session = finalSession,
                            streamingText = null,
                            isGenerating = false,
                            error = null,
                            attachedFileName = null,
                            attachedFileContent = null
                        )
                    }

                    if (_detailState.value.isTtsEnabled) {
                        ttsManager?.speak(cachedAnswer)
                    }

                    ChatStorage.saveSessions(getApplication(), latestList)
                    return@launch
                }
            }

            // 2. Cloud AI (OpenRouter) Mode (Chat Biasa Non-Agent)
            if (isCloudActive && !isRootAgentActive) {
                if (settings.openRouterApiKey.isBlank()) {
                    _detailState.update {
                        it.copy(
                            isGenerating = false,
                            streamingText = null,
                            error = "API Key OpenRouter belum diatur. Masukkan API Key di Pengaturan Lanjutan."
                        )
                    }
                    return@launch
                }

                _detailState.update {
                    it.copy(streamingText = "☁️ Menghubungi OpenRouter (${settings.openRouterModel})...")
                }

                try {
                    val startTime = System.currentTimeMillis()
                    val historyMessages = sessionWithUserMsg.messages.takeLast(10)
                    val cloudSystemPrompt = buildString {
                        append(settings.systemPrompt)
                        append("\n\nPENTING (GODOT GAME DEVELOPMENT & PENULISAN FILE):\nJika pengguna meminta dibuatkan game Godot:\n- Buat 3 file: `project.godot`, `main.tscn`, dan `main.gd`.\n- Gunakan format `.tscn` Godot 4.x yang valid (ext_resource, sub_resource, node seperti Node3D, MeshInstance3D, Camera3D, CharacterBody3D, Sprite2D, dll).\n- Tulis GDScript dengan sintaks Godot 4 (extends Node, func _ready(), func _process(delta)).\n- Untuk menulis file, JANGAN gunakan `cat > << EOF`. Gunakan perintah `[SHELL] echo '[BASE64_CONTENT]' | base64 -d > [PATH]`. Pastikan tidak ada backtick (```) atau karakter aneh.\nContoh: [SHELL] echo 'ZXh0ZW5kcyBNZXNoSW5zdGFuY2UzRA==' | base64 -d > /sdcard/game/main.gd")
                        append("\n\nAKSES TERMUX & ALAT LINUX:\nKamu memiliki akses ke Termux. Kamu bisa menggunakan perintah Python, Node.js, GCC, Git, FFmpeg, dan alat Linux lainnya. Gunakan perintah [SHELL] untuk menjalankannya.")
                        if (memoryContext.isNotBlank()) {
                            append("\n\n")
                            append(memoryContext)
                        }
                    }
                    val cloudResponse = OpenRouterRepository.generate(
                        messages = historyMessages,
                        apiKey = settings.openRouterApiKey,
                        model = settings.openRouterModel,
                        systemPrompt = cloudSystemPrompt
                    )

                    if (settings.isScriptCacheEnabled) {
                        ScriptCacheRepository.saveCachedAnswer(getApplication(), trimmedText, cloudResponse)
                    }

                    val replyTime = System.currentTimeMillis()
                    val durationSeconds = (replyTime - startTime) / 1000f
                    val estimatedTokens = if (cloudResponse.isBlank()) 0 else (cloudResponse.trim().length / 4).coerceAtLeast(1)
                    val tokPerSec = if (durationSeconds > 0f) estimatedTokens / durationSeconds else 0f
                    val assistantMessage = ChatMessage(
                        id = replyTime,
                        role = "assistant",
                        content = cloudResponse,
                        timestamp = replyTime,
                        tokenCount = estimatedTokens,
                        tokensPerSecond = tokPerSec
                    )

                    val finalSession = sessionWithUserMsg.copy(
                        messages = sessionWithUserMsg.messages + assistantMessage,
                        updatedAt = replyTime
                    )

                    val latestList = _listState.value.sessions.map {
                        if (it.id == sessionId) finalSession else it
                    }.sortedByDescending { it.updatedAt }

                    _listState.update { it.copy(sessions = latestList) }
                    _detailState.update {
                        it.copy(
                            session = finalSession,
                            streamingText = null,
                            isGenerating = false,
                            error = null,
                            attachedFileName = null,
                            attachedFileContent = null
                        )
                    }

                    if (_detailState.value.isTtsEnabled) {
                        ttsManager?.speak(cloudResponse)
                    }

                    ChatStorage.saveSessions(getApplication(), latestList)
                    if (!isAgentContinuation) {
                        val appContext = getApplication<Application>()
                        viewModelScope.launch(Dispatchers.IO) {
                            AgentMemoryRepository.extractFromConversation(
                                context = appContext,
                                userMessage = trimmedText,
                                assistantReply = cloudResponse
                            )
                        }
                    }
                } catch (t: Throwable) {
                    Log.e("ChatViewModel", "OpenRouter error", t)
                    _detailState.update {
                        it.copy(
                            isGenerating = false,
                            streamingText = null,
                            error = "Gagal memproses Cloud AI: ${t.message ?: "Unknown error"}"
                        )
                    }
                }
                return@launch
            }

            if (isRetrievalOnly) {
                try {
                    val startTime = System.currentTimeMillis()
                    val result = RetrievalOnlyEngine.searchOnly(
                        context = getApplication(),
                        embeddingHandle = embeddingHandle,
                        query = trimmedText,
                        topK = 3,
                        filterKitab = activeFilterKitab
                    )

                    val finalContent = if (!activeFilterKitab.isNullOrBlank() && result.chunks.isNotEmpty()) {
                        "🔍 Mencari di: $activeFilterKitab\n\n${result.answer}"
                    } else {
                        result.answer
                    }

                    if (settings.isScriptCacheEnabled) {
                        ScriptCacheRepository.saveCachedAnswer(getApplication(), trimmedText, finalContent)
                    }

                    val replyTime = System.currentTimeMillis()
                    val durationSeconds = (replyTime - startTime) / 1000f
                    val estimatedTokens = if (finalContent.isBlank()) 0 else (finalContent.trim().length / 4).coerceAtLeast(1)
                    val tokPerSec = if (durationSeconds > 0f) estimatedTokens / durationSeconds else 0f
                    val assistantMessage = ChatMessage(
                        id = replyTime,
                        role = "assistant",
                        content = finalContent,
                        timestamp = replyTime,
                        sources = result.sources,
                        tokenCount = estimatedTokens,
                        tokensPerSecond = tokPerSec
                    )

                    val finalSession = sessionWithUserMsg.copy(
                        messages = sessionWithUserMsg.messages + assistantMessage,
                        updatedAt = replyTime
                    )

                    val latestList = _listState.value.sessions.map {
                        if (it.id == sessionId) finalSession else it
                    }.sortedByDescending { it.updatedAt }

                    _listState.update { it.copy(sessions = latestList) }
                    _detailState.update {
                        it.copy(
                            session = finalSession,
                            streamingText = null,
                            isGenerating = false,
                            error = null,
                            attachedFileName = null,
                            attachedFileContent = null
                        )
                    }

                    if (_detailState.value.isTtsEnabled) {
                        ttsManager?.speak(finalContent)
                    }

                    ChatStorage.saveSessions(getApplication(), latestList)
                } catch (t: Throwable) {
                    _detailState.update {
                        it.copy(
                            streamingText = null,
                            isGenerating = false,
                            error = "Gagal mencari di kitab: ${t.message ?: "Unknown error"}"
                        )
                    }
                }
                return@launch
            }

            // Cek apakah RAG aktif (embeddingHandle != 0 dan VectorStore.getChunkCount() > 0)
            var ragContext: String? = null
            val retrievedSources = mutableListOf<String>()

            val activeEmbeddingHandle = ModelHandleHolder.embeddingHandle
            if (activeEmbeddingHandle != 0L) {
                try {
                    val chunkCount = withContext(Dispatchers.IO) {
                        VectorStore.init(getApplication())
                        VectorStore.getChunkCount()
                    }
                    if (chunkCount > 0) {
                        val queryVector = EmbeddingRepository.embed(activeEmbeddingHandle, trimmedText)
                        val relevantChunks = try {
                            VectorStore.searchSimilar(
                                queryVector = queryVector,
                                topK = 5,
                                filterKitab = activeFilterKitab
                            )
                        } catch (t: Throwable) {
                            Log.e("ChatViewModel", "RAG error", t)
                            emptyList()
                        }

                        ragContext = if (relevantChunks.isNotEmpty()) {
                            for (chunk in relevantChunks) {
                                val displaySource = "${chunk.kitabName} ${chunk.bab.lowercase()} ${chunk.ayat.lowercase()}"
                                if (!retrievedSources.contains(displaySource)) {
                                    retrievedSources.add(displaySource)
                                }
                            }
                            buildRagContext(relevantChunks)
                        } else {
                            null
                        }
                    }
                } catch (t: Throwable) {
                    Log.e("ChatViewModel", "RAG error: ${t.message}", t)
                    ragContext = null
                    retrievedSources.clear()
                }
            }

            var webSearchContext: String? = null
            val currentWebSources = mutableListOf<WebSource>()
            if (currentDetail.isWebSearchEnabled) {
                _detailState.update { it.copy(isSearchingWeb = true, streamingText = "🌐 Mencari di internet...") }
                try {
                    val searchResult = WebSearchRepository.search(trimmedText)
                    if (searchResult.contextText.isNotBlank()) {
                        webSearchContext = searchResult.contextText
                        retrievedSources.add("🌐 Web (DuckDuckGo)")
                        currentWebSources.addAll(searchResult.sources)
                    }
                } catch (t: Throwable) {
                    Log.e("ChatViewModel", "Web search failed", t)
                } finally {
                    _detailState.update { it.copy(isSearchingWeb = false, streamingText = "") }
                }
            }

            val initialAgentState = if (isRootAgentActive) {
                AgentPlanRepository.init(getApplication())
                val existingState = withContext(Dispatchers.IO) {
                    AgentStateRepository.load(getApplication())
                }
                val resumed = if (existingState != null &&
                    (existingState.status == AgentState.STATUS_WAITING_USER || isAgentContinuation) &&
                    existingState.goal.isNotBlank()
                ) {
                    existingState.copy(
                        status = AgentState.STATUS_RUNNING
                    )
                } else {
                    AgentState(
                        goal = trimmedText.take(240),
                        completedSteps = emptyList(),
                        lastOutput = "",
                        status = AgentState.STATUS_RUNNING
                    )
                }
                withContext(Dispatchers.IO) {
                    AgentStateRepository.save(getApplication(), resumed)
                }
                resumed
            } else {
                null
            }

            val isTurboActive = _detailState.value.isTurboModeEnabled && _detailState.value.isRootAvailable
            if (isTurboActive) {
                applyTurboBoost()
            }

            try {
                val startTime = System.currentTimeMillis()
                val generatedTokenCount = java.util.concurrent.atomic.AtomicInteger(0)

                var shellOutput: String? = null
                var finalAssistantContent = ""
                var reachedIterationLimit = false

                var nextTaskPromptToTrigger: String? = null
                var updatedTaskQueue = baseSession.taskQueue
                var updatedTaskIndex = baseSession.currentTaskIndex

                if (!isRootAgentActive) {
                    val formattedPrompt = buildMultiTurnChatMLPrompt(
                        messages = sessionWithUserMsg.messages,
                        settings = settings,
                        ragContext = ragContext,
                        webSearchContext = webSearchContext,
                        rootAgentEnabled = false,
                        executionMode = baseSession.executionMode,
                        memoryContext = memoryContext
                    )

                    val initialRaw = if (isVisionReady && visionHandle != 0L && attachedImgBytes != null) {
                        runNativeVisionInference(
                            handle = visionHandle,
                            prompt = formattedPrompt,
                            imageBytes = attachedImgBytes,
                            imageWidth = attachedImgW,
                            imageHeight = attachedImgH,
                            settings = settings
                        ) { token ->
                            generatedTokenCount.incrementAndGet()
                            _detailState.update { state ->
                                val accumulated = (state.streamingText ?: "") + token
                                state.copy(streamingText = accumulated.substringBefore("<|im_end|>"))
                            }
                        }
                    } else {
                        runNativeInference(handle, formattedPrompt, settings) { token ->
                            generatedTokenCount.incrementAndGet()
                            _detailState.update { state ->
                                val accumulated = (state.streamingText ?: "") + token
                                state.copy(streamingText = accumulated.substringBefore("<|im_end|>"))
                            }
                        }
                    }

                    val initialCleaned = initialRaw.substringBefore("<|im_end|>").trim()
                    val initialText = if (initialCleaned.isNotEmpty()) initialCleaned else initialRaw.trim()
                    finalAssistantContent = if (!activeFilterKitab.isNullOrBlank() && retrievedSources.isNotEmpty()) {
                        "🔍 Mencari di: $activeFilterKitab\n\n$initialText"
                    } else {
                        initialText
                    }
                } else {
                    if (isCloudActive && settings.openRouterApiKey.isBlank()) {
                        throw IllegalStateException("API Key OpenRouter belum diatur. Masukkan API Key di Pengaturan Lanjutan.")
                    }

                    val hardCapIterations = 50
                    var currentMaxIterations = if (settings.isDynamicPlanningEnabled) {
                        settings.agentMaxIterations.coerceIn(3, hardCapIterations)
                    } else {
                        settings.resolveStaticMaxIterations()
                    }
                    var isAiPlannedEstimate = false
                    val maxRetriesPerStep = 3
                    var activeState = initialAgentState ?: AgentState(
                        goal = trimmedText.take(240),
                        completedSteps = emptyList(),
                        lastOutput = "",
                        status = AgentState.STATUS_RUNNING
                    )
                    val reactMessages = sessionWithUserMsg.messages.toMutableList()
                    val accumulatedObservations = mutableListOf<String>()
                    var consecutiveErrorCount = 0
                    var lastAiResponse = ""
                    var activeDynamicPlan: AgentPlan? = if (isAgentContinuation) {
                        withContext(Dispatchers.IO) { AgentPlanRepository.loadPlan(getApplication()) }
                    } else {
                        null
                    }
                    if (isAgentContinuation && activeDynamicPlan != null && activeDynamicPlan.estimatedIterations > 0 && settings.isDynamicPlanningEnabled) {
                        currentMaxIterations = minOf(activeDynamicPlan.estimatedIterations.coerceAtLeast(3), hardCapIterations)
                        isAiPlannedEstimate = true
                    }

                    var iteration = 0
                    while (iteration < currentMaxIterations) {
                        if (!_detailState.value.rootAgentEnabled && !_detailState.value.isTaskRunning && !isExtractIntent && iteration > 0) {
                            break
                        }

                        withContext(Dispatchers.IO) {
                            AgentPlanRepository.recordIteration(getApplication(), baseSession.id, iteration + 1)
                        }

                        val completedCount = activeState.completedSteps.size
                        val estimateSuffix = if (isAiPlannedEstimate) " (estimasi AI)" else ""
                        val iterDisplayLabel = "Iterasi ${iteration + 1}/$currentMaxIterations$estimateSuffix"
                        _detailState.update {
                            it.copy(
                                agentCurrentIteration = iteration + 1,
                                agentCurrentMaxIterations = currentMaxIterations,
                                agentIsAiEstimate = isAiPlannedEstimate,
                                streamingText = if (isCloudActive) {
                                    "☁️ $iterDisplayLabel (${completedCount} langkah selesai)..."
                                } else {
                                    "🤖 $iterDisplayLabel (${completedCount} langkah selesai)..."
                                }
                            )
                        }

                        val planMemorySection = activeDynamicPlan?.let {
                            AgentPlanRepository.formatPlanForPrompt(it) + "\n\n"
                        }.orEmpty()
                        val stateMemoryText = planMemorySection + AgentStateRepository.formatForPrompt(activeState)
                        val contextBudgetChars = if (isCloudActive) {
                            40000
                        } else {
                            (settings.nCtx * 3).coerceIn(4000, 40000)
                        }
                        val managedMessages = compactAgentMessages(reactMessages, contextBudgetChars)

                        // Kirim prompt + state + konteks terkelola ke AI
                        val iterationRaw = if (isCloudActive) {
                            val baseCloudSystemPrompt = buildAgentSystemPrompt(
                                settings = settings,
                                planMemory = stateMemoryText,
                                memoryContext = memoryContext
                            )
                            val cloudSystemPrompt = buildString {
                                append(baseCloudSystemPrompt)
                                if (iteration == 0 && !ragContext.isNullOrBlank()) {
                                    append("\n\n")
                                    append(ragContext)
                                }
                                if (iteration == 0 && !webSearchContext.isNullOrBlank()) {
                                    append("\n\nKonteks Internet:\n")
                                    append(webSearchContext)
                                    append("\n\nGunakan konteks internet berikut untuk menjawab pertanyaan user.")
                                }
                            }
                            val cloudRes = OpenRouterRepository.generate(
                                messages = managedMessages,
                                apiKey = settings.openRouterApiKey,
                                model = settings.openRouterModel,
                                systemPrompt = cloudSystemPrompt
                            )
                            _detailState.update { it.copy(streamingText = cloudRes) }
                            cloudRes
                        } else if (iteration == 0 && isVisionReady && visionHandle != 0L && attachedImgBytes != null) {
                            val visionPrompt = buildMultiTurnChatMLPrompt(
                                messages = managedMessages,
                                settings = settings,
                                ragContext = ragContext,
                                webSearchContext = webSearchContext,
                                rootAgentEnabled = true,
                                executionMode = baseSession.executionMode,
                                planMemory = stateMemoryText,
                                memoryContext = memoryContext
                            )
                            runNativeVisionInference(
                                handle = visionHandle,
                                prompt = visionPrompt,
                                imageBytes = attachedImgBytes,
                                imageWidth = attachedImgW,
                                imageHeight = attachedImgH,
                                settings = settings
                            ) { token ->
                                generatedTokenCount.incrementAndGet()
                                _detailState.update { state ->
                                    val accumulated = (state.streamingText ?: "") + token
                                    state.copy(streamingText = accumulated.substringBefore("<|im_end|>"))
                                }
                            }
                        } else {
                            val localPrompt = buildMultiTurnChatMLPrompt(
                                messages = managedMessages,
                                settings = settings,
                                ragContext = if (iteration == 0) ragContext else null,
                                webSearchContext = if (iteration == 0) webSearchContext else null,
                                rootAgentEnabled = true,
                                executionMode = baseSession.executionMode,
                                planMemory = stateMemoryText,
                                memoryContext = memoryContext
                            )
                            runNativeInference(handle, localPrompt, settings) { token ->
                                generatedTokenCount.incrementAndGet()
                                _detailState.update { state ->
                                    val accumulated = (state.streamingText ?: "") + token
                                    state.copy(streamingText = accumulated.substringBefore("<|im_end|>"))
                                }
                            }
                        }

                        val cleanedResponse = iterationRaw.substringBefore("<|im_end|>").trim()
                        val aiText = if (cleanedResponse.isNotEmpty()) cleanedResponse else iterationRaw.trim()
                        lastAiResponse = aiText

                        // Parse Dynamic ReAct Planning ([PLAN] dan [EXTEND +N]) jika diaktifkan
                        val parsedDynamicPlan = if (settings.isDynamicPlanningEnabled) parseDynamicPlan(aiText) else null
                        if (parsedDynamicPlan != null) {
                            val rawEstimate = parsedDynamicPlan.estimatedIterations
                            if (rawEstimate != null && rawEstimate > 0) {
                                val cappedEstimate = minOf(rawEstimate.coerceAtLeast(3), hardCapIterations)
                                currentMaxIterations = maxOf(cappedEstimate, iteration + 1)
                                isAiPlannedEstimate = true
                                val stepsObjs = parsedDynamicPlan.steps.mapIndexed { idx, stepDesc ->
                                    AgentStep(id = (idx + 1).toString(), description = stepDesc)
                                }
                                val newPlan = AgentPlan(
                                    goal = parsedDynamicPlan.task.ifBlank { activeState.goal },
                                    steps = stepsObjs,
                                    currentStepIndex = 0,
                                    sessionId = baseSession.id,
                                    estimatedIterations = cappedEstimate,
                                    actualIterations = iteration + 1
                                )
                                activeDynamicPlan = newPlan
                                withContext(Dispatchers.IO) {
                                    AgentPlanRepository.savePlan(getApplication(), newPlan)
                                    AgentPlanRepository.updateEstimate(getApplication(), baseSession.id, cappedEstimate)
                                }
                                _detailState.update {
                                    it.copy(
                                        agentPlanEstimatedIterations = cappedEstimate,
                                        agentPlanSteps = parsedDynamicPlan.steps,
                                        agentCurrentMaxIterations = currentMaxIterations,
                                        agentIsAiEstimate = true
                                    )
                                }
                            }
                        }

                        val extendBy = if (settings.isDynamicPlanningEnabled) parseExtendIterations(aiText) else null
                        if (extendBy != null && extendBy > 0) {
                            val newMax = minOf(currentMaxIterations + extendBy, hardCapIterations)
                            currentMaxIterations = newMax
                            isAiPlannedEstimate = true
                            activeDynamicPlan = activeDynamicPlan?.copy(estimatedIterations = newMax)
                            withContext(Dispatchers.IO) {
                                AgentPlanRepository.updateEstimate(getApplication(), baseSession.id, newMax)
                            }
                            _detailState.update {
                                it.copy(
                                    agentCurrentMaxIterations = newMax,
                                    agentIsAiEstimate = true,
                                    agentExtendNotice = "AI meminta perpanjangan +$extendBy iterasi (total $newMax)"
                                )
                            }
                        }

                        // Parse respons: [TOOL], [DONE], [ASK_USER] (+ fallback <tool_call> music)
                        val parsed = parseOpenInterpreterResponse(aiText)
                        val hasMusicTool = aiText.contains("<tool_call", ignoreCase = true)
                        val hasExecutableTools = parsed.tools.isNotEmpty() || hasMusicTool

                        // Jika tidak ada tool yang perlu dijalankan -> cek [ASK_USER], [PLAN]/[EXTEND] saja, atau [DONE]
                        if (!hasExecutableTools) {
                            if (parsed.askUserQuestion != null) {
                                activeState = activeState.copy(
                                    status = AgentState.STATUS_WAITING_USER,
                                    lastOutput = parsed.askUserQuestion
                                )
                                withContext(Dispatchers.IO) {
                                    AgentStateRepository.save(getApplication(), activeState)
                                }
                                finalAssistantContent = if (accumulatedObservations.isNotEmpty()) {
                                    "${accumulatedObservations.joinToString("\n\n")}\n\n❓ ${parsed.askUserQuestion}"
                                } else {
                                    "❓ ${parsed.askUserQuestion}"
                                }
                                break
                            }

                            if (!parsed.hasDone && (parsedDynamicPlan != null || (extendBy != null && extendBy > 0))) {
                                iteration++
                                if (iteration < currentMaxIterations) {
                                    reactMessages.add(ChatMessage(role = "assistant", content = aiText))
                                    reactMessages.add(
                                        ChatMessage(
                                            role = "user",
                                            content = "Rencana/perpanjangan dicatat (batas iterasi: $currentMaxIterations). Sekarang jalankan langkah berikutnya dengan [TOOL], atau akhiri dengan [DONE]."
                                        )
                                    )
                                    continue
                                } else {
                                    reachedIterationLimit = true
                                    finalAssistantContent = "${accumulatedObservations.joinToString("\n\n")}\n\nℹ️ Batas maksimal $currentMaxIterations iterasi Agent tercapai."
                                    break
                                }
                            }

                            activeState = activeState.copy(
                                status = AgentState.STATUS_DONE,
                                lastOutput = stripToolDirectivesForSummary(aiText)
                            )
                            withContext(Dispatchers.IO) {
                                AgentStateRepository.save(getApplication(), activeState)
                            }

                            val cleanDisplay = stripToolDirectivesForSummary(aiText)
                            finalAssistantContent = when {
                                cleanDisplay.isNotEmpty() && accumulatedObservations.isNotEmpty() ->
                                    "${accumulatedObservations.joinToString("\n\n")}\n\n$cleanDisplay"
                                cleanDisplay.isNotEmpty() -> cleanDisplay
                                accumulatedObservations.isNotEmpty() -> accumulatedObservations.joinToString("\n\n")
                                else -> "✅ Tugas selesai."
                            }

                            if (_detailState.value.isTaskRunning && updatedTaskQueue.isNotEmpty()) {
                                val cIdx = baseSession.currentTaskIndex
                                updatedTaskQueue = baseSession.taskQueue.mapIndexed { idx, task ->
                                    if (idx == cIdx) task.copy(isCompleted = true) else task
                                }
                                val nextIdx = cIdx + 1
                                updatedTaskIndex = nextIdx
                                if (nextIdx < updatedTaskQueue.size) {
                                    val nextTask = updatedTaskQueue[nextIdx]
                                    nextTaskPromptToTrigger = "Tugas sebelumnya berhasil. Lanjut ke tugas berikutnya: ${nextTask.description}. Berikan [TOOL] untuk mengeksekusinya."
                                } else {
                                    _listState.update { it.copy(isTaskRunning = false) }
                                    _detailState.update { it.copy(isTaskRunning = false) }
                                    finalAssistantContent += "\n\n✅ Semua tugas dalam antrean telah diselesaikan."
                                }
                            }
                            break
                        }

                        // Tool Batching:
                        // - Read-only (paralel): read_file, glob, grep, list_dir, fetch_url, web_search, load_skill, list_skills, get_device_info, clipboard_get, screen_dump, get_file_info, find_files, read_lines, get_env, list_processes, get_network_info, get_installed_apps, recall
                        // - Write/Execute (sekuensial): write_file, edit_file, run_shell, run_python, run_js, extract_zip, spawn_subagent, run_node, curl_download, install_pkg, send_intent, screenshot, notify, clipboard_set, tap, swipe, zip_files, unzip_file, mkdir, delete_file, move_file, copy_file, append_file, truncate_file, http_post, kill_process, vibrate, toast, open_app, remember
                        val iterLogs = mutableListOf<String>()
                        val newCompletedSteps = activeState.completedSteps.toMutableList()
                        var iterHadError = false
                        var iterErrorMessage = ""

                        if (parsed.tools.isNotEmpty()) {
                            val indexedTools = parsed.tools.withIndex().toList()
                            val readOnlyBatch = indexedTools.filter { AgentToolExecutor.isReadOnlyTool(it.value.toolName) }
                            val writeExecBatch = indexedTools.filterNot { AgentToolExecutor.isReadOnlyTool(it.value.toolName) }
                            val batchResults = arrayOfNulls<Pair<String, String>>(parsed.tools.size)

                            if (readOnlyBatch.isNotEmpty()) {
                                val namesDisplay = readOnlyBatch.joinToString(", ") { it.value.toolName.lowercase() }
                                _detailState.update {
                                    it.copy(streamingText = "🔍 Menjalankan ${readOnlyBatch.size} tool read-only paralel ($namesDisplay)...")
                                }
                                val parallelOutputs = coroutineScope {
                                    readOnlyBatch.map { indexedCall ->
                                        async(Dispatchers.IO) {
                                            val toolLabel = indexedCall.value.toolName.lowercase()
                                            val out = AgentToolExecutor.executeToolAsync(
                                                toolName = toolLabel,
                                                args = indexedCall.value.args,
                                                context = getApplication(),
                                                preferCloudSubagent = isCloudActive
                                            )
                                            indexedCall.index to (toolLabel to out)
                                        }
                                    }.awaitAll()
                                }
                                for ((idx, pair) in parallelOutputs) {
                                    batchResults[idx] = pair
                                }
                            }

                            for (indexedCall in writeExecBatch) {
                                if (!_detailState.value.rootAgentEnabled && !_detailState.value.isTaskRunning && !isExtractIntent) {
                                    batchResults[indexedCall.index] = indexedCall.value.toolName.lowercase() to "Eksekusi dibatalkan (STOP ditekan)."
                                    break
                                }

                                val toolLabel = indexedCall.value.toolName.lowercase()
                                val firstArgLine = indexedCall.value.args.lineSequence().firstOrNull()?.take(80).orEmpty()
                                val currentLatestSettings = SettingsRepository.load(getApplication())

                                val toolOutput = if (
                                    currentLatestSettings.isSafeModeEnabled &&
                                    AgentToolExecutor.requiresSafeModeConfirmation(toolLabel, indexedCall.value.args)
                                ) {
                                    val approved = requestDangerousCommandApproval(toolLabel, indexedCall.value.args)
                                    if (!approved) {
                                        "Error: Eksekusi tool '$toolLabel' dibatalkan oleh pengguna melalui Mode Aman: ${indexedCall.value.args}"
                                    } else {
                                        _detailState.update {
                                            it.copy(streamingText = "⚙️ Menjalankan [TOOL] $toolLabel ($firstArgLine)...")
                                        }
                                        AgentToolExecutor.executeToolAsync(
                                            toolName = toolLabel,
                                            args = indexedCall.value.args,
                                            context = getApplication(),
                                            preferCloudSubagent = isCloudActive
                                        )
                                    }
                                } else {
                                    _detailState.update {
                                        it.copy(
                                            streamingText = if (toolLabel == "spawn_subagent") {
                                                "🧩 Subagent sedang mengerjakan: $firstArgLine..."
                                            } else {
                                                "⚙️ Menjalankan [TOOL] $toolLabel ($firstArgLine)..."
                                            }
                                        )
                                    }
                                    AgentToolExecutor.executeToolAsync(
                                        toolName = toolLabel,
                                        args = indexedCall.value.args,
                                        context = getApplication(),
                                        preferCloudSubagent = isCloudActive
                                    )
                                }

                                batchResults[indexedCall.index] = toolLabel to toolOutput
                                val stopOnError = toolOutput.contains("Error:", ignoreCase = true) ||
                                    toolOutput.contains("Error (", ignoreCase = true) ||
                                    toolOutput.contains("Timeout", ignoreCase = true)
                                if (stopOnError) {
                                    break
                                }
                            }

                            for (indexedCall in indexedTools) {
                                val resPair = batchResults[indexedCall.index] ?: continue
                                val toolLabel = resPair.first
                                val toolOutput = resPair.second
                                val firstArgLine = indexedCall.value.args.lineSequence().firstOrNull()?.take(80).orEmpty()
                                val isToolError = toolOutput.contains("Error:", ignoreCase = true) ||
                                    toolOutput.contains("Error (", ignoreCase = true) ||
                                    toolOutput.contains("Timeout", ignoreCase = true)

                                if (isToolError) {
                                    iterHadError = true
                                    if (iterErrorMessage.isBlank()) {
                                        iterErrorMessage = toolOutput
                                    } else {
                                        iterErrorMessage += "\n$toolOutput"
                                    }
                                } else {
                                    newCompletedSteps.add("[$toolLabel] $firstArgLine")
                                }

                                iterLogs.add("🛠️ [$toolLabel] `$firstArgLine`:\n${truncateAgentObservation(toolOutput, 3500)}")
                            }
                        }

                        // Eksekusi <tool_call> music_generator / play_audio jika ada
                        if (!iterHadError && hasMusicTool) {
                            _detailState.update {
                                it.copy(streamingText = "🎵 Menjalankan tool Music Generator (iterasi ${iteration + 1})...")
                            }
                            val musicResults = executeMusicToolCalls(aiText)
                            if (musicResults.isNotEmpty()) {
                                val musicFeedback = musicResults.joinToString("\n")
                                if (musicFeedback.contains("Error:", ignoreCase = true) ||
                                    musicFeedback.contains("Gagal", ignoreCase = true)
                                ) {
                                    iterHadError = true
                                    iterErrorMessage = musicFeedback
                                } else {
                                    newCompletedSteps.add("[music_generator] selesai")
                                }
                                iterLogs.add(musicFeedback)
                            }
                        }

                        if (!_detailState.value.rootAgentEnabled && !_detailState.value.isTaskRunning && !isExtractIntent) {
                            _detailState.update {
                                it.copy(
                                    isGenerating = false,
                                    streamingText = null,
                                    isTaskRunning = false,
                                    pendingDangerousCommand = null
                                )
                            }
                            _listState.update { it.copy(isTaskRunning = false) }
                            return@launch
                        }

                        val iterationSummary = iterLogs.joinToString("\n\n")
                        accumulatedObservations.add(iterationSummary)
                        shellOutput = accumulatedObservations.joinToString("\n\n---\n\n")

                        if (iterHadError) {
                            consecutiveErrorCount++
                            if (consecutiveErrorCount >= maxRetriesPerStep) {
                                activeState = activeState.copy(
                                    completedSteps = newCompletedSteps,
                                    lastOutput = iterErrorMessage,
                                    status = AgentState.STATUS_FAILED
                                )
                                withContext(Dispatchers.IO) {
                                    AgentStateRepository.save(getApplication(), activeState)
                                }
                                if (_detailState.value.isTaskRunning) {
                                    _listState.update { it.copy(isTaskRunning = false) }
                                    _detailState.update { it.copy(isTaskRunning = false) }
                                }
                                finalAssistantContent = "${accumulatedObservations.joinToString("\n\n")}\n\n❌ Tool gagal setelah $maxRetriesPerStep percobaan perbaikan: $iterErrorMessage"
                                break
                            }

                            activeState = activeState.copy(
                                completedSteps = newCompletedSteps,
                                lastOutput = iterErrorMessage,
                                status = AgentState.STATUS_RUNNING
                            )
                            withContext(Dispatchers.IO) {
                                AgentStateRepository.save(getApplication(), activeState)
                            }

                            _detailState.update {
                                it.copy(streamingText = "⚠️ Tool gagal, mengirim error ke AI untuk perbaikan ($consecutiveErrorCount/$maxRetriesPerStep)...")
                            }
                            reactMessages.add(ChatMessage(role = "assistant", content = aiText))
                            reactMessages.add(
                                ChatMessage(
                                    role = "user",
                                    content = "Tool gagal: ${truncateAgentObservation(iterErrorMessage, 2500)}. Perbaiki dan coba lagi."
                                )
                            )
                            continue
                        }

                        // Semua tool pada iterasi ini sukses
                        consecutiveErrorCount = 0
                        activeState = activeState.copy(
                            completedSteps = newCompletedSteps,
                            lastOutput = truncateAgentObservation(iterationSummary, 1500),
                            status = when {
                                parsed.askUserQuestion != null -> AgentState.STATUS_WAITING_USER
                                parsed.hasDone -> AgentState.STATUS_DONE
                                else -> AgentState.STATUS_RUNNING
                            }
                        )
                        withContext(Dispatchers.IO) {
                            AgentStateRepository.save(getApplication(), activeState)
                        }

                        if (parsed.askUserQuestion != null) {
                            finalAssistantContent = "${accumulatedObservations.joinToString("\n\n")}\n\n❓ ${parsed.askUserQuestion}"
                            break
                        }

                        if (parsed.hasDone) {
                            val cleanClosing = stripToolDirectivesForSummary(aiText)
                            finalAssistantContent = if (cleanClosing.isNotEmpty()) {
                                "${accumulatedObservations.joinToString("\n\n")}\n\n$cleanClosing"
                            } else {
                                "${accumulatedObservations.joinToString("\n\n")}\n\n✅ Tugas selesai."
                            }

                            if (_detailState.value.isTaskRunning && updatedTaskQueue.isNotEmpty()) {
                                val cIdx = baseSession.currentTaskIndex
                                updatedTaskQueue = baseSession.taskQueue.mapIndexed { idx, task ->
                                    if (idx == cIdx) task.copy(isCompleted = true) else task
                                }
                                val nextQueueIdx = cIdx + 1
                                updatedTaskIndex = nextQueueIdx
                                if (nextQueueIdx < updatedTaskQueue.size) {
                                    val nextTask = updatedTaskQueue[nextQueueIdx]
                                    nextTaskPromptToTrigger = "Tugas sebelumnya berhasil. Lanjut ke tugas berikutnya: ${nextTask.description}. Berikan [TOOL] untuk mengeksekusinya."
                                } else {
                                    _listState.update { it.copy(isTaskRunning = false) }
                                    _detailState.update { it.copy(isTaskRunning = false) }
                                    finalAssistantContent += "\n\n✅ Semua tugas dalam antrean telah diselesaikan."
                                }
                            }
                            break
                        }

                        iteration++
                        if (iteration < currentMaxIterations) {
                            val estimateSuffixNext = if (isAiPlannedEstimate) " (estimasi AI)" else ""
                            _detailState.update {
                                it.copy(
                                    agentCurrentIteration = iteration + 1,
                                    agentCurrentMaxIterations = currentMaxIterations,
                                    agentIsAiEstimate = isAiPlannedEstimate,
                                    streamingText = "🤖 Iterasi ${iteration + 1}/$currentMaxIterations$estimateSuffixNext: Mengevaluasi hasil tool..."
                                )
                            }
                            reactMessages.add(ChatMessage(role = "assistant", content = aiText))
                            reactMessages.add(
                                ChatMessage(
                                    role = "user",
                                    content = "Hasil eksekusi tool:\n$iterationSummary\n\nLanjutkan langkah berikutnya dengan [TOOL], keluarkan [EXTEND +N] jika butuh iterasi tambahan, atau jika sudah selesai kirim ringkasan dan akhiri dengan [DONE]."
                                )
                            )
                        } else {
                            reachedIterationLimit = true
                            finalAssistantContent = "${accumulatedObservations.joinToString("\n\n")}\n\nℹ️ Batas maksimal $currentMaxIterations iterasi Agent tercapai. Tekan tombol \"Lanjutkan\" untuk meneruskan tugas."
                        }
                    }

                    if (finalAssistantContent.isBlank()) {
                        finalAssistantContent = if (accumulatedObservations.isNotEmpty()) {
                            accumulatedObservations.joinToString("\n\n")
                        } else {
                            lastAiResponse
                        }
                    }
                }

                // Simpan ke Permanent Script Cache
                if (settings.isScriptCacheEnabled) {
                    ScriptCacheRepository.saveCachedAnswer(getApplication(), trimmedText, finalAssistantContent)
                }

                // Terjemahkan jawaban AI secara offline jika Offline Translator aktif
                if (OfflineTranslatorHelper.isEnabled(getApplication())) {
                    val dictionary = OfflineTranslatorHelper.loadDictionary(getApplication())
                    finalAssistantContent = OfflineTranslatorHelper.translate(finalAssistantContent, dictionary)
                }

                val replyTime = System.currentTimeMillis()
                val durationSeconds = (replyTime - startTime) / 1000f
                val countValue = generatedTokenCount.get()
                val finalTokenCount = if (countValue > 0) {
                    countValue
                } else {
                    if (finalAssistantContent.isBlank()) 0 else (finalAssistantContent.trim().length / 4).coerceAtLeast(1)
                }
                val tokPerSec = if (durationSeconds > 0f) finalTokenCount / durationSeconds else 0f
                val assistantMessage = ChatMessage(
                    id = replyTime,
                    role = "assistant",
                    content = finalAssistantContent,
                    timestamp = replyTime,
                    sources = retrievedSources.toList(),
                    shellOutput = shellOutput,
                    webSources = if (currentWebSources.isNotEmpty()) currentWebSources.toList() else null,
                    tokenCount = finalTokenCount,
                    tokensPerSecond = tokPerSec
                )

                val finalSession = sessionWithUserMsg.copy(
                    messages = sessionWithUserMsg.messages + assistantMessage,
                    updatedAt = replyTime,
                    taskQueue = updatedTaskQueue,
                    currentTaskIndex = updatedTaskIndex
                )

                val latestList = _listState.value.sessions.map {
                    if (it.id == sessionId) finalSession else it
                }.sortedByDescending { it.updatedAt }

                _listState.update { it.copy(sessions = latestList) }
                _detailState.update {
                    it.copy(
                        session = finalSession,
                        streamingText = null,
                        isGenerating = false,
                        error = null,
                        attachedFileName = null,
                        attachedFileContent = null,
                        canContinueAgent = reachedIterationLimit
                    )
                }

                if (_detailState.value.isTtsEnabled) {
                    ttsManager?.speak(finalAssistantContent)
                }

                ChatStorage.saveSessions(getApplication(), latestList)

                if (!isAgentContinuation) {
                    val appContext = getApplication<Application>()
                    viewModelScope.launch(Dispatchers.IO) {
                        AgentMemoryRepository.extractFromConversation(
                            context = appContext,
                            userMessage = trimmedText,
                            assistantReply = finalAssistantContent
                        )
                    }
                }

                // Jika ada tugas berikutnya dalam antrean yang perlu dijalankan:
                if (nextTaskPromptToTrigger != null && _detailState.value.isTaskRunning) {
                    sendMessage(sessionId, nextTaskPromptToTrigger, activeFilterKitab)
                }

            } catch (_: kotlinx.coroutines.CancellationException) {
                _detailState.update {
                    it.copy(
                        isGenerating = false,
                        streamingText = null,
                        isTaskRunning = false
                    )
                }
                _listState.update { it.copy(isTaskRunning = false) }
            } catch (t: Throwable) {
                _detailState.update {
                    it.copy(
                        streamingText = null,
                        isGenerating = false,
                        isTaskRunning = false,
                        error = t.message ?: "Gagal menghasilkan respons model."
                    )
                }
                _listState.update { it.copy(isTaskRunning = false) }
            } finally {
                if (isTurboActive) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        revertTurboBoost()
                    }
                }
            }
        }
    }

    private suspend fun runNativeInference(
        handle: Long,
        prompt: String,
        settings: GenerationSettings,
        onToken: (String) -> Unit
    ): String = withContext(Dispatchers.Default) {
        val sb = StringBuilder()
        var completed = false
        var failure: Throwable? = null

        val callback = object : TokenCallback {
            override fun onToken(token: String) {
                sb.append(token)
                onToken(token)
            }

            override fun onComplete(fullText: String) {
                completed = true
                if (fullText.isNotEmpty() && sb.isEmpty()) {
                    sb.append(fullText)
                }
            }

            override fun onError(error: Throwable) {
                completed = true
                failure = error
            }
        }

        try {
            LlamaNativeBridge.nativeGenerateStreaming(
                handle = handle,
                prompt = prompt,
                maxTokens = settings.maxTokens,
                temperature = settings.temperature,
                topK = settings.topK,
                callback = callback
            )
        } catch (_: UnsatisfiedLinkError) {
            return@withContext LlamaNativeBridge.nativeGenerate(
                handle = handle,
                prompt = prompt,
                maxTokens = settings.maxTokens,
                temperature = settings.temperature,
                topK = settings.topK
            )
        } catch (t: Throwable) {
            failure = t
        }

        if (failure != null && sb.isEmpty()) {
            try {
                return@withContext LlamaNativeBridge.nativeGenerate(
                    handle = handle,
                    prompt = prompt,
                    maxTokens = settings.maxTokens,
                    temperature = settings.temperature,
                    topK = settings.topK
                )
            } catch (_: Throwable) {
                throw failure ?: Throwable("Gagal menghasilkan respons model.")
            }
        }

        sb.toString()
    }

    private suspend fun runNativeVisionInference(
        handle: Long,
        prompt: String,
        imageBytes: ByteArray,
        imageWidth: Int,
        imageHeight: Int,
        settings: GenerationSettings,
        onToken: (String) -> Unit
    ): String = withContext(Dispatchers.Default) {
        val sb = StringBuilder()
        var completed = false
        var failure: Throwable? = null

        val callback = object : TokenCallback {
            override fun onToken(token: String) {
                sb.append(token)
                onToken(token)
            }

            override fun onComplete(fullText: String) {
                completed = true
                if (fullText.isNotEmpty() && sb.isEmpty()) {
                    sb.append(fullText)
                }
            }

            override fun onError(error: Throwable) {
                completed = true
                failure = error
            }
        }

        try {
            LlamaNativeBridge.nativeGenerateVision(
                handle = handle,
                prompt = prompt,
                imageBytes = imageBytes,
                imageWidth = imageWidth,
                imageHeight = imageHeight,
                maxTokens = settings.maxTokens,
                temperature = settings.temperature,
                topK = settings.topK,
                callback = callback
            )
        } catch (t: Throwable) {
            failure = t
        }

        if (failure != null && sb.isEmpty()) {
            throw failure ?: Throwable("Gagal menjalankan Vision model.")
        }

        sb.toString()
    }

    private fun buildAgentSystemPrompt(
        settings: GenerationSettings,
        planMemory: String? = null,
        memoryContext: String? = null
    ): String {
        val rawAgentPrompt = settings.agentSystemPrompt.ifBlank {
            GenerationSettingsDefaults.DEFAULT_AGENT_SYSTEM_PROMPT
        }
        val ensuredPrompt = SettingsRepository.ensureAgentPromptFormat(rawAgentPrompt)
        val agentPrompt = if (settings.isDynamicPlanningEnabled) {
            ensuredPrompt
        } else {
            ensuredPrompt.replace(
                Regex("""=== DYNAMIC REACT PLANNING ===[\s\S]*?(?=\n\n=== AGENT MEMORY ===|\n\nSkills tersedia:|$)""", RegexOption.IGNORE_CASE),
                ""
            ).trim()
        }
        return buildString {
            append(settings.systemPrompt)
            if (agentPrompt.isNotBlank()) {
                append("\n\n")
                append(agentPrompt)
            }
            if (!agentPrompt.contains("uiautomator dump", ignoreCase = true)) {
                append("\n\nPerintah Tambahan:\n- uiautomator dump /sdcard/window_dump.xml\n- cat /sdcard/window_dump.xml")
            }
            if (!agentPrompt.contains("SEBELUM mengetuk tombol", ignoreCase = true)) {
                append("\n\nPENTING (SCREEN READER):\nSEBELUM mengetuk tombol, SELALU jalankan `uiautomator dump` dan `cat` untuk melihat layar. Cari teks atau content-desc yang sesuai target. Ambil koordinat dari atribut bounds, hitung titik tengahnya, lalu `input tap`.")
            }
            if (!agentPrompt.contains("PENULISAN FILE", ignoreCase = true)) {
                append("\n\nPENTING (GODOT GAME DEVELOPMENT & PENULISAN FILE):\nJika pengguna meminta dibuatkan game Godot:\n- Buat 3 file: `project.godot`, `main.tscn`, dan `main.gd` di folder game `/sdcard/nama_game/`.\n- Gunakan format `.tscn` Godot 4.x yang valid (ext_resource, sub_resource, node seperti Node3D, MeshInstance3D, Camera3D, CharacterBody3D, Sprite2D, dll).\n- Tulis GDScript dengan sintaks Godot 4 (extends Node, func _ready(), func _process(delta), logika gerakan, tabrakan, dan skor).\n- Untuk menulis file kode atau skrip panjang, utamakan direktif `[WRITE_FILE] /path/file` dengan isi lengkap di baris bawahnya.")
            }
            if (!agentPrompt.contains("Termux", ignoreCase = true)) {
                append("\n\nAKSES TERMUX & ALAT LINUX:\nKamu memiliki akses ke Termux. Kamu bisa menggunakan perintah Python, Node.js, GCC, Git, FFmpeg, dan alat Linux lainnya. Gunakan perintah [SHELL] untuk menjalankannya.")
            }
            if (!agentPrompt.contains("music_generator", ignoreCase = true)) {
                append("\n\n12. music_generator:\n<tool_call name=\"music_generator\">{\"sections\": [{\"name\": \"intro\", \"pianoNotes\": [[261.63, 1000], [329.63, 1000]], \"bassNotes\": [], \"rhythm\": \"none\", \"bpm\": 120, \"durationMs\": 5000}], \"output_name\": \"lagu.mp3\", \"format\": \"mp3\"}</tool_call>\n-> Untuk membuat lagu dengan struktur (intro, verse, chorus, outro). AI bisa memanggil ini dengan 4 section berbeda atau memanggil tool berkali-kali.\n13. play_audio:\n<tool_call name=\"play_audio\">{\"file_path\": \"/sdcard/Download/lagu.mp3\"}</tool_call>\n-> Untuk memutar file musik yang sudah dibuat.\n\nINSTRUKSI COMPOSER MODE (MUSIC GENERATOR):\nJika user meminta lagu dengan drama/variasi, buat 4 section: intro (piano saja), verse (piano + bass), chorus (piano + bass + drum), outro (piano saja). Panggil tool `<tool_call name=\"music_generator\">` dengan parameter sections yang berisi 4 section tersebut.")
            }
            if (!agentPrompt.contains("EKSTRAK FILE ZIP", ignoreCase = true)) {
                append("\n\nEKSTRAK FILE ZIP:\nJika pengguna mengunggah file .zip dan meminta untuk mengekstraknya, gunakan [TOOL] extract_zip.")
            }
            if (!agentPrompt.contains("Skills tersedia:", ignoreCase = true)) {
                append("\n\nSkills tersedia: [${AgentSkillRepository.formatSkillsSummary()}]. Gunakan [TOOL] load_skill <nama> untuk memuat skill saat dibutuhkan.")
            }
            if (!memoryContext.isNullOrBlank()) {
                append("\n\n")
                append(memoryContext)
            }
            if (!planMemory.isNullOrBlank()) {
                append("\n\n")
                append(planMemory)
            }
        }
    }

    private fun compactAgentMessages(
        messages: List<ChatMessage>,
        maxTotalChars: Int
    ): List<ChatMessage> {
        if (messages.size <= 6) {
            return messages.map { msg ->
                if (msg.content.length > maxTotalChars / 2) {
                    msg.copy(content = truncateAgentObservation(msg.content, maxTotalChars / 2))
                } else {
                    msg
                }
            }
        }

        val currentTotal = messages.sumOf { it.content.length }
        if (currentTotal <= maxTotalChars && messages.size <= 12) {
            return messages
        }

        val firstMsg = messages.first()
        val keptTail = mutableListOf<ChatMessage>()
        var remainingBudget = (maxTotalChars - firstMsg.content.length.coerceAtMost(maxTotalChars / 3)).coerceAtLeast(1500)

        for (msg in messages.drop(1).asReversed()) {
            val cappedContent = if (msg.content.length > 3500) {
                truncateAgentObservation(msg.content, 3500)
            } else {
                msg.content
            }
            if (remainingBudget - cappedContent.length >= 0 || keptTail.size < 2) {
                keptTail.add(0, msg.copy(content = cappedContent))
                remainingBudget -= cappedContent.length
            } else {
                break
            }
        }

        val omittedCount = (messages.size - 1 - keptTail.size).coerceAtLeast(0)
        return if (omittedCount > 0) {
            val notice = ChatMessage(
                role = "assistant",
                content = "[Manajemen Konteks: $omittedCount giliran sebelumnya diringkas dalam Memori Eksekusi Agent.]"
            )
            listOf(firstMsg, notice) + keptTail
        } else {
            listOf(firstMsg) + keptTail
        }
    }

    private fun buildMultiTurnChatMLPrompt(
        messages: List<ChatMessage>,
        settings: GenerationSettings,
        ragContext: String? = null,
        webSearchContext: String? = null,
        rootAgentEnabled: Boolean = false,
        executionMode: String = "CUSTOM",
        planMemory: String? = null,
        memoryContext: String? = null
    ): String {
        val sb = StringBuilder()
        sb.append("<|im_start|>system\n")
        if (rootAgentEnabled) {
            sb.append(buildAgentSystemPrompt(settings, planMemory, memoryContext))
        } else {
            sb.append(settings.systemPrompt)
            if (!memoryContext.isNullOrBlank()) {
                sb.append("\n\n")
                sb.append(memoryContext)
            }
        }
        if (!ragContext.isNullOrBlank()) {
            sb.append("\n\n")
            sb.append(ragContext)
        }
        if (!webSearchContext.isNullOrBlank()) {
            sb.append("\n\nKonteks Internet:\n")
            sb.append(webSearchContext)
            sb.append("\n\nGunakan konteks internet berikut untuk menjawab pertanyaan user.")
        }
        sb.append("<|im_end|>\n")
        for (msg in messages) {
            when (msg.role) {
                "user" -> {
                    val promptWithAttachment = if (!msg.attachmentContent.isNullOrEmpty()) {
                        """
                        [Lampiran: ${msg.attachmentName ?: "file.txt"}]
                        ---
                        ${msg.attachmentContent}
                        ---
                        
                        ${msg.content}
                        """.trimIndent()
                    } else {
                        msg.content
                    }
                    sb.append("<|im_start|>user\n")
                    sb.append(promptWithAttachment)
                    sb.append("<|im_end|>\n")
                }
                "assistant" -> {
                    sb.append("<|im_start|>assistant\n")
                    sb.append(msg.content)
                    sb.append("<|im_end|>\n")
                }
            }
        }
        sb.append("<|im_start|>assistant\n")
        return sb.toString()
    }

    fun deleteSession(sessionId: String) {
        val updated = _listState.value.sessions.filterNot { it.id == sessionId }
        _listState.update { it.copy(sessions = updated) }
        if (_detailState.value.session?.id == sessionId) {
            _detailState.update {
                it.copy(
                    session = null,
                    streamingText = null,
                    error = null,
                    attachedFileName = null,
                    attachedFileContent = null,
                    isTaskRunning = false
                )
            }
        }
        viewModelScope.launch {
            ChatStorage.deleteSession(getApplication(), sessionId)
        }
    }

    fun renameSession(sessionId: String, newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) return

        val now = System.currentTimeMillis()
        val updated = _listState.value.sessions.map { session ->
            if (session.id == sessionId) {
                session.copy(title = trimmed, updatedAt = now)
            } else {
                session
            }
        }.sortedByDescending { it.updatedAt }

        _listState.update { it.copy(sessions = updated) }
        if (_detailState.value.session?.id == sessionId) {
            val updatedDetail = updated.find { it.id == sessionId }
            _detailState.update { it.copy(session = updatedDetail) }
        }

        viewModelScope.launch {
            ChatStorage.saveSessions(getApplication(), updated)
        }
    }

    fun clearDetailError() {
        _detailState.update { it.copy(error = null) }
    }

    fun setDebateRounds(rounds: Int) {
        val clamped = rounds.coerceIn(1, DualModelDebateHelper.MAX_DEBATE_ROUNDS)
        getApplication<Application>()
            .getSharedPreferences(PREF_DEBATE, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_DEBATE_ROUNDS, clamped)
            .apply()
        _detailState.update { it.copy(debateRounds = clamped) }
    }

    fun setDebateSystemPromptA(text: String) {
        _detailState.update { it.copy(debateSystemPromptA = text) }
    }

    fun setDebateSystemPromptB(text: String) {
        _detailState.update { it.copy(debateSystemPromptB = text) }
    }

    fun startDebate(topic: String) {
        val trimmedTopic = topic.trim()
        if (trimmedTopic.isEmpty()) {
            _detailState.update { it.copy(error = "Topik debat tidak boleh kosong.") }
            return
        }
        val promptA = _detailState.value.debateSystemPromptA.trim()
        val promptB = _detailState.value.debateSystemPromptB.trim()
        if (promptA.isEmpty() || promptB.isEmpty()) {
            _detailState.update { it.copy(error = "Persona AI A dan AI B tidak boleh kosong.") }
            return
        }
        if (_detailState.value.isDebating || _detailState.value.isGenerating) return

        val context = getApplication<Application>()
        val modelAPath = ModelRepository.getModelFile(context)?.absolutePath
        val modelBPath = ModelRepository.getModelBFile(context)?.absolutePath

        if (modelAPath.isNullOrBlank()) {
            _detailState.update {
                it.copy(error = "Model A (.gguf) belum dipilih. Pilih Model A di Pengaturan Model terlebih dahulu.")
            }
            return
        }
        if (modelBPath.isNullOrBlank()) {
            _detailState.update {
                it.copy(error = "Model B (.gguf) belum dipilih. Pilih Model B di Pengaturan Model terlebih dahulu.")
            }
            return
        }

        val configuredRounds = _detailState.value.debateRounds.coerceIn(1, DualModelDebateHelper.MAX_DEBATE_ROUNDS)

        val currentSessions = _listState.value.sessions.toMutableList()
        val now = System.currentTimeMillis()
        val existingDetailSession = _detailState.value.session
        val targetSession = if (existingDetailSession != null) {
            currentSessions.find { it.id == existingDetailSession.id } ?: existingDetailSession
        } else {
            ChatSession(
                id = UUID.randomUUID().toString(),
                title = "Debat: ${trimmedTopic.take(24)}",
                messages = emptyList(),
                createdAt = now,
                updatedAt = now,
                executionMode = _listState.value.selectedExecutionMode,
                profileName = _listState.value.selectedProfile,
                taskQueue = emptyList(),
                currentTaskIndex = 0
            )
        }

        val sessionId = targetSession.id
        var nextMsgId = maxOf(
            now,
            (targetSession.messages.maxOfOrNull { it.id } ?: 0L) + 1L
        )

        val topicMessage = ChatMessage(
            id = nextMsgId++,
            role = "user",
            content = "🗣️ [Dual Model Debate • $configuredRounds Putaran]\nTopik: $trimmedTopic",
            timestamp = now
        )

        val updatedTitle = if (targetSession.title == "Percakapan Baru") {
            "Debat: ${trimmedTopic.take(24)}"
        } else {
            targetSession.title
        }

        val sessionWithTopic = targetSession.copy(
            title = updatedTitle,
            messages = targetSession.messages + topicMessage,
            updatedAt = now
        )

        val idx = currentSessions.indexOfFirst { it.id == sessionId }
        if (idx >= 0) {
            currentSessions[idx] = sessionWithTopic
        } else {
            currentSessions.add(0, sessionWithTopic)
        }
        val sortedSessions = currentSessions.sortedByDescending { it.updatedAt }

        _listState.update { it.copy(sessions = sortedSessions) }
        _detailState.update {
            it.copy(
                session = sessionWithTopic,
                isDebating = true,
                isGenerating = true,
                debateProgress = "Putaran 1/$configuredRounds...",
                streamingText = "⚔️ Putaran 1/$configuredRounds... (Memuat Model A)",
                error = null
            )
        }

        currentGenerationJob = viewModelScope.launch {
            ChatStorage.saveSessions(context, sortedSessions)

            DualModelDebateHelper.runDebate(
                context = context,
                topic = trimmedTopic,
                modelAPath = modelAPath,
                modelBPath = modelBPath,
                systemPromptA = promptA,
                systemPromptB = promptB,
                maxRounds = configuredRounds,
                onProgress = { round, total, speaker ->
                    val progressText = "Putaran $round/$total..."
                    _detailState.update { state ->
                        state.copy(
                            debateProgress = progressText,
                            streamingText = "⚔️ $progressText ($speaker sedang memproses)"
                        )
                    }
                },
                onUpdate = { turnText ->
                    val turnTime = System.currentTimeMillis()
                    nextMsgId = maxOf(nextMsgId, turnTime)
                    val debateMsg = ChatMessage(
                        id = nextMsgId++,
                        role = "assistant",
                        content = turnText,
                        timestamp = turnTime
                    )

                    val latestSessions = _listState.value.sessions.toMutableList()
                    val sIdx = latestSessions.indexOfFirst { it.id == sessionId }
                    val base = if (sIdx >= 0) latestSessions[sIdx] else (_detailState.value.session ?: sessionWithTopic)
                    val updatedSession = base.copy(
                        messages = base.messages + debateMsg,
                        updatedAt = turnTime
                    )
                    if (sIdx >= 0) {
                        latestSessions[sIdx] = updatedSession
                    } else {
                        latestSessions.add(0, updatedSession)
                    }
                    val sortedLatest = latestSessions.sortedByDescending { it.updatedAt }
                    _listState.update { it.copy(sessions = sortedLatest) }

                    val currentProgress = _detailState.value.debateProgress ?: "Putaran..."
                    val nextStatus = if (turnText.startsWith("AI A:")) {
                        "🤖 $currentProgress Sequential Loading: AI B..."
                    } else {
                        "🤖 $currentProgress Sequential Loading: AI A..."
                    }

                    _detailState.update { state ->
                        if (state.session?.id == sessionId) {
                            state.copy(
                                session = updatedSession,
                                streamingText = nextStatus
                            )
                        } else {
                            state.copy(streamingText = nextStatus)
                        }
                    }

                    viewModelScope.launch {
                        ChatStorage.saveSessions(context, sortedLatest)
                    }
                },
                onComplete = {
                    val finishTime = System.currentTimeMillis()
                    nextMsgId = maxOf(nextMsgId, finishTime)
                    val summaryMsg = ChatMessage(
                        id = nextMsgId++,
                        role = "assistant",
                        content = "✅ Dual Model Debate selesai ($configuredRounds putaran, memori model dibebaskan).",
                        timestamp = finishTime
                    )
                    val latestSessions = _listState.value.sessions.toMutableList()
                    val sIdx = latestSessions.indexOfFirst { it.id == sessionId }
                    val base = if (sIdx >= 0) latestSessions[sIdx] else _detailState.value.session
                    if (base != null) {
                        val updatedSession = base.copy(
                            messages = base.messages + summaryMsg,
                            updatedAt = finishTime
                        )
                        if (sIdx >= 0) {
                            latestSessions[sIdx] = updatedSession
                        } else {
                            latestSessions.add(0, updatedSession)
                        }
                        val sortedLatest = latestSessions.sortedByDescending { it.updatedAt }
                        _listState.update { it.copy(sessions = sortedLatest) }
                        _detailState.update { state ->
                            if (state.session?.id == sessionId) {
                                state.copy(
                                    session = updatedSession,
                                    isDebating = false,
                                    isGenerating = false,
                                    debateProgress = null,
                                    streamingText = null
                                )
                            } else {
                                state.copy(
                                    isDebating = false,
                                    isGenerating = false,
                                    debateProgress = null,
                                    streamingText = null
                                )
                            }
                        }
                        viewModelScope.launch {
                            ChatStorage.saveSessions(context, sortedLatest)
                        }
                    } else {
                        _detailState.update {
                            it.copy(
                                isDebating = false,
                                isGenerating = false,
                                debateProgress = null,
                                streamingText = null
                            )
                        }
                    }
                },
                onError = { errMsg ->
                    _detailState.update {
                        it.copy(
                            isDebating = false,
                            isGenerating = false,
                            debateProgress = null,
                            streamingText = null,
                            error = "Dual Model Debate gagal: $errMsg"
                        )
                    }
                }
            )
        }
    }

    private suspend fun executeMusicToolCalls(rawText: String): List<String> {
        val toolRegex = Regex("""<tool_call\s+name=["']([^"']+)["']\s*>([\s\S]*?)</tool_call>""", RegexOption.IGNORE_CASE)
        val matches = toolRegex.findAll(rawText).toList()
        if (matches.isEmpty()) return emptyList()

        val results = mutableListOf<String>()
        for (match in matches) {
            val toolName = match.groupValues[1].trim().lowercase()
            val rawJson = match.groupValues[2].trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()

            when (toolName) {
                "music_generator" -> {
                    val feedback = withContext(Dispatchers.IO) {
                        try {
                            val json = JSONObject(rawJson)
                            val sectionsArr = json.optJSONArray("sections") ?: JSONArray()
                            val sections = mutableListOf<SongSection>()
                            for (i in 0 until sectionsArr.length()) {
                                val secObj = sectionsArr.optJSONObject(i) ?: continue
                                sections.add(
                                    SongSection(
                                        name = secObj.optString("name", "section_${i + 1}"),
                                        pianoNotes = parseNotePairs(secObj.optJSONArray("pianoNotes")),
                                        bassNotes = parseNotePairs(secObj.optJSONArray("bassNotes")),
                                        rhythm = secObj.optString("rhythm", "none"),
                                        bpm = secObj.optInt("bpm", 120),
                                        durationMs = secObj.optInt("durationMs", 5000)
                                    )
                                )
                            }
                            if (sections.isEmpty()) {
                                return@withContext "❌ Error music_generator: Parameter 'sections' kosong."
                            }
                            val format = json.optString("format", "").trim().lowercase()
                            var outputName = json.optString("output_name", "lagu.mp3").trim().ifEmpty { "lagu.mp3" }
                            if (!outputName.endsWith(".mp3", true) && !outputName.endsWith(".wav", true)) {
                                outputName = if (format == "wav") "$outputName.wav" else "$outputName.mp3"
                            } else if (format == "wav" && outputName.endsWith(".mp3", true)) {
                                outputName = outputName.dropLast(4) + ".wav"
                            }

                            val outFile = MusicGeneratorHelper.generateFullSong(
                                context = getApplication(),
                                sections = sections,
                                outputFileName = outputName
                            )
                            "✅ File musik berhasil dibuat: ${outFile.absolutePath}"
                        } catch (t: Throwable) {
                            Log.e("ChatViewModel", "Error executing music_generator", t)
                            "❌ Error music_generator: ${t.message ?: "Format JSON tidak valid"}"
                        }
                    }
                    results.add(feedback)
                }

                "play_audio" -> {
                    val feedback = try {
                        val json = JSONObject(rawJson)
                        val filePath = json.optString("file_path", "").trim()
                        if (filePath.isEmpty()) {
                            "❌ Error play_audio: Parameter 'file_path' kosong."
                        } else {
                            val file = File(filePath)
                            if (!file.exists()) {
                                "❌ Error play_audio: File tidak ditemukan di $filePath"
                            } else {
                                withContext(Dispatchers.Main) {
                                    MusicGeneratorHelper.playAudio(getApplication(), file)
                                }
                                "✅ Memutar audio: ${file.absolutePath}"
                            }
                        }
                    } catch (t: Throwable) {
                        Log.e("ChatViewModel", "Error executing play_audio", t)
                        "❌ Error play_audio: ${t.message ?: "Gagal memutar file"}"
                    }
                    results.add(feedback)
                }
            }
        }
        return results
    }

    private fun parseNotePairs(arr: JSONArray?): List<Pair<Double, Int>> {
        if (arr == null) return emptyList()
        val list = mutableListOf<Pair<Double, Int>>()
        for (i in 0 until arr.length()) {
            val pairArr = arr.optJSONArray(i) ?: continue
            if (pairArr.length() >= 2) {
                val freq = pairArr.optDouble(0, 0.0)
                val dur = pairArr.optInt(1, 500)
                list.add(freq to dur)
            }
        }
        return list
    }

    fun extractAttachedZip(sessionId: String, destinationFolder: String? = null) {
        val currentDetail = _detailState.value
        val zipPath = currentDetail.attachedFilePath ?: return
        val fileName = currentDetail.attachedFileName ?: File(zipPath).name
        val sizeBytes = currentDetail.attachedFileSizeBytes
        if (currentDetail.isGenerating) return

        val baseFolderName = fileName.substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "zip_extracted" }
        val targetFolder = destinationFolder?.trim()?.takeIf { it.isNotEmpty() }
            ?: "/sdcard/Download/extracted_$baseFolderName"

        val currentSessions = _listState.value.sessions.toMutableList()
        val sessionIndex = currentSessions.indexOfFirst { it.id == sessionId }
        val baseSession = if (sessionIndex >= 0) {
            currentSessions[sessionIndex]
        } else {
            currentDetail.session ?: return
        }

        val now = System.currentTimeMillis()
        val displayAttachment = if (sizeBytes != null) {
            "$fileName (${formatAttachmentSize(sizeBytes)})"
        } else {
            fileName
        }
        val userMsg = ChatMessage(
            id = now,
            role = "user",
            content = "Ekstrak file ZIP ke $targetFolder",
            timestamp = now,
            attachmentName = displayAttachment,
            attachmentContent = "User melampirkan file ZIP di: $zipPath"
        )
        val sessionWithUser = baseSession.copy(
            messages = baseSession.messages + userMsg,
            updatedAt = now
        )
        if (sessionIndex >= 0) {
            currentSessions[sessionIndex] = sessionWithUser
        } else {
            currentSessions.add(0, sessionWithUser)
        }
        val sortedAfterUser = currentSessions.sortedByDescending { it.updatedAt }
        _listState.update { it.copy(sessions = sortedAfterUser) }
        _detailState.update {
            it.copy(
                session = sessionWithUser,
                isGenerating = true,
                streamingText = "📦 Mengekstrak `$fileName` ke `$targetFolder`...",
                error = null,
                attachedFileName = null,
                attachedFileContent = null,
                attachedFilePath = null,
                attachedFileSizeBytes = null,
                isZipAttachment = false
            )
        }

        viewModelScope.launch {
            val extractOutput = withContext(Dispatchers.IO) {
                RootShellExecutor.extractZip(zipPath, targetFolder)
            }
            val replyTime = System.currentTimeMillis()
            val assistantText = if (extractOutput.startsWith("Error:", ignoreCase = true)) {
                "❌ Gagal mengekstrak ZIP:\n$extractOutput"
            } else {
                "✅ File ZIP berhasil diekstrak ke `$targetFolder`.\n\n$extractOutput"
            }
            val assistantMsg = ChatMessage(
                id = replyTime,
                role = "assistant",
                content = assistantText,
                timestamp = replyTime,
                shellOutput = extractOutput
            )
            val finalSession = sessionWithUser.copy(
                messages = sessionWithUser.messages + assistantMsg,
                updatedAt = replyTime
            )
            val latestList = _listState.value.sessions.map {
                if (it.id == sessionId) finalSession else it
            }.sortedByDescending { it.updatedAt }

            _listState.update { it.copy(sessions = latestList) }
            _detailState.update {
                it.copy(
                    session = finalSession,
                    isGenerating = false,
                    streamingText = null
                )
            }
            ChatStorage.saveSessions(getApplication(), latestList)
        }
    }

    private fun parseUnzipCommand(cmd: String): Pair<String, String>? {
        val trimmed = cmd.trim()
        if (!trimmed.startsWith("unzip ", ignoreCase = true)) return null
        val regex = Regex("""^unzip\s+(?:-[a-zA-Z]+\s+)*(["']?)([^"'\s]+)\1\s+-d\s+(["']?)([^"']+)\3(?:\s*)$""", RegexOption.IGNORE_CASE)
        val match = regex.find(trimmed)
        if (match != null) {
            return match.groupValues[2].trim() to match.groupValues[4].trim()
        }
        val quotedRegex = Regex("""^unzip\s+(?:-[a-zA-Z]+\s+)*"([^"]+)"\s+-d\s+"([^"]+)"(?:\s*)$""", RegexOption.IGNORE_CASE)
        val qMatch = quotedRegex.find(trimmed)
        if (qMatch != null) {
            return qMatch.groupValues[1].trim() to qMatch.groupValues[2].trim()
        }
        return null
    }

    private fun queryUriFileSize(context: Context, uri: Uri): Long? {
        return try {
            if (uri.scheme == "file") {
                File(uri.path ?: "").takeIf { it.exists() }?.length()
            } else {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val sizeIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && cursor.moveToFirst() && !cursor.isNull(sizeIdx)) {
                        cursor.getLong(sizeIdx)
                    } else {
                        null
                    }
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun formatAttachmentSize(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private data class AgentToolCall(
        val toolName: String,
        val args: String
    )

    private data class ParsedOpenInterpreterOutput(
        val tools: List<AgentToolCall>,
        val hasDone: Boolean,
        val askUserQuestion: String?
    )

    private data class ParsedDynamicPlan(
        val task: String,
        val estimatedIterations: Int?,
        val steps: List<String>
    )

    private fun parseDynamicPlan(aiText: String): ParsedDynamicPlan? {
        val normalized = aiText.replace("\r\n", "\n")
        val planMatch = Regex(
            """\[PLAN\]\s*([\s\S]*?)(?:\[PLAN_END\]|(?=\n\[TOOL\]|\n\[DONE\]|\n\[ASK_USER\]|\n\[EXTEND|$))""",
            RegexOption.IGNORE_CASE
        ).find(normalized) ?: return null

        val body = planMatch.groupValues[1].trim()
        if (body.isEmpty()) return null

        val task = Regex("""(?im)^Task\s*:\s*(.+)$""")
            .find(body)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            .orEmpty()

        val estimated = Regex("""(?im)^Estimated\s+iterations?\s*:\s*(\d+)""")
            .find(body)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()

        val steps = Regex("""(?m)^\s*\d+[.)]\s*(.+)$""")
            .findAll(body)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .toList()

        return ParsedDynamicPlan(
            task = task,
            estimatedIterations = estimated,
            steps = steps
        )
    }

    private fun parseExtendIterations(aiText: String): Int? {
        val matches = Regex("""\[EXTEND\s*\+?\s*(\d+)\]""", RegexOption.IGNORE_CASE)
            .findAll(aiText)
            .mapNotNull { it.groupValues[1].toIntOrNull()?.takeIf { n -> n > 0 } }
            .toList()
        return if (matches.isEmpty()) null else matches.sum()
    }

    private fun parseOpenInterpreterResponse(aiText: String): ParsedOpenInterpreterOutput {
        val normalized = aiText.replace("\r\n", "\n")
        val toolRegex = Regex("""\[TOOL\]\s*(\w+)\s*([\s\S]*?)(?=\n\[TOOL\]|\n\[DONE\]|\n\[ASK_USER\]|\n\[PLAN\]|\n\[PLAN_END\]|\n\[EXTEND|$)""")
        val toolMatches = toolRegex.findAll(normalized)
            .map { match ->
                AgentToolCall(
                    toolName = match.groupValues[1].trim(),
                    args = match.groupValues[2].trim()
                )
            }
            .filter { it.toolName.isNotEmpty() }
            .toMutableList()

        // Fallback untuk format lama jika masih digunakan custom prompt
        if (toolMatches.isEmpty()) {
            val legacy = parseLegacyAgentDirectives(normalized)
            legacy.writes.forEach { w ->
                toolMatches.add(AgentToolCall("write_file", "${w.path}\n---\n${w.content}"))
            }
            legacy.reads.forEach { r ->
                toolMatches.add(AgentToolCall("read_file", r))
            }
            legacy.shells.forEach { s ->
                toolMatches.add(AgentToolCall("run_shell", s))
            }
        }

        val hasDone = Regex("""^\s*\[DONE\]\s*$""", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))
            .containsMatchIn(normalized) || normalized.contains("[DONE]", ignoreCase = true)

        val askUserMatch = Regex("""\[ASK_USER\]\s*([\s\S]*?)(?=\n\[TOOL\]|\n\[DONE\]|$)""", RegexOption.IGNORE_CASE)
            .find(normalized)
        val askUserQuestion = askUserMatch?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

        return ParsedOpenInterpreterOutput(
            tools = toolMatches,
            hasDone = hasDone,
            askUserQuestion = askUserQuestion
        )
    }

    private fun stripToolDirectivesForSummary(aiText: String): String {
        val normalized = aiText.replace("\r\n", "\n")
        val withoutPlans = Regex("""\[PLAN\][\s\S]*?(?:\[PLAN_END\]|(?=\n\[TOOL\]|\n\[DONE\]|\n\[ASK_USER\]|$))""", RegexOption.IGNORE_CASE)
            .replace(normalized, "")
        val withoutExtends = Regex("""\[EXTEND\s*\+?\s*\d+\]""", RegexOption.IGNORE_CASE)
            .replace(withoutPlans, "")
        val withoutTools = Regex("""\[TOOL\]\s*\w+\s*[\s\S]*?(?=\n\[TOOL\]|\n\[DONE\]|\n\[ASK_USER\]|$)""")
            .replace(withoutExtends, "")
        return withoutTools
            .replace("[DONE]", "", ignoreCase = true)
            .replace("[ASK_USER]", "", ignoreCase = true)
            .trim()
    }

    private data class AgentFileWrite(
        val path: String,
        val content: String
    )

    private data class ParsedAgentDirectives(
        val writes: List<AgentFileWrite>,
        val reads: List<String>,
        val shells: List<String>,
        val hasDone: Boolean,
        val askUserQuestion: String?
    )

    private fun parseLegacyAgentDirectives(aiText: String): ParsedAgentDirectives {
        val writes = mutableListOf<AgentFileWrite>()
        val reads = mutableListOf<String>()
        val shells = mutableListOf<String>()
        var hasDone = false
        var askUserQuestion: String? = null

        val lines = aiText.lines()
        var idx = 0
        fun isDirectiveLine(line: String): Boolean {
            val t = line.trim()
            return t.startsWith("[SHELL]", ignoreCase = true) ||
                t.startsWith("[WRITE_FILE]", ignoreCase = true) ||
                t.startsWith("[READ_FILE]", ignoreCase = true) ||
                t.startsWith("[DONE]", ignoreCase = true) ||
                t.startsWith("[ASK_USER]", ignoreCase = true) ||
                t.startsWith("<tool_call", ignoreCase = true)
        }

        while (idx < lines.size) {
            val trimmed = lines[idx].trim()
            when {
                trimmed.startsWith("[WRITE_FILE]", ignoreCase = true) -> {
                    val path = trimmed.substringAfter("]").trim().removeSurrounding("`").trim()
                    idx++
                    val contentLines = mutableListOf<String>()
                    while (idx < lines.size && !isDirectiveLine(lines[idx])) {
                        contentLines.add(lines[idx])
                        idx++
                    }
                    val cleanedContent = stripOptionalMarkdownFence(contentLines.joinToString("\n"))
                    if (path.isNotEmpty()) {
                        writes.add(AgentFileWrite(path = path, content = cleanedContent))
                    }
                }
                trimmed.startsWith("[READ_FILE]", ignoreCase = true) -> {
                    val path = trimmed.substringAfter("]").trim().removeSurrounding("`").trim()
                    if (path.isNotEmpty()) {
                        reads.add(path)
                    }
                    idx++
                }
                trimmed.startsWith("[SHELL]", ignoreCase = true) -> {
                    val sameLineCmd = trimmed.substringAfter("]").trim().removeSurrounding("`").trim()
                    if (sameLineCmd.isNotEmpty()) {
                        shells.add(sameLineCmd)
                        idx++
                    } else {
                        idx++
                        val multiShellLines = mutableListOf<String>()
                        while (idx < lines.size && !isDirectiveLine(lines[idx])) {
                            multiShellLines.add(lines[idx])
                            idx++
                        }
                        val block = stripOptionalMarkdownFence(multiShellLines.joinToString("\n")).trim()
                        if (block.isNotEmpty()) {
                            shells.add(block)
                        }
                    }
                }
                trimmed.startsWith("[DONE]", ignoreCase = true) -> {
                    hasDone = true
                    idx++
                }
                trimmed.startsWith("[ASK_USER]", ignoreCase = true) -> {
                    val inlineQ = trimmed.substringAfter("]").trim()
                    idx++
                    val extraLines = mutableListOf<String>()
                    while (idx < lines.size && !isDirectiveLine(lines[idx])) {
                        if (lines[idx].isNotBlank()) {
                            extraLines.add(lines[idx].trim())
                        }
                        idx++
                    }
                    val fullQ = listOf(inlineQ).plus(extraLines).filter { it.isNotBlank() }.joinToString("\n")
                    askUserQuestion = fullQ.ifBlank { "Butuh klarifikasi dari Anda untuk melanjutkan tugas." }
                }
                else -> idx++
            }
        }

        return ParsedAgentDirectives(
            writes = writes,
            reads = reads,
            shells = shells,
            hasDone = hasDone,
            askUserQuestion = askUserQuestion
        )
    }

    private fun stripOptionalMarkdownFence(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return raw.trimEnd()
        val lines = trimmed.lines()
        if (lines.size >= 2 && lines.first().trimStart().startsWith("```") && lines.last().trim() == "```") {
            return lines.subList(1, lines.size - 1).joinToString("\n")
        }
        return trimmed
    }

    private fun truncateAgentObservation(text: String, maxChars: Int): String {
        val clean = text.trim()
        return if (clean.length <= maxChars) {
            clean
        } else {
            clean.take(maxChars) + "\n... [output dipotong, total ${clean.length} karakter]"
        }
    }

    private data class AttachmentLoadResult(
        val name: String,
        val content: String,
        val zipPath: String?,
        val sizeBytes: Long?,
        val isZip: Boolean
    )

    override fun onCleared() {
        super.onCleared()
        ttsManager?.shutdown()
    }
}

package com.example.ai

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

data class UiState(
    val isModelLoaded: Boolean = false,
    val isLoading: Boolean = false,
    val isGenerating: Boolean = false,
    val output: String = "",
    val error: String? = null,
    val statusText: String = "Model belum dimuat",
    val isEmbeddingLoaded: Boolean = false,
    val isIndexing: Boolean = false,
    val isVisionLoaded: Boolean = false,
    val mmprojPath: String? = null,
    val isModelBLoaded: Boolean = false,
    val modelBPath: String? = null,
    val ruleBasedPath: String? = null,
    val isRuleBasedLoaded: Boolean = false
)

class LlamaViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        const val EMBEDDING_MODEL_FILENAME = "embedding_model.gguf"
        private const val BUFFER_SIZE = 1024 * 1024 // 1 MB
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    @Volatile
    private var modelHandle: Long = 0L

    @Volatile
    private var embeddingHandle: Long = 0L

    @Volatile
    private var visionHandle: Long = 0L

    @Volatile
    private var modelBHandle: Long = 0L

    private val webGenerateMutex = Mutex()

    init {
        val context = getApplication<Application>()
        VectorStore.init(context)
        val initialStatus = if (ModelRepository.isModelReady(context)) {
            "Model siap. Memuat AI di latar belakang..."
        } else {
            "Model belum diimpor. Pilih file .gguf dulu."
        }
        _uiState.update {
            it.copy(
                statusText = initialStatus,
                isEmbeddingLoaded = embeddingHandle != 0L || ModelHandleHolder.embeddingHandle != 0L,
                isVisionLoaded = visionHandle != 0L || ModelHandleHolder.visionHandle != 0L,
                mmprojPath = ModelRepository.getMmprojFile(context)?.absolutePath,
                isModelBLoaded = modelBHandle != 0L || ModelHandleHolder.modelBHandle != 0L,
                modelBPath = ModelRepository.getModelBFile(context)?.absolutePath,
                isRuleBasedLoaded = RuleBasedRepository.isRuleBasedLoaded,
                ruleBasedPath = RuleBasedAiHelper.getInternalFile(context)?.absolutePath
            )
        }
        // Auto-Load model di thread latar belakang (Dispatchers.IO) tanpa menghalangi UI render
        if (ModelRepository.isModelReady(context)) {
            viewModelScope.launch(Dispatchers.IO) {
                loadModel()
            }
        }
    }

    fun getModelHandle(): Long = modelHandle

    fun getEmbeddingHandle(): Long = embeddingHandle

    fun getVisionHandle(): Long = visionHandle

    fun getModelBHandle(): Long = modelBHandle

    fun syncHandlesFromHolder() {
        val holderA = ModelHandleHolder.handle
        val holderB = ModelHandleHolder.modelBHandle
        modelHandle = holderA
        modelBHandle = holderB
        val context = getApplication<Application>()
        _uiState.update {
            it.copy(
                isModelLoaded = holderA != 0L,
                isModelBLoaded = holderB != 0L,
                modelBPath = ModelRepository.getModelBFile(context)?.absolutePath ?: it.modelBPath
            )
        }
    }

    fun isEmbeddingFileReady(): Boolean {
        val file = File(getApplication<Application>().filesDir, EMBEDDING_MODEL_FILENAME)
        return file.exists() && file.length() > 0L
    }

    fun importModel(uri: Uri) {
        _uiState.update {
            it.copy(
                isLoading = true,
                error = null,
                statusText = "Mengimpor model..."
            )
        }
        viewModelScope.launch {
            try {
                ModelRepository.importModelFromUri(getApplication(), uri)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = null,
                        statusText = "Model siap. Tekan Load Model."
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = t.message ?: "Gagal mengimpor model."
                    )
                }
            }
        }
    }

    fun importMmproj(uri: Uri) {
        _uiState.update {
            it.copy(
                isLoading = true,
                error = null,
                statusText = "Mengimpor file mmproj..."
            )
        }
        viewModelScope.launch {
            try {
                if (visionHandle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                    val oldHandle = visionHandle
                    visionHandle = 0L
                    ModelHandleHolder.visionHandle = 0L
                    withContext(Dispatchers.IO) {
                        try {
                            LlamaNativeBridge.nativeFreeVision(oldHandle)
                        } catch (_: Throwable) {
                        }
                    }
                }
                val mmprojFile = ModelRepository.importMmprojFromUri(getApplication(), uri)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isVisionLoaded = false,
                        error = null,
                        mmprojPath = mmprojFile.absolutePath,
                        statusText = "File mmproj siap. Tekan Load Vision Model."
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = t.message ?: "Gagal mengimpor file mmproj."
                    )
                }
            }
        }
    }

    fun importModelB(uri: Uri) {
        _uiState.update {
            it.copy(
                isLoading = true,
                error = null,
                statusText = "Mengimpor Model B..."
            )
        }
        viewModelScope.launch {
            try {
                val oldHandle = if (modelBHandle != 0L) modelBHandle else ModelHandleHolder.modelBHandle
                if (oldHandle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                    modelBHandle = 0L
                    ModelHandleHolder.modelBHandle = 0L
                    withContext(Dispatchers.IO) {
                        try {
                            LlamaNativeBridge.nativeFreeModel(oldHandle)
                        } catch (_: Throwable) {
                        }
                    }
                }
                val fileB = ModelRepository.importModelBFromUri(getApplication(), uri)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isModelBLoaded = false,
                        modelBPath = fileB.absolutePath,
                        error = null,
                        statusText = "Model B siap untuk Dual Model Debate (${fileB.length() / (1024 * 1024)} MB)."
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = t.message ?: "Gagal mengimpor Model B."
                    )
                }
            }
        }
    }

    fun loadModelB(modelPath: String) {
        val current = _uiState.value
        if (current.isLoading || current.isModelBLoaded) return

        val modelFile = File(modelPath)
        if (!modelFile.exists() || modelFile.length() == 0L) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isModelBLoaded = false,
                    error = "File Model B (.gguf) belum tersedia.",
                    statusText = "Model B belum dipilih"
                )
            }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val settings = SettingsRepository.load(getApplication())
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    statusText = "Menginisialisasi Model B (${settings.nThreads} threads, ctx ${settings.nCtx})..."
                )
            }

            try {
                val oldHandle = if (modelBHandle != 0L) modelBHandle else ModelHandleHolder.modelBHandle
                if (oldHandle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                    try {
                        LlamaNativeBridge.nativeFreeModel(oldHandle)
                    } catch (_: Throwable) {
                    }
                    modelBHandle = 0L
                    ModelHandleHolder.modelBHandle = 0L
                }

                val handle = withContext(Dispatchers.IO) {
                    if (!LlamaNativeBridge.isNativeLibLoaded) {
                        throw UnsatisfiedLinkError(
                            LlamaNativeBridge.nativeLoadError
                                ?: "Native library (.so) untuk ABI perangkat ini belum tersedia di jniLibs."
                        )
                    }
                    LlamaNativeBridge.nativeInitModel(
                        modelFile.absolutePath,
                        settings.nThreads,
                        settings.nCtx
                    )
                }

                if (handle == 0L) {
                    modelBHandle = 0L
                    ModelHandleHolder.modelBHandle = 0L
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isModelBLoaded = false,
                            error = "Gagal load Model B. Coba kurangi Context Size (${settings.nCtx}) atau free Model A terlebih dahulu.",
                            statusText = "Gagal load Model B"
                        )
                    }
                    return@launch
                }

                modelBHandle = handle
                ModelHandleHolder.modelBHandle = handle
                val sizeMb = modelFile.length() / (1024 * 1024)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isModelBLoaded = true,
                        modelBPath = modelFile.absolutePath,
                        error = null,
                        statusText = "Model B siap (Handle: 0x${handle.toString(16)} • ${sizeMb} MB)"
                    )
                }
            } catch (t: Throwable) {
                modelBHandle = 0L
                ModelHandleHolder.modelBHandle = 0L
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isModelBLoaded = false,
                        error = "Error saat load Model B: ${t.message}",
                        statusText = "Gagal load Model B"
                    )
                }
            }
        }
    }

    fun freeModelB() {
        val handle = if (modelBHandle != 0L) modelBHandle else ModelHandleHolder.modelBHandle
        modelBHandle = 0L
        ModelHandleHolder.modelBHandle = 0L

        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (handle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                        LlamaNativeBridge.nativeFreeModel(handle)
                    }
                }
            } catch (_: Throwable) {
            }
            _uiState.update {
                it.copy(
                    isModelBLoaded = false,
                    statusText = "Model B dibebaskan dari memori"
                )
            }
        }
    }

    fun loadRuleBased(uri: Uri) {
        _uiState.update {
            it.copy(
                isLoading = true,
                error = null,
                statusText = "Memuat file Rule-Based AI..."
            )
        }
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val file = withContext(Dispatchers.IO) {
                    RuleBasedAiHelper.saveToInternal(context, uri)
                }
                val loaded = withContext(Dispatchers.IO) {
                    RuleBasedRepository.load(context, file)
                }
                if (loaded) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRuleBasedLoaded = true,
                            ruleBasedPath = file.absolutePath,
                            error = null,
                            statusText = "Rule-Based AI siap (${RuleBasedRepository.entries.size} Q&A)"
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRuleBasedLoaded = false,
                            ruleBasedPath = file.absolutePath,
                            error = "File bukan format teks Rule-Based yang valid atau belum ada pasangan Q: ... A: ...",
                            statusText = "Rule-Based: Belum dimuat"
                        )
                    }
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRuleBasedLoaded = false,
                        error = "Gagal memuat Rule-Based AI: ${t.message}"
                    )
                }
            }
        }
    }

    fun loadRuleBasedFromInternal() {
        val context = getApplication<Application>()
        val file = RuleBasedAiHelper.getInternalFile(context)
        if (file == null) {
            _uiState.update {
                it.copy(
                    isRuleBasedLoaded = false,
                    error = "Pilih file Rule-Based (.gguf) terlebih dahulu."
                )
            }
            return
        }
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                RuleBasedRepository.load(context, file)
            }
            if (loaded) {
                _uiState.update {
                    it.copy(
                        isRuleBasedLoaded = true,
                        ruleBasedPath = file.absolutePath,
                        error = null,
                        statusText = "Rule-Based AI siap (${RuleBasedRepository.entries.size} Q&A)"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isRuleBasedLoaded = false,
                        error = "File Rule-Based tidak valid atau tidak berisi pasangan Q: ... A: ..."
                    )
                }
            }
        }
    }

    fun freeRuleBased() {
        RuleBasedRepository.free()
        _uiState.update {
            it.copy(
                isRuleBasedLoaded = false,
                statusText = "Rule-Based AI dibebaskan dari memori"
            )
        }
    }

    fun loadModel() {
        val current = _uiState.value
        if (current.isLoading || current.isModelLoaded) return

        val modelFile = ModelRepository.getModelFile(getApplication())
        if (modelFile == null) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isModelLoaded = false,
                    error = "Model belum diimpor. Pilih file .gguf dulu.",
                    statusText = "Model belum diimpor"
                )
            }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val settings = SettingsRepository.load(getApplication())
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    statusText = "Menginisialisasi native model (${settings.nThreads} threads, ctx ${settings.nCtx})..."
                )
            }

            try {
                val handle = withContext(Dispatchers.IO) {
                    if (!LlamaNativeBridge.isNativeLibLoaded) {
                        throw UnsatisfiedLinkError(
                            LlamaNativeBridge.nativeLoadError
                                ?: "Native library (.so) untuk ABI perangkat ini belum tersedia di jniLibs."
                        )
                    }
                    LlamaNativeBridge.nativeInitModel(
                        modelFile.absolutePath,
                        settings.nThreads,
                        settings.nCtx
                    )
                }

                if (handle == 0L) {
                    ModelHandleHolder.handle = 0L
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isModelLoaded = false,
                            error = "Gagal load model. Coba kurangi Context Size (${settings.nCtx}) atau Jumlah Thread (${settings.nThreads}). Kemungkinan RAM tidak cukup.",
                            statusText = "Gagal load model"
                        )
                    }
                    return@launch
                }

                modelHandle = handle
                ModelHandleHolder.handle = handle
                val sizeMb = modelFile.length() / (1024 * 1024)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isModelLoaded = true,
                        error = null,
                        statusText = "Model siap digunakan (Handle: 0x${handle.toString(16)} • ${sizeMb} MB • ${settings.nThreads} Threads • Ctx ${settings.nCtx})"
                    )
                }
            } catch (t: Throwable) {
                ModelHandleHolder.handle = 0L
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isModelLoaded = false,
                        error = "Error saat load model: ${t.message}. Coba kurangi Context Size atau Thread.",
                        statusText = "Gagal load"
                    )
                }
            }
        }
    }

    fun loadEmbeddingModel(uri: Uri? = null) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    statusText = "Menyiapkan Model Embedding..."
                )
            }

            try {
                val context = getApplication<Application>()
                val targetFile = File(context.filesDir, EMBEDDING_MODEL_FILENAME)

                if (uri != null) {
                    withContext(Dispatchers.IO) {
                        val inputStream = context.contentResolver.openInputStream(uri)
                            ?: throw IOException("Tidak bisa membuka file model embedding")
                        inputStream.use { input ->
                            FileOutputStream(targetFile).use { output ->
                                val buffer = ByteArray(BUFFER_SIZE)
                                var bytesRead: Int
                                while (input.read(buffer).also { bytesRead = it } != -1) {
                                    output.write(buffer, 0, bytesRead)
                                }
                                output.flush()
                            }
                        }
                    }
                }

                if (!targetFile.exists() || targetFile.length() == 0L) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isEmbeddingLoaded = false,
                            error = "File embedding_model.gguf belum dipilih. Pilih file .gguf terlebih dahulu.",
                            statusText = "Model Embedding belum dipilih"
                        )
                    }
                    return@launch
                }

                if (embeddingHandle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                    withContext(Dispatchers.Default) {
                        try {
                            LlamaNativeBridge.nativeFreeModel(embeddingHandle)
                        } catch (_: Throwable) {
                        }
                    }
                    embeddingHandle = 0L
                    ModelHandleHolder.embeddingHandle = 0L
                }

                val handle = withContext(Dispatchers.Default) {
                    if (!LlamaNativeBridge.isNativeLibLoaded) {
                        throw UnsatisfiedLinkError(
                            LlamaNativeBridge.nativeLoadError
                                ?: "Native library (.so) belum tersedia di jniLibs."
                        )
                    }
                    LlamaNativeBridge.nativeInitModel(targetFile.absolutePath, 2, 512)
                }

                if (handle == 0L) {
                    embeddingHandle = 0L
                    ModelHandleHolder.embeddingHandle = 0L
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isEmbeddingLoaded = false,
                            error = "Gagal load model embedding (handle = 0). Kemungkinan RAM tidak cukup.",
                            statusText = "Gagal load model embedding"
                        )
                    }
                    return@launch
                }

                embeddingHandle = handle
                ModelHandleHolder.embeddingHandle = handle
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isEmbeddingLoaded = true,
                        error = null,
                        statusText = "Model Embedding siap (Handle: 0x${handle.toString(16)})"
                    )
                }
            } catch (t: Throwable) {
                embeddingHandle = 0L
                ModelHandleHolder.embeddingHandle = 0L
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isEmbeddingLoaded = false,
                        error = "Gagal load model embedding: ${t.message}",
                        statusText = "Error load embedding"
                    )
                }
            }
        }
    }

    fun freeEmbeddingModel() {
        val handle = embeddingHandle
        embeddingHandle = 0L
        ModelHandleHolder.embeddingHandle = 0L

        viewModelScope.launch {
            try {
                withContext(Dispatchers.Default) {
                    if (handle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                        LlamaNativeBridge.nativeFreeModel(handle)
                    }
                }
            } catch (_: Throwable) {
            }
            _uiState.update {
                it.copy(
                    isEmbeddingLoaded = false,
                    statusText = "Model Embedding dibebaskan dari memori"
                )
            }
        }
    }

    fun loadVisionModel(modelPath: String, mmprojPath: String) {
        val current = _uiState.value
        if (current.isLoading || current.isVisionLoaded) return

        val modelFile = File(modelPath)
        val mmprojFile = File(mmprojPath)
        if (!modelFile.exists() || modelFile.length() == 0L) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isVisionLoaded = false,
                    error = "File model utama (.gguf) belum tersedia.",
                    statusText = "Model utama belum dipilih"
                )
            }
            return
        }
        if (!mmprojFile.exists() || mmprojFile.length() == 0L) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isVisionLoaded = false,
                    error = "File mmproj (.gguf) belum tersedia.",
                    statusText = "File mmproj belum dipilih"
                )
            }
            return
        }

        viewModelScope.launch {
            val settings = SettingsRepository.load(getApplication())
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    statusText = "Memuat model Vision (VLM)..."
                )
            }

            try {
                if (visionHandle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                    withContext(Dispatchers.IO) {
                        try {
                            LlamaNativeBridge.nativeFreeVision(visionHandle)
                        } catch (_: Throwable) {
                        }
                    }
                    visionHandle = 0L
                    ModelHandleHolder.visionHandle = 0L
                }

                val handle = withContext(Dispatchers.IO) {
                    if (!LlamaNativeBridge.isNativeLibLoaded) {
                        throw UnsatisfiedLinkError(
                            LlamaNativeBridge.nativeLoadError
                                ?: "Native library (.so) belum tersedia di jniLibs."
                        )
                    }
                    LlamaNativeBridge.nativeInitVision(
                        modelPath = modelPath,
                        mmprojPath = mmprojPath,
                        nThreads = settings.nThreads,
                        nCtx = settings.nCtx
                    )
                }

                if (handle == 0L) {
                    visionHandle = 0L
                    ModelHandleHolder.visionHandle = 0L
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isVisionLoaded = false,
                            error = "Gagal memuat Vision Model (handle = 0). Cek file model & mmproj.",
                            statusText = "Gagal load Vision Model"
                        )
                    }
                    return@launch
                }

                visionHandle = handle
                ModelHandleHolder.visionHandle = handle
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isVisionLoaded = true,
                        mmprojPath = mmprojPath,
                        error = null,
                        statusText = "Vision Model Siap (Handle: 0x${handle.toString(16)})"
                    )
                }
            } catch (t: Throwable) {
                visionHandle = 0L
                ModelHandleHolder.visionHandle = 0L
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isVisionLoaded = false,
                        error = "Gagal memuat Vision Model: ${t.message}",
                        statusText = "Error load Vision"
                    )
                }
            }
        }
    }

    fun freeVisionModel() {
        val handle = visionHandle
        visionHandle = 0L
        ModelHandleHolder.visionHandle = 0L

        viewModelScope.launch {
            try {
                withContext(Dispatchers.Default) {
                    if (handle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                        LlamaNativeBridge.nativeFreeVision(handle)
                    }
                }
            } catch (_: Throwable) {
            }
            _uiState.update {
                it.copy(
                    isVisionLoaded = false,
                    statusText = "Vision Model dibebaskan dari memori"
                )
            }
        }
    }

    fun startIndexingFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val embHandle = if (embeddingHandle != 0L) embeddingHandle else ModelHandleHolder.embeddingHandle
        if (embHandle == 0L) {
            _uiState.update {
                it.copy(error = "Model Embedding belum dimuat. Load Model Embedding terlebih dahulu.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isIndexing = true, error = null) }
            IndexingManager.indexFiles(
                context = getApplication(),
                embeddingHandle = embHandle,
                files = uris,
                onProgress = { progressState ->
                    _uiState.update {
                        it.copy(
                            isIndexing = progressState.isIndexing,
                            error = progressState.error
                        )
                    }
                }
            )
            _uiState.update { it.copy(isIndexing = false) }
        }
    }

    fun generate(prompt: String) {
        val trimmedPrompt = prompt.trim()
        val current = _uiState.value
        if (!current.isModelLoaded || current.isGenerating || trimmedPrompt.isEmpty()) return

        val handle = modelHandle
        if (handle == 0L) {
            _uiState.update {
                it.copy(
                    isModelLoaded = false,
                    error = "Handle model tidak valid (0L). Silakan muat ulang model.",
                    statusText = "Model belum dimuat"
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGenerating = true,
                    error = null,
                    statusText = "Sedang menghasilkan respons..."
                )
            }

            val startTime = System.currentTimeMillis()
            try {
                val settings = SettingsRepository.load(getApplication())
                val formatted = ChatTemplate.applyChatML(
                    settings.chatmlTemplate,
                    settings.systemPrompt,
                    prompt
                )
                val result = withContext(Dispatchers.Default) {
                    LlamaNativeBridge.nativeGenerate(
                        handle = handle,
                        prompt = formatted,
                        maxTokens = settings.maxTokens,
                        temperature = settings.temperature,
                        topK = settings.topK
                    )
                }
                val elapsedSec = (System.currentTimeMillis() - startTime) / 1000.0
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        output = result,
                        error = null,
                        statusText = String.format("Generate selesai dalam %.2f detik", elapsedSec)
                    )
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        error = t.localizedMessage ?: t.message ?: "Gagal menjalankan nativeGenerate.",
                        statusText = "Error saat generate teks"
                    )
                }
            }
        }
    }

    suspend fun generateForWeb(prompt: String): String {
        val trimmedPrompt = prompt.trim()
        if (trimmedPrompt.isEmpty()) {
            return "Pesan tidak boleh kosong."
        }
        val activeHandle = if (modelHandle != 0L) modelHandle else ModelHandleHolder.handle
        if (activeHandle == 0L) {
            throw IllegalStateException("Model GGUF belum dimuat. Silakan Load Model di aplikasi terlebih dahulu.")
        }
        if (!LlamaNativeBridge.isNativeLibLoaded) {
            throw IllegalStateException(
                LlamaNativeBridge.nativeLoadError ?: "Native library (.so) belum tersedia."
            )
        }

        return webGenerateMutex.withLock {
            withContext(Dispatchers.IO) {
                val settings = SettingsRepository.load(getApplication())
                val formattedPrompt = ChatTemplate.applyChatML(
                    template = settings.chatmlTemplate,
                    systemPrompt = settings.systemPrompt,
                    userPrompt = trimmedPrompt
                )

                val sb = StringBuilder()
                var streamError: Throwable? = null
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
                        streamError = error
                    }
                }

                try {
                    LlamaNativeBridge.nativeGenerateStreaming(
                        handle = activeHandle,
                        prompt = formattedPrompt,
                        maxTokens = settings.maxTokens,
                        temperature = settings.temperature,
                        topK = settings.topK,
                        callback = callback
                    )
                } catch (_: UnsatisfiedLinkError) {
                    return@withContext LlamaNativeBridge.nativeGenerate(
                        handle = activeHandle,
                        prompt = formattedPrompt,
                        maxTokens = settings.maxTokens,
                        temperature = settings.temperature,
                        topK = settings.topK
                    ).trim()
                } catch (t: Throwable) {
                    streamError = t
                }

                if (streamError != null && sb.isEmpty()) {
                    return@withContext LlamaNativeBridge.nativeGenerate(
                        handle = activeHandle,
                        prompt = formattedPrompt,
                        maxTokens = settings.maxTokens,
                        temperature = settings.temperature,
                        topK = settings.topK
                    ).trim()
                }

                sb.toString().trim()
            }
        }
    }

    fun freeModel() {
        val handle = modelHandle
        if (handle == 0L && !_uiState.value.isModelLoaded) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    statusText = "Membebaskan memori model..."
                )
            }
            try {
                withContext(Dispatchers.Default) {
                    if (handle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                        LlamaNativeBridge.nativeFreeModel(handle)
                    }
                }
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = t.localizedMessage ?: t.message ?: "Gagal membebaskan model."
                    )
                }
                return@launch
            } finally {
                modelHandle = 0L
                ModelHandleHolder.handle = 0L
            }

            _uiState.update {
                it.copy(
                    isModelLoaded = false,
                    isLoading = false,
                    isGenerating = false,
                    statusText = "Model dibebaskan dari memori"
                )
            }
        }
    }

    fun clearModel() {
        val handle = modelHandle
        modelHandle = 0L
        ModelHandleHolder.handle = 0L

        viewModelScope.launch {
            if (handle != 0L || _uiState.value.isModelLoaded) {
                try {
                    withContext(Dispatchers.Default) {
                        if (handle != 0L && LlamaNativeBridge.isNativeLibLoaded) {
                            LlamaNativeBridge.nativeFreeModel(handle)
                        }
                    }
                } catch (_: Throwable) {
                }
            }

            withContext(Dispatchers.Default) {
                ModelRepository.clearModel(getApplication())
            }

            _uiState.update {
                it.copy(
                    isLoading = false,
                    isModelLoaded = false,
                    isGenerating = false,
                    error = null,
                    statusText = "Model dihapus"
                )
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    override fun onCleared() {
        val chatH = modelHandle
        val embH = embeddingHandle
        val visH = visionHandle
        val modBH = modelBHandle
        modelHandle = 0L
        embeddingHandle = 0L
        visionHandle = 0L
        modelBHandle = 0L
        ModelHandleHolder.handle = 0L
        ModelHandleHolder.embeddingHandle = 0L
        ModelHandleHolder.visionHandle = 0L
        ModelHandleHolder.modelBHandle = 0L
        if ((chatH != 0L || embH != 0L || visH != 0L || modBH != 0L) && LlamaNativeBridge.isNativeLibLoaded) {
            Thread {
                try {
                    if (chatH != 0L) LlamaNativeBridge.nativeFreeModel(chatH)
                } catch (_: Throwable) {
                }
                try {
                    if (embH != 0L) LlamaNativeBridge.nativeFreeModel(embH)
                } catch (_: Throwable) {
                }
                try {
                    if (visH != 0L) LlamaNativeBridge.nativeFreeVision(visH)
                } catch (_: Throwable) {
                }
                try {
                    if (modBH != 0L) LlamaNativeBridge.nativeFreeModel(modBH)
                } catch (_: Throwable) {
                }
            }.start()
        }
        super.onCleared()
    }
}

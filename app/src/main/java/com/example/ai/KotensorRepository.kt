package com.example.ai

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import com.example.ai.supramini.SupraMiniModel
import io.kotensor.core.Tokenizer
import io.kotensor.core.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File

enum class KotensorStage {
    IDLE,
    TOKENIZER_READY,
    PRETRAIN_READY,
    FINETUNE_READY,
    TRAINING,
    TRAINED,
    MODEL_LOADED
}

data class KotensorUiState(
    val stage: KotensorStage = KotensorStage.IDLE,
    val isTokenizerReady: Boolean = false,
    val isTrainingTokenizer: Boolean = false,
    val bpeVocabSize: Int = 1000,
    val trainedBpeVocabCount: Int = 0,
    val isRawFileSelected: Boolean = false,
    val isChatFileSelected: Boolean = false,
    val isPretrainDataReady: Boolean = false,
    val isFinetuneDataReady: Boolean = false,
    val isTraining: Boolean = false,
    val isTrained: Boolean = false,
    val isModelLoaded: Boolean = false,
    val isBaseModelLoaded: Boolean = false,
    val isPretrainedModelAvailable: Boolean = false,
    val isBusy: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "Idle",
    val trainingProgressText: String? = null,
    val rawDatasetName: String? = null,
    val rawDatasetSizeBytes: Long = 0L,
    val chatDatasetName: String? = null,
    val chatDatasetSizeBytes: Long = 0L,
    val pretrainLines: Int = 0,
    val finetuneLines: Int = 0,
    val embedSize: Int = 128,
    val numLayers: Int = 4,
    val batchSize: Int = 4,
    val architecture: KotensorArchitecture = KotensorArchitecture.KOTENSOR_DEFAULT,
    val trainedModelPath: String? = null,
    val loadedModelLabel: String? = null,
    val loadedBaseModelLabel: String? = null,
    val error: String? = null
)

object KotensorRepository {
    private val _state = MutableStateFlow(KotensorUiState())
    val state: StateFlow<KotensorUiState> = _state.asStateFlow()

    private val EPOCH_REGEX = Regex("""Epoch\s+(\d+)\s*/\s*(\d+)""")

    @Volatile
    var loadedModel: Transformer? = null
        private set

    @Volatile
    var loadedSupraModel: SupraMiniModel? = null
        private set

    @Volatile
    var loadedTokenizer: Tokenizer? = null
        private set

    @Volatile
    var loadedBaseModel: Transformer? = null
        private set

    @Volatile
    var loadedBaseSupraModel: SupraMiniModel? = null
        private set

    @Volatile
    var loadedBaseTokenizer: Tokenizer? = null
        private set

    val isTokenizerReady: Boolean
        get() = _state.value.isTokenizerReady

    val isPretrainDataReady: Boolean
        get() = _state.value.isPretrainDataReady

    val isFinetuneDataReady: Boolean
        get() = _state.value.isFinetuneDataReady

    val isTraining: Boolean
        get() = _state.value.isTraining

    val isModelLoaded: Boolean
        get() = _state.value.isModelLoaded &&
            (loadedModel != null || loadedSupraModel != null) &&
            loadedTokenizer != null

    val isBaseModelLoaded: Boolean
        get() = _state.value.isBaseModelLoaded &&
            (loadedBaseModel != null || loadedBaseSupraModel != null) &&
            loadedBaseTokenizer != null

    fun setBpeVocabSize(value: Int) {
        val clamped = value.coerceIn(200, 4000)
        _state.update { it.copy(bpeVocabSize = clamped) }
    }

    fun setArchitecture(arch: KotensorArchitecture) {
        _state.update {
            it.copy(
                architecture = arch,
                embedSize = it.embedSize.coerceIn(32, 512)
            )
        }
    }

    fun setEmbedSize(value: Int) {
        val clamped = value.coerceIn(32, 512)
        _state.update { it.copy(embedSize = clamped) }
    }

    fun setNumLayers(value: Int) {
        val clamped = value.coerceIn(1, 12)
        _state.update { it.copy(numLayers = clamped) }
    }

    fun setBatchSize(value: Int) {
        val clamped = value.coerceIn(1, 32)
        _state.update { it.copy(batchSize = clamped) }
    }

    fun syncFromDisk(context: Context) {
        if (_state.value.isTraining || _state.value.isTrainingTokenizer) return

        val rawTxt = KotensorHelper.getRawDatasetFile(context)
        val pretrainTxt = KotensorHelper.getPretrainDataFile(context)
        val rawChatJson = KotensorHelper.getRawChatDatasetFile(context)
        val finetuneTxt = KotensorHelper.getFinetuneDataFile(context)
        val trainedBin = KotensorHelper.getFineTunedModelFile(context)
        val pretrainedBin = KotensorHelper.getPretrainedModelFile(context)
        val bpeTokenizer = BpeTrainer.loadBpeTokenizer(context)

        val modelReady = (loadedModel != null || loadedSupraModel != null) && loadedTokenizer != null
        val baseModelReady = (loadedBaseModel != null || loadedBaseSupraModel != null) && loadedBaseTokenizer != null
        val hasPretrainedBin = pretrainedBin.exists() && pretrainedBin.length() > 0L
        val hasTokenizer = bpeTokenizer != null
        val hasRawTxt = rawTxt.exists() && rawTxt.length() > 0L
        val hasPretrain = pretrainTxt.exists() && pretrainTxt.length() > 0L
        val hasRawChat = rawChatJson.exists() && rawChatJson.length() > 0L
        val hasFinetune = finetuneTxt.exists() && finetuneTxt.length() > 0L
        val hasTrained = (trainedBin.exists() && trainedBin.length() > 0L) || hasPretrainedBin

        val activeModelFile = when {
            trainedBin.exists() && trainedBin.length() > 0L -> trainedBin
            hasPretrainedBin -> pretrainedBin
            else -> null
        }

        val stage = when {
            modelReady -> KotensorStage.MODEL_LOADED
            hasTrained -> KotensorStage.TRAINED
            hasFinetune -> KotensorStage.FINETUNE_READY
            hasPretrain -> KotensorStage.PRETRAIN_READY
            hasTokenizer -> KotensorStage.TOKENIZER_READY
            else -> KotensorStage.IDLE
        }

        _state.update {
            it.copy(
                stage = stage,
                isTokenizerReady = hasTokenizer,
                trainedBpeVocabCount = bpeTokenizer?.vocabularySize ?: 0,
                isRawFileSelected = hasRawTxt,
                isChatFileSelected = hasRawChat,
                isPretrainDataReady = hasPretrain,
                isFinetuneDataReady = hasFinetune,
                isTrained = hasTrained,
                isModelLoaded = modelReady,
                isBaseModelLoaded = baseModelReady,
                isPretrainedModelAvailable = hasPretrainedBin,
                statusText = stageToLabel(stage),
                rawDatasetName = it.rawDatasetName ?: if (hasRawTxt) rawTxt.name else null,
                rawDatasetSizeBytes = if (hasRawTxt) rawTxt.length() else 0L,
                chatDatasetName = it.chatDatasetName ?: if (hasRawChat) rawChatJson.name else null,
                chatDatasetSizeBytes = if (hasRawChat) rawChatJson.length() else 0L,
                pretrainLines = if (hasPretrain) pretrainTxt.readLines().size else 0,
                finetuneLines = if (hasFinetune) finetuneTxt.readLines().size else 0,
                trainedModelPath = activeModelFile?.absolutePath
            )
        }
    }

    suspend fun trainTokenizer(
        context: Context,
        vocabSize: Int = _state.value.bpeVocabSize
    ): Boolean {
        if (_state.value.isTraining || _state.value.isTrainingTokenizer) return false
        val safeVocabSize = vocabSize.coerceIn(200, 4000)

        _state.update {
            it.copy(
                isTrainingTokenizer = true,
                isBusy = true,
                progress = 0.35f,
                bpeVocabSize = safeVocabSize,
                statusText = "Melatih Tokenizer BPE...",
                error = null
            )
        }

        return try {
            val trained = KotensorHelper.trainTokenizer(context, safeVocabSize)
            _state.update {
                val nextStage = when {
                    it.isModelLoaded -> KotensorStage.MODEL_LOADED
                    it.isTrained -> KotensorStage.TRAINED
                    it.isFinetuneDataReady -> KotensorStage.FINETUNE_READY
                    it.isPretrainDataReady -> KotensorStage.PRETRAIN_READY
                    else -> KotensorStage.TOKENIZER_READY
                }
                it.copy(
                    stage = nextStage,
                    isTokenizerReady = true,
                    isTrainingTokenizer = false,
                    isBusy = false,
                    progress = 1f,
                    trainedBpeVocabCount = trained.vocabularySize,
                    statusText = "Tokenizer BPE Siap (${trained.vocabularySize} token)",
                    error = null
                )
            }
            true
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    isTrainingTokenizer = false,
                    isBusy = false,
                    progress = 0f,
                    statusText = stageToLabel(it.stage),
                    error = "Gagal melatih Tokenizer BPE: ${t.message}"
                )
            }
            false
        }
    }

    suspend fun loadRawDataset(context: Context, uri: Uri): Boolean {
        _state.update { it.copy(isBusy = true, error = null, progress = 0.25f) }
        return try {
            val info = withContext(Dispatchers.IO) {
                KotensorHelper.saveRawDataset(context, uri)
            }
            _state.update {
                it.copy(
                    isRawFileSelected = true,
                    isPretrainDataReady = false,
                    isBusy = false,
                    progress = 1f,
                    rawDatasetName = info.displayName,
                    rawDatasetSizeBytes = info.sizeBytes,
                    error = null
                )
            }
            true
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    isBusy = false,
                    progress = 0f,
                    error = "Gagal memuat dataset mentah (.txt): ${t.message}"
                )
            }
            false
        }
    }

    suspend fun preprocessRawDataset(context: Context): Boolean {
        _state.update { it.copy(isBusy = true, error = null, progress = 0.35f) }
        return try {
            val ok = withContext(Dispatchers.IO) {
                KotensorHelper.preprocessRawDataset(context)
            }
            if (!ok) {
                _state.update {
                    it.copy(
                        isPretrainDataReady = false,
                        isBusy = false,
                        progress = 0f,
                        error = "Dataset mentah (.txt) kosong atau belum dipilih."
                    )
                }
                return false
            }
            val lines = withContext(Dispatchers.IO) {
                KotensorHelper.getPretrainDataFile(context).readLines().size
            }
            _state.update {
                it.copy(
                    stage = KotensorStage.PRETRAIN_READY,
                    isPretrainDataReady = true,
                    isBusy = false,
                    progress = 1f,
                    statusText = stageToLabel(KotensorStage.PRETRAIN_READY),
                    pretrainLines = lines,
                    error = null
                )
            }
            true
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    isPretrainDataReady = false,
                    isBusy = false,
                    progress = 0f,
                    error = "Gagal memproses dataset pre-training: ${t.message}"
                )
            }
            false
        }
    }

    /**
     * Memulai Pre-training melalui KotensorTrainingService (Foreground Service + WakeLock).
     */
    fun startPretrain(
        context: Context,
        epochs: Int = 3,
        learningRate: Float = 0.002f,
        embedSize: Int = _state.value.embedSize,
        numLayers: Int = _state.value.numLayers,
        batchSize: Int = _state.value.batchSize,
        architecture: KotensorArchitecture = _state.value.architecture
    ): Boolean {
        if (_state.value.isTraining) return false
        val appCtx = context.applicationContext

        if (!_state.value.isTokenizerReady && BpeTrainer.loadBpeTokenizer(appCtx) == null) {
            _state.update {
                it.copy(error = "Tokenizer BPE belum dilatih. Klik 'Latih Tokenizer BPE' terlebih dahulu.")
            }
            return false
        }

        val pretrainFile = KotensorHelper.getPretrainDataFile(appCtx)
        if (!pretrainFile.exists() || pretrainFile.length() == 0L) {
            _state.update {
                it.copy(error = "pretrain_data.txt belum tersedia. Jalankan 'Proses Pre-training' terlebih dahulu.")
            }
            return false
        }

        val safeEpochs = epochs.coerceIn(1, 100)
        val safeLr = learningRate.coerceIn(1e-6f, 0.5f)
        val safeEmbed = embedSize.coerceIn(32, 512)
        val safeLayers = numLayers.coerceIn(1, 12)
        val safeBatch = batchSize.coerceIn(1, 32)

        onServiceTrainingStarted("Pre-training", safeEmbed, safeLayers, safeBatch, architecture)

        val intent = Intent(appCtx, KotensorTrainingService::class.java).apply {
            putExtra(KotensorTrainingService.EXTRA_MODE, KotensorTrainingService.MODE_PRETRAIN)
            putExtra(KotensorTrainingService.EXTRA_EPOCHS, safeEpochs)
            putExtra(KotensorTrainingService.EXTRA_LEARNING_RATE, safeLr)
            putExtra(KotensorTrainingService.EXTRA_EMBED_SIZE, safeEmbed)
            putExtra(KotensorTrainingService.EXTRA_NUM_LAYERS, safeLayers)
            putExtra(KotensorTrainingService.EXTRA_BATCH_SIZE, safeBatch)
            putExtra(KotensorTrainingService.EXTRA_ARCHITECTURE, architecture.id)
        }
        ContextCompat.startForegroundService(appCtx, intent)
        return true
    }

    suspend fun loadChatDataset(context: Context, uri: Uri): Boolean {
        _state.update { it.copy(isBusy = true, error = null, progress = 0.25f) }
        return try {
            val info = withContext(Dispatchers.IO) {
                KotensorHelper.saveChatDataset(context, uri)
            }
            _state.update {
                it.copy(
                    isChatFileSelected = true,
                    isFinetuneDataReady = false,
                    isBusy = false,
                    progress = 1f,
                    chatDatasetName = info.displayName,
                    chatDatasetSizeBytes = info.sizeBytes,
                    error = null
                )
            }
            true
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    isBusy = false,
                    progress = 0f,
                    error = "Gagal memuat dataset ChatML (.json): ${t.message}"
                )
            }
            false
        }
    }

    suspend fun preprocessChatDataset(context: Context): Boolean {
        _state.update { it.copy(isBusy = true, error = null, progress = 0.35f) }
        return try {
            val ok = withContext(Dispatchers.IO) {
                KotensorHelper.preprocessChatDataset(context)
            }
            if (!ok) {
                _state.update {
                    it.copy(
                        isFinetuneDataReady = false,
                        isBusy = false,
                        progress = 0f,
                        error = "Dataset ChatML JSON kosong atau tidak memiliki percakapan 'messages'."
                    )
                }
                return false
            }
            val lines = withContext(Dispatchers.IO) {
                KotensorHelper.getFinetuneDataFile(context).readLines().size
            }
            _state.update {
                it.copy(
                    stage = KotensorStage.FINETUNE_READY,
                    isFinetuneDataReady = true,
                    isBusy = false,
                    progress = 1f,
                    statusText = stageToLabel(KotensorStage.FINETUNE_READY),
                    finetuneLines = lines,
                    error = null
                )
            }
            true
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    isFinetuneDataReady = false,
                    isBusy = false,
                    progress = 0f,
                    error = "Gagal parsing JSON ChatML: ${t.message}"
                )
            }
            false
        }
    }

    /**
     * Memulai Fine-tuning melalui KotensorTrainingService (Foreground Service + WakeLock).
     */
    fun startFinetune(
        context: Context,
        epochs: Int,
        learningRate: Float,
        embedSize: Int = _state.value.embedSize,
        numLayers: Int = _state.value.numLayers,
        batchSize: Int = _state.value.batchSize,
        architecture: KotensorArchitecture = _state.value.architecture
    ): Boolean {
        if (_state.value.isTraining) return false
        val appCtx = context.applicationContext

        if (!_state.value.isTokenizerReady && BpeTrainer.loadBpeTokenizer(appCtx) == null) {
            _state.update {
                it.copy(error = "Tokenizer BPE belum dilatih. Klik 'Latih Tokenizer BPE' terlebih dahulu.")
            }
            return false
        }

        val finetuneFile = KotensorHelper.getFinetuneDataFile(appCtx)
        if (!finetuneFile.exists() || finetuneFile.length() == 0L) {
            _state.update {
                it.copy(error = "finetune_data.txt belum tersedia. Jalankan 'Proses Fine-tuning Dataset' terlebih dahulu.")
            }
            return false
        }

        val safeEpochs = epochs.coerceIn(1, 100)
        val safeLr = learningRate.coerceIn(1e-6f, 0.5f)
        val safeEmbed = embedSize.coerceIn(32, 512)
        val safeLayers = numLayers.coerceIn(1, 12)
        val safeBatch = batchSize.coerceIn(1, 32)

        onServiceTrainingStarted("Fine-tuning", safeEmbed, safeLayers, safeBatch, architecture)

        val intent = Intent(appCtx, KotensorTrainingService::class.java).apply {
            putExtra(KotensorTrainingService.EXTRA_MODE, KotensorTrainingService.MODE_FINETUNE)
            putExtra(KotensorTrainingService.EXTRA_EPOCHS, safeEpochs)
            putExtra(KotensorTrainingService.EXTRA_LEARNING_RATE, safeLr)
            putExtra(KotensorTrainingService.EXTRA_EMBED_SIZE, safeEmbed)
            putExtra(KotensorTrainingService.EXTRA_NUM_LAYERS, safeLayers)
            putExtra(KotensorTrainingService.EXTRA_BATCH_SIZE, safeBatch)
            putExtra(KotensorTrainingService.EXTRA_ARCHITECTURE, architecture.id)
        }
        ContextCompat.startForegroundService(appCtx, intent)
        return true
    }

    fun stopTraining(context: Context) {
        val appCtx = context.applicationContext
        val stopIntent = Intent(appCtx, KotensorTrainingService::class.java).apply {
            action = KotensorTrainingService.ACTION_STOP_TRAINING
        }
        appCtx.startService(stopIntent)
    }

    fun onServiceTrainingStarted(
        modeLabel: String,
        embedSize: Int,
        numLayers: Int,
        batchSize: Int,
        architecture: KotensorArchitecture = _state.value.architecture
    ) {
        _state.update {
            it.copy(
                stage = KotensorStage.TRAINING,
                isTraining = true,
                isBusy = true,
                progress = 0.05f,
                embedSize = embedSize,
                numLayers = numLayers,
                batchSize = batchSize,
                architecture = architecture,
                statusText = "$modeLabel (${architecture.displayName})...",
                trainingProgressText = "Menyiapkan $modeLabel [${architecture.displayName}] (Embed=$embedSize, Layers=$numLayers, Batch=$batchSize)...",
                error = null
            )
        }
    }

    fun onServiceTrainingProgress(progressMessage: String, totalEpochs: Int) {
        val epochMatch = EPOCH_REGEX.find(progressMessage)
        val computedProgress = if (epochMatch != null) {
            val cur = epochMatch.groupValues[1].toFloatOrNull() ?: 1f
            val tot = (epochMatch.groupValues[2].toFloatOrNull() ?: totalEpochs.toFloat()).coerceAtLeast(1f)
            (cur / tot).coerceIn(0.08f, 0.95f)
        } else {
            _state.value.progress.coerceIn(0.05f, 0.95f)
        }

        _state.update {
            it.copy(
                isTraining = true,
                isBusy = true,
                progress = computedProgress,
                trainingProgressText = progressMessage
            )
        }
    }

    suspend fun onServiceTrainingCompleted(
        context: Context,
        outFile: File,
        modeLabel: String
    ) {
        val pretrainedBin = KotensorHelper.getPretrainedModelFile(context)
        val hasPretrainedBin = pretrainedBin.exists() && pretrainedBin.length() > 0L
        val finalMsg = _state.value.trainingProgressText ?: "$modeLabel selesai"
        _state.update {
            it.copy(
                stage = KotensorStage.TRAINED,
                isTraining = false,
                isTrained = true,
                isPretrainedModelAvailable = hasPretrainedBin,
                isBusy = false,
                progress = 1f,
                statusText = "$modeLabel Selesai",
                trainingProgressText = "$finalMsg (Tersimpan: ${outFile.name})",
                trainedModelPath = outFile.absolutePath,
                error = null
            )
        }
        loadModel(context)
    }

    fun onServiceTrainingFailed(modeLabel: String, errorMessage: String) {
        _state.update {
            val fallbackStage = when {
                it.isModelLoaded -> KotensorStage.MODEL_LOADED
                it.isFinetuneDataReady -> KotensorStage.FINETUNE_READY
                it.isPretrainDataReady -> KotensorStage.PRETRAIN_READY
                it.isTokenizerReady -> KotensorStage.TOKENIZER_READY
                else -> KotensorStage.IDLE
            }
            it.copy(
                stage = fallbackStage,
                isTraining = false,
                isBusy = false,
                progress = 0f,
                statusText = stageToLabel(fallbackStage),
                error = "Gagal $modeLabel: $errorMessage"
            )
        }
    }

    fun onServiceDestroyedIfInterrupted() {
        if (_state.value.isTraining) {
            onServiceTrainingFailed("Kotensor", "Service training dihentikan oleh sistem.")
        }
    }

    suspend fun importModelFiles(context: Context, uris: List<Uri>): Boolean {
        if (uris.isEmpty()) return false
        _state.update { it.copy(isBusy = true, error = null, progress = 0.3f) }
        return try {
            withContext(Dispatchers.IO) {
                KotensorHelper.importModelFiles(context, uris)
            }
            loadModel(context)
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    isBusy = false,
                    progress = 0f,
                    error = "Gagal mengimpor file model Kotensor: ${t.message}"
                )
            }
            false
        }
    }

    suspend fun loadModel(context: Context): Boolean {
        _state.update { it.copy(isBusy = true, error = null, progress = 0.5f) }
        return try {
            val loaded = withContext(Dispatchers.IO) {
                KotensorHelper.loadFineTunedModel(context)
            }
            loadedModel = loaded.model
            loadedSupraModel = loaded.supraModel
            loadedTokenizer = loaded.tokenizer
            _state.update {
                it.copy(
                    stage = KotensorStage.MODEL_LOADED,
                    isModelLoaded = true,
                    isBusy = false,
                    progress = 1f,
                    statusText = stageToLabel(KotensorStage.MODEL_LOADED),
                    loadedModelLabel = loaded.sourceLabel,
                    error = null
                )
            }
            true
        } catch (t: Throwable) {
            loadedModel = null
            loadedSupraModel = null
            loadedTokenizer = null
            _state.update {
                it.copy(
                    isModelLoaded = false,
                    isBusy = false,
                    progress = 0f,
                    error = t.message ?: "Gagal memuat model Kotensor"
                )
            }
            false
        }
    }

    suspend fun loadBaseModel(context: Context): Boolean {
        _state.update { it.copy(isBusy = true, error = null, progress = 0.5f) }
        return try {
            val loaded = withContext(Dispatchers.IO) {
                KotensorHelper.loadPretrainedModel(context)
            }
            loadedBaseModel = loaded.model
            loadedBaseSupraModel = loaded.supraModel
            loadedBaseTokenizer = loaded.tokenizer
            _state.update {
                it.copy(
                    isBaseModelLoaded = true,
                    isPretrainedModelAvailable = true,
                    isBusy = false,
                    progress = 1f,
                    loadedBaseModelLabel = loaded.sourceLabel,
                    error = null
                )
            }
            true
        } catch (t: Throwable) {
            loadedBaseModel = null
            loadedBaseSupraModel = null
            loadedBaseTokenizer = null
            _state.update {
                it.copy(
                    isBaseModelLoaded = false,
                    isBusy = false,
                    progress = 0f,
                    loadedBaseModelLabel = null,
                    error = t.message ?: "Gagal memuat Base Model Kotensor"
                )
            }
            false
        }
    }

    fun freeBaseModel() {
        loadedBaseModel = null
        loadedBaseSupraModel = null
        loadedBaseTokenizer = null
        _state.update {
            it.copy(
                isBaseModelLoaded = false,
                loadedBaseModelLabel = null
            )
        }
    }

    fun reset(context: Context) {
        if (_state.value.isTraining) {
            stopTraining(context)
        }
        loadedModel = null
        loadedSupraModel = null
        loadedTokenizer = null
        loadedBaseModel = null
        loadedBaseSupraModel = null
        loadedBaseTokenizer = null
        KotensorHelper.clearAllFiles(context)
        _state.value = KotensorUiState(statusText = stageToLabel(KotensorStage.IDLE))
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    private fun stageToLabel(stage: KotensorStage): String {
        return when (stage) {
            KotensorStage.IDLE -> "Idle"
            KotensorStage.TOKENIZER_READY -> "Tokenizer BPE Siap"
            KotensorStage.PRETRAIN_READY -> "Pre-training Siap"
            KotensorStage.FINETUNE_READY -> "Fine-tuning Siap"
            KotensorStage.TRAINING -> "Training..."
            KotensorStage.TRAINED -> "Model Trained"
            KotensorStage.MODEL_LOADED -> "Model Loaded"
        }
    }
}

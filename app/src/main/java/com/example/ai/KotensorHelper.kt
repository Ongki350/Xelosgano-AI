package com.example.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.ai.supramini.SupraConfig
import com.example.ai.supramini.SupraMiniModel
import io.kotensor.core.AdamW
import io.kotensor.core.BPETokenizer
import io.kotensor.core.DataLoader
import io.kotensor.core.FineTuningPipeline
import io.kotensor.core.HuggingFaceModelLoader
import io.kotensor.core.LoRAAdapter
import io.kotensor.core.MatMul
import io.kotensor.core.Quantization
import io.kotensor.core.Tensor
import io.kotensor.core.Tokenizer
import io.kotensor.core.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

enum class KotensorArchitecture(val id: String, val displayName: String) {
    KOTENSOR_DEFAULT("kotensor_default", "Kotensor Default"),
    SUPRA_MINI_V5("supra_mini_v5", "Supra Mini v5");

    companion object {
        fun fromId(id: String?): KotensorArchitecture {
            return entries.firstOrNull { it.id == id } ?: KOTENSOR_DEFAULT
        }
    }
}

data class KotensorDatasetInfo(
    val file: File,
    val displayName: String,
    val sizeBytes: Long
)

data class KotensorLoadedModel(
    val model: Transformer? = null,
    val supraModel: SupraMiniModel? = null,
    val tokenizer: Tokenizer,
    val sourceLabel: String
)

data class KotensorModelConfig(
    val hiddenSize: Int = 128,
    val numHiddenLayers: Int = 4,
    val batchSize: Int = 4
)

object KotensorHelper {
    private const val DIR_NAME = "kotensor"
    private const val MODEL_DIR_NAME = "model"

    // Stage 1: Pre-training files
    private const val RAW_DATASET_NAME = "raw_dataset.txt"
    private const val PRETRAIN_DATA_NAME = "pretrain_data.txt"
    private const val PRETRAINED_MODEL_NAME = "pretrained_model.bin"
    private const val PRETRAINED_WEIGHTS_NAME = "pretrained_weights.bin"

    // Stage 2: Fine-tuning files
    private const val RAW_CHAT_DATASET_NAME = "raw_chat_dataset.json"
    private const val FINETUNE_DATA_NAME = "finetune_data.txt"
    private const val FINE_TUNED_MODEL_NAME = "fine_tuned_model.bin"

    private const val BUFFER_SIZE = 64 * 1024
    private const val MAX_NATIVE_TRAIN_TOKENS = 4096

    fun getKotensorDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getModelDir(context: Context): File {
        val dir = File(getKotensorDir(context), MODEL_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getRawDatasetFile(context: Context): File {
        return File(getKotensorDir(context), RAW_DATASET_NAME)
    }

    fun getPretrainDataFile(context: Context): File {
        return File(getKotensorDir(context), PRETRAIN_DATA_NAME)
    }

    fun getPretrainedModelFile(context: Context): File {
        return File(getKotensorDir(context), PRETRAINED_MODEL_NAME)
    }

    fun getPretrainedWeightsFile(context: Context): File {
        return File(getKotensorDir(context), PRETRAINED_WEIGHTS_NAME)
    }

    fun getRawChatDatasetFile(context: Context): File {
        return File(getKotensorDir(context), RAW_CHAT_DATASET_NAME)
    }

    fun getFinetuneDataFile(context: Context): File {
        return File(getKotensorDir(context), FINETUNE_DATA_NAME)
    }

    fun getFineTunedModelFile(context: Context): File {
        return File(getKotensorDir(context), FINE_TUNED_MODEL_NAME)
    }

    fun getBpeModelFile(context: Context): File {
        return BpeTrainer.getBpeModelFile(context)
    }

    fun saveRawDataset(context: Context, uri: Uri): KotensorDatasetInfo {
        return copyUriToInternalFile(
            context = context,
            uri = uri,
            targetFile = getRawDatasetFile(context),
            defaultName = RAW_DATASET_NAME
        )
    }

    fun saveChatDataset(context: Context, uri: Uri): KotensorDatasetInfo {
        return copyUriToInternalFile(
            context = context,
            uri = uri,
            targetFile = getRawChatDatasetFile(context),
            defaultName = RAW_CHAT_DATASET_NAME
        )
    }

    private fun copyUriToInternalFile(
        context: Context,
        uri: Uri,
        targetFile: File,
        defaultName: String
    ): KotensorDatasetInfo {
        val appCtx = context.applicationContext
        val kotensorDir = getKotensorDir(appCtx)
        val temp = File(kotensorDir, "${targetFile.name}.tmp")
        val displayName = resolveDisplayName(appCtx, uri) ?: defaultName

        val inputStream = appCtx.contentResolver.openInputStream(uri)
            ?: throw IOException("Tidak dapat membaca dataset dari URI.")

        try {
            inputStream.use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            if (!temp.exists() || temp.length() == 0L) {
                throw IOException("File dataset kosong.")
            }
            if (targetFile.exists()) targetFile.delete()
            if (!temp.renameTo(targetFile)) {
                temp.copyTo(targetFile, overwrite = true)
                temp.delete()
            }
        } catch (t: Throwable) {
            if (temp.exists()) temp.delete()
            throw t
        }

        return KotensorDatasetInfo(
            file = targetFile,
            displayName = displayName,
            sizeBytes = targetFile.length()
        )
    }

    /**
     * Tahap 1 (Pre-training): Membersihkan teks mentah dari raw_dataset.txt -> pretrain_data.txt.
     */
    fun preprocessRawDataset(context: Context): Boolean {
        val rawFile = getRawDatasetFile(context)
        if (!rawFile.exists() || rawFile.length() == 0L) {
            return false
        }

        val outFile = getPretrainDataFile(context)
        val tempFile = File(getKotensorDir(context), "$PRETRAIN_DATA_NAME.tmp")
        var cleanedLines = 0

        try {
            rawFile.bufferedReader(Charsets.UTF_8).use { reader ->
                tempFile.bufferedWriter(Charsets.UTF_8).use { writer ->
                    reader.lineSequence().forEach { line ->
                        val cleaned = line
                            .replace("\uFEFF", "")
                            .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\uFFFD]"), " ")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                        if (cleaned.isNotEmpty()) {
                            writer.write(cleaned)
                            writer.newLine()
                            cleanedLines++
                        }
                    }
                    writer.flush()
                }
            }
            if (cleanedLines == 0 || !tempFile.exists() || tempFile.length() == 0L) {
                if (tempFile.exists()) tempFile.delete()
                return false
            }
            if (outFile.exists()) outFile.delete()
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
            return true
        } catch (t: Throwable) {
            if (tempFile.exists()) tempFile.delete()
            throw t
        }
    }

    /**
     * Tahap 2 (Fine-tuning): Mem-parse JSON ChatML array of {"messages": [...]} -> finetune_data.txt
     * dengan format prompt <|user|>\n[content]<|assistant|>\n[content].
     */
    fun preprocessChatDataset(context: Context): Boolean {
        val jsonFile = getRawChatDatasetFile(context)
        if (!jsonFile.exists() || jsonFile.length() == 0L) {
            return false
        }

        val formatted = convertChatMlJsonToPromptText(jsonFile.readText(Charsets.UTF_8))
            ?: return false

        val outFile = getFinetuneDataFile(context)
        val tempFile = File(getKotensorDir(context), "$FINETUNE_DATA_NAME.tmp")
        try {
            tempFile.writeText("$formatted\n", Charsets.UTF_8)
            if (outFile.exists()) outFile.delete()
            if (!tempFile.renameTo(outFile)) {
                tempFile.copyTo(outFile, overwrite = true)
                tempFile.delete()
            }
            return true
        } catch (t: Throwable) {
            if (tempFile.exists()) tempFile.delete()
            throw t
        }
    }

    private fun convertChatMlJsonToPromptText(rawInput: String): String? {
        val rawJson = rawInput.replace("\uFEFF", "").trim()
        if (rawJson.isEmpty()) return null

        val conversationsArray = if (rawJson.startsWith("{")) {
            val wrapper = JSONObject(rawJson)
            if (wrapper.has("messages")) {
                JSONArray().put(wrapper)
            } else if (wrapper.has("data") && wrapper.optJSONArray("data") != null) {
                wrapper.getJSONArray("data")
            } else {
                throw IllegalArgumentException("Objek JSON harus memiliki key 'messages'.")
            }
        } else {
            JSONArray(rawJson)
        }

        val sb = StringBuilder()
        var validConversationCount = 0

        for (i in 0 until conversationsArray.length()) {
            val convObj = conversationsArray.optJSONObject(i) ?: continue
            val messages = convObj.optJSONArray("messages") ?: continue

            val convBuilder = StringBuilder()
            var hasTurn = false
            for (j in 0 until messages.length()) {
                val msgObj = messages.optJSONObject(j) ?: continue
                val role = msgObj.optString("role", "").trim().lowercase(Locale.ROOT)
                val content = msgObj.optString("content", "")
                    .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]"), " ")
                    .trim()
                if (role.isEmpty() || content.isEmpty()) continue

                if (convBuilder.isNotEmpty()) {
                    convBuilder.append('\n')
                }
                convBuilder
                    .append(GlosganoBPETokenizer.IM_START_TOKEN)
                    .append(role)
                    .append('\n')
                    .append(content)
                    .append(GlosganoBPETokenizer.IM_END_TOKEN)
                hasTurn = true
            }

            if (hasTurn) {
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(convBuilder.toString().trim())
                validConversationCount++
            }
        }

        return if (validConversationCount == 0 || sb.isEmpty()) null else sb.toString()
    }

    /**
     * Melatih GlosganoBPETokenizer secara streaming (chunking per baris) dari file dataset yang tersedia
     * dan menyimpannya ke bpe_model.json tanpa memuat seluruh file ke RAM sekaligus.
     */
    suspend fun trainTokenizer(
        context: Context,
        vocabSize: Int = 1000,
        onProgress: (String) -> Unit = {}
    ): GlosganoBPETokenizer = withContext(Dispatchers.Default) {
        val appCtx = context.applicationContext
        val pretrainData = getPretrainDataFile(appCtx)
        val finetuneData = getFinetuneDataFile(appCtx)
        val rawTxt = getRawDatasetFile(appCtx)
        val rawChatJson = getRawChatDatasetFile(appCtx)

        val sourceFiles = ArrayList<File>(2)
        if (pretrainData.exists() && pretrainData.length() > 0L) {
            sourceFiles.add(pretrainData)
        } else if (rawTxt.exists() && rawTxt.length() > 0L) {
            sourceFiles.add(rawTxt)
        }

        if (finetuneData.exists() && finetuneData.length() > 0L) {
            sourceFiles.add(finetuneData)
        } else if (rawChatJson.exists() && rawChatJson.length() > 0L) {
            sourceFiles.add(rawChatJson)
        }

        if (sourceFiles.isEmpty()) {
            throw IllegalStateException(
                "Belum ada dataset untuk melatih Tokenizer BPE. Pilih atau proses dataset (.txt atau .json) terlebih dahulu."
            )
        }

        BpeTrainer.trainBpe(
            context = appCtx,
            files = sourceFiles,
            vocabSize = vocabSize,
            onProgress = onProgress
        )
    }

    /**
     * Training Tahap 1 (Pre-training): Melatih model pada pretrain_data.txt menggunakan GlosganoBPETokenizer.
     */
    suspend fun startPretrain(
        context: Context,
        epochs: Int = 3,
        learningRate: Float = 0.002f,
        embedSize: Int = 128,
        numLayers: Int = 4,
        batchSize: Int = 4,
        architecture: KotensorArchitecture = KotensorArchitecture.KOTENSOR_DEFAULT,
        onProgress: (String) -> Unit
    ): File = withContext(Dispatchers.Default) {
        val appCtx = context.applicationContext
        val pretrainFile = getPretrainDataFile(appCtx)
        if (!pretrainFile.exists() || pretrainFile.length() == 0L) {
            throw IllegalStateException("pretrain_data.txt belum tersedia. Jalankan 'Proses Pre-training' terlebih dahulu.")
        }

        val trainText = readBoundedCorpus(pretrainFile)
        if (trainText.isEmpty()) {
            throw IllegalStateException("Isi pretrain_data.txt kosong.")
        }

        val bpeTokenizer = BpeTrainer.loadBpeTokenizer(appCtx)
            ?: throw IllegalStateException("Tokenizer BPE belum dilatih. Klik 'Latih Tokenizer BPE' terlebih dahulu.")

        val config = KotensorModelConfig(
            hiddenSize = embedSize.coerceIn(32, 512),
            numHiddenLayers = numLayers.coerceIn(1, 12),
            batchSize = batchSize.coerceIn(1, 32)
        )

        if (architecture == KotensorArchitecture.SUPRA_MINI_V5) {
            executeSupraMiniTraining(
                context = appCtx,
                stageLabel = "Pre-training",
                tokenizer = bpeTokenizer,
                corpusText = trainText,
                epochs = epochs,
                learningRate = learningRate,
                config = config,
                loadPretrainedWeights = false,
                outputModelFile = getPretrainedModelFile(appCtx),
                onProgress = onProgress
            )
        } else {
            executeNativeKotensorTraining(
                context = appCtx,
                stageLabel = "Pre-training",
                tokenizer = bpeTokenizer,
                corpusText = trainText,
                epochs = epochs,
                learningRate = learningRate,
                config = config,
                loadPretrainedWeights = false,
                saveFloatWeights = true,
                outputModelFile = getPretrainedModelFile(appCtx),
                onProgress = onProgress
            )
        }
    }

    /**
     * Training Tahap 2 (Fine-tuning): Melatih model pada finetune_data.txt (ChatML) menggunakan GlosganoBPETokenizer.
     */
    suspend fun startFinetune(
        context: Context,
        epochs: Int,
        learningRate: Float,
        embedSize: Int = 128,
        numLayers: Int = 4,
        batchSize: Int = 4,
        architecture: KotensorArchitecture = KotensorArchitecture.KOTENSOR_DEFAULT,
        onProgress: (String) -> Unit
    ): File = withContext(Dispatchers.Default) {
        val appCtx = context.applicationContext
        val finetuneFile = getFinetuneDataFile(appCtx)
        if (!finetuneFile.exists() || finetuneFile.length() == 0L) {
            throw IllegalStateException("finetune_data.txt belum tersedia. Jalankan 'Proses Fine-tuning Dataset' terlebih dahulu.")
        }

        val trainText = readBoundedCorpus(finetuneFile)
        if (trainText.isEmpty()) {
            throw IllegalStateException("Isi finetune_data.txt kosong.")
        }

        val bpeTokenizer = BpeTrainer.loadBpeTokenizer(appCtx)
            ?: throw IllegalStateException("Tokenizer BPE belum dilatih. Klik 'Latih Tokenizer BPE' terlebih dahulu.")

        val config = KotensorModelConfig(
            hiddenSize = embedSize.coerceIn(32, 512),
            numHiddenLayers = numLayers.coerceIn(1, 12),
            batchSize = batchSize.coerceIn(1, 32)
        )

        if (architecture == KotensorArchitecture.SUPRA_MINI_V5) {
            executeSupraMiniTraining(
                context = appCtx,
                stageLabel = "Fine-tuning",
                tokenizer = bpeTokenizer,
                corpusText = trainText,
                epochs = epochs,
                learningRate = learningRate,
                config = config,
                loadPretrainedWeights = true,
                outputModelFile = getFineTunedModelFile(appCtx),
                onProgress = onProgress
            )
        } else {
            executeNativeKotensorTraining(
                context = appCtx,
                stageLabel = "Fine-tuning",
                tokenizer = bpeTokenizer,
                corpusText = trainText,
                epochs = epochs,
                learningRate = learningRate,
                config = config,
                loadPretrainedWeights = true,
                saveFloatWeights = false,
                outputModelFile = getFineTunedModelFile(appCtx),
                onProgress = onProgress
            )
        }
    }

    private fun readBoundedCorpus(file: File, maxChars: Int = 65_536): String {
        val sb = StringBuilder()
        file.bufferedReader(Charsets.UTF_8).use { reader ->
            var line: String? = reader.readLine()
            while (line != null && sb.length < maxChars) {
                if (sb.isNotEmpty()) sb.append('\n')
                val remaining = maxChars - sb.length
                if (line.length <= remaining) {
                    sb.append(line)
                } else {
                    sb.append(line, 0, remaining)
                }
                line = reader.readLine()
            }
        }
        return sb.toString().trim()
    }

    suspend fun startPretrainTraining(
        context: Context,
        epochs: Int = 3,
        learningRate: Float = 0.002f,
        embedSize: Int = 128,
        numLayers: Int = 4,
        batchSize: Int = 4,
        architecture: KotensorArchitecture = KotensorArchitecture.KOTENSOR_DEFAULT,
        onProgress: (String) -> Unit
    ): File = startPretrain(context, epochs, learningRate, embedSize, numLayers, batchSize, architecture, onProgress)

    suspend fun startFinetuneTraining(
        context: Context,
        epochs: Int,
        learningRate: Float,
        embedSize: Int = 128,
        numLayers: Int = 4,
        batchSize: Int = 4,
        architecture: KotensorArchitecture = KotensorArchitecture.KOTENSOR_DEFAULT,
        onProgress: (String) -> Unit
    ): File = startFinetune(context, epochs, learningRate, embedSize, numLayers, batchSize, architecture, onProgress)

    private fun configureDynamicMatMulMemory(
        config: KotensorModelConfig
    ): Triple<Int, Int, Int> {
        val rawEmbed = config.hiddenSize.coerceIn(32, 512)
        val alignedEmbed = ((rawEmbed / 2) * 2).coerceIn(32, 512)
        val safeLayers = config.numHiddenLayers.coerceIn(1, 12)
        var effectiveBatch = config.batchSize.coerceIn(1, 32)

        val runtime = Runtime.getRuntime()
        val usedHeapBytes = runtime.totalMemory() - runtime.freeMemory()
        val availableHeapMb = ((runtime.maxMemory() - usedHeapBytes) / (1024L * 1024L)).coerceAtLeast(16L)

        val complexityScore = (alignedEmbed.toLong() * safeLayers * effectiveBatch)
        val highMemoryPressure = complexityScore >= 12_288L || availableHeapMb < 96L

        val cores = runtime.availableProcessors().coerceIn(2, 4)
        if (availableHeapMb < 64L || complexityScore >= 24_576L) {
            MatMul.numThreads = 1
            MatMul.parallelThreshold = 131_072L
            effectiveBatch = effectiveBatch.coerceAtMost(8)
            System.gc()
        } else if (highMemoryPressure) {
            MatMul.numThreads = 2
            MatMul.parallelThreshold = 65_536L
            System.gc()
        } else {
            MatMul.numThreads = cores
            MatMul.parallelThreshold = 16_384L
        }

        val seqLen = when {
            alignedEmbed >= 384 && effectiveBatch >= 12 -> 8
            alignedEmbed >= 256 || effectiveBatch >= 16 -> 12
            else -> 24
        }

        return Triple(alignedEmbed, effectiveBatch, seqLen)
    }

    private fun executeNativeKotensorTraining(
        context: Context,
        stageLabel: String,
        tokenizer: GlosganoBPETokenizer,
        corpusText: String,
        epochs: Int,
        learningRate: Float,
        config: KotensorModelConfig,
        loadPretrainedWeights: Boolean,
        saveFloatWeights: Boolean,
        outputModelFile: File,
        onProgress: (String) -> Unit
    ): File {
        val safeEpochs = epochs.coerceIn(1, 100)
        val safeLr = learningRate.coerceIn(1e-6f, 0.5f)
        val safeLayers = config.numHiddenLayers.coerceIn(1, 12)

        val (alignedEmbed, safeBatch, targetSeqLen) = configureDynamicMatMulMemory(config)

        val fullTokens = tokenizer.encode(corpusText)
        if (fullTokens.isEmpty()) {
            throw IllegalStateException("Dataset tidak menghasilkan token BPE untuk $stageLabel.")
        }

        val boundedTokens = if (fullTokens.size > MAX_NATIVE_TRAIN_TOKENS) {
            fullTokens.copyOf(MAX_NATIVE_TRAIN_TOKENS)
        } else {
            fullTokens
        }

        val seqLen = targetSeqLen.coerceAtLeast(4)
        val minRequiredTokens = (safeBatch * seqLen) + 2
        val trainingTokens = if (boundedTokens.size < minRequiredTokens) {
            val expanded = ArrayList<Int>(minRequiredTokens + boundedTokens.size)
            while (expanded.size < minRequiredTokens) {
                for (tok in boundedTokens) {
                    expanded.add(tok)
                }
            }
            expanded.toIntArray()
        } else {
            boundedTokens
        }

        val vocabSize = tokenizer.vocabularySize.coerceAtLeast(2)
        val numHeads = listOf(8, 4, 2, 1).firstOrNull {
            alignedEmbed % it == 0 && (alignedEmbed / it) % 2 == 0
        } ?: 1
        val ffnHiddenDim = (alignedEmbed * 2).coerceAtLeast(64)

        try {
            val baseModel = Transformer(
                vocabularySize = vocabSize,
                dimension = alignedEmbed,
                numLayers = safeLayers,
                numHeads = numHeads,
                hiddenDimension = ffnHiddenDim,
                numKeyValueHeads = numHeads,
                normEps = 1e-6f,
                ropeTheta = 10000f,
                ropeScaling = null,
                quantization = null
            )

            val weightsFile = getPretrainedWeightsFile(context)
            if (loadPretrainedWeights && weightsFile.exists() && weightsFile.length() > 0L) {
                loadFloatWeightsIfCompatible(baseModel, vocabSize, alignedEmbed, safeLayers, weightsFile)
            }

            val adapter = LoRAAdapter(baseModel, rank = 4, alpha = 8f)
            val trainableParams = adapter.parameters()
            if (trainableParams.isEmpty()) {
                throw IllegalStateException("Parameter LoRA tidak tersedia untuk $stageLabel.")
            }

            val optimizer = AdamW(parameters = trainableParams, learningRate = safeLr)
            val pipeline = FineTuningPipeline(baseModel, adapter, optimizer)
            val dataLoader = DataLoader(
                tokens = trainingTokens,
                batchSize = safeBatch,
                sequenceLength = seqLen
            )

            val totalBatches = dataLoader.totalBatches.coerceAtLeast(1)
            val notifyEvery = (totalBatches / 10).coerceAtLeast(1)

            onProgress(
                "[$stageLabel] BPE Vocab=$vocabSize | Embed=$alignedEmbed, Layers=$safeLayers, Batch=$safeBatch | " +
                    "$safeEpochs epoch ($totalBatches batch/epoch)..."
            )

            pipeline.train(
                dataLoader = dataLoader,
                epochs = safeEpochs,
                onBatchEnd = { epoch, totalEpochs, step, loss ->
                    if (step == 1 || step % notifyEvery == 0 || step >= totalBatches) {
                        val formattedLoss = String.format(Locale.US, "%.4f", loss)
                        onProgress("[$stageLabel] Epoch $epoch/$totalEpochs (Batch $step/$totalBatches) - Loss: $formattedLoss")
                    }
                },
                onEpochEnd = { epoch, avgLoss ->
                    val formattedLoss = String.format(Locale.US, "%.4f", avgLoss)
                    onProgress("[$stageLabel] Epoch $epoch/$safeEpochs - Loss: $formattedLoss")
                }
            )

            onProgress("[$stageLabel] Menggabungkan LoRA & menyimpan ${outputModelFile.name}...")
            pipeline.mergeAdapter()

            if (saveFloatWeights) {
                saveFloatWeights(baseModel, vocabSize, alignedEmbed, safeLayers, weightsFile)
            }

            val quantizedModel = baseModel.quantize(Quantization.INT8)
            val tempFile = File(getKotensorDir(context), "${outputModelFile.name}.tmp")
            if (tempFile.exists()) tempFile.delete()

            try {
                quantizedModel.saveQuantized(tempFile)
                if (!tempFile.exists() || tempFile.length() == 0L) {
                    throw IOException("Gagal menulis ${outputModelFile.name}.")
                }
                if (outputModelFile.exists()) outputModelFile.delete()
                if (!tempFile.renameTo(outputModelFile)) {
                    tempFile.copyTo(outputModelFile, overwrite = true)
                    tempFile.delete()
                }
            } catch (t: Throwable) {
                if (tempFile.exists()) tempFile.delete()
                throw t
            }

            return outputModelFile
        } catch (oom: OutOfMemoryError) {
            System.gc()
            throw IllegalStateException(
                "RAM perangkat tidak mencukupi untuk Embed Size=$alignedEmbed, Num Layers=$safeLayers, Batch Size=$safeBatch. Turunkan nilai hyperparameter dan coba lagi.",
                oom
            )
        }
    }

    private suspend fun executeSupraMiniTraining(
        context: Context,
        stageLabel: String,
        tokenizer: GlosganoBPETokenizer,
        corpusText: String,
        epochs: Int,
        learningRate: Float,
        config: KotensorModelConfig,
        loadPretrainedWeights: Boolean,
        outputModelFile: File,
        onProgress: (String) -> Unit
    ): File {
        val safeEpochs = epochs.coerceIn(1, 100)
        val safeLr = learningRate.coerceIn(1e-6f, 0.5f)
        val safeLayers = config.numHiddenLayers.coerceIn(1, 12)
        val (alignedEmbed, safeBatch, rawSeqLen) = configureDynamicMatMulMemory(config)
        val seqLen = rawSeqLen.coerceIn(6, 16)

        val supraConfig = SupraConfig.forMobile(
            vocabSize = tokenizer.vocabularySize,
            hiddenSize = alignedEmbed,
            numLayers = safeLayers
        )

        val fullTokens = tokenizer.encodeBounded(corpusText, supraConfig.vocabSize)
        if (fullTokens.isEmpty()) {
            throw IllegalStateException("Dataset tidak menghasilkan token BPE untuk $stageLabel (Supra Mini v5).")
        }

        val boundedTokens = if (fullTokens.size > MAX_NATIVE_TRAIN_TOKENS) {
            fullTokens.copyOf(MAX_NATIVE_TRAIN_TOKENS)
        } else {
            fullTokens
        }

        val minRequiredTokens = (safeBatch * seqLen) + 2
        val trainingTokens = if (boundedTokens.size < minRequiredTokens) {
            val expanded = ArrayList<Int>(minRequiredTokens + boundedTokens.size)
            while (expanded.size < minRequiredTokens) {
                for (tok in boundedTokens) {
                    expanded.add(tok)
                }
            }
            expanded.toIntArray()
        } else {
            boundedTokens
        }

        try {
            val pretrainedBin = getPretrainedModelFile(context)
            val model = if (loadPretrainedWeights && SupraMiniModel.isSupraMiniFile(pretrainedBin)) {
                val loadedBase = SupraMiniModel.load(pretrainedBin)
                if (loadedBase.config.vocabSize == supraConfig.vocabSize &&
                    loadedBase.config.hiddenSize == supraConfig.hiddenSize &&
                    loadedBase.config.numLayers == supraConfig.numLayers &&
                    loadedBase.config.intermediateSize == supraConfig.intermediateSize &&
                    loadedBase.config.numHeads == supraConfig.numHeads
                ) {
                    loadedBase
                } else {
                    SupraMiniModel(supraConfig)
                }
            } else {
                SupraMiniModel(supraConfig)
            }

            val optimizer = AdamW(parameters = model.parameters(), learningRate = safeLr)
            val dataLoader = DataLoader(
                tokens = trainingTokens,
                batchSize = safeBatch,
                sequenceLength = seqLen
            )
            val totalBatches = dataLoader.totalBatches.coerceAtLeast(1)
            val notifyEvery = (totalBatches / 10).coerceAtLeast(1)

            onProgress(
                "[$stageLabel][Supra Mini v5] Vocab=${supraConfig.vocabSize} | Hidden=${supraConfig.hiddenSize}, " +
                    "Inter=${supraConfig.intermediateSize}, Layers=${supraConfig.numLayers}, Batch=$safeBatch | " +
                    "$safeEpochs epoch ($totalBatches batch/epoch)..."
            )

            for (epoch in 1..safeEpochs) {
                dataLoader.reset()
                var epochLossSum = 0f
                var stepCount = 0

                while (dataLoader.hasNext()) {
                    if (!currentCoroutineContext().isActive) {
                        throw kotlinx.coroutines.CancellationException()
                    }
                    val (inputs, targets) = dataLoader.nextBatch()
                    optimizer.zeroGrad()
                    val (_, lossTensor) = model.forwardTrainStep(inputs, targets)
                    val lossVal = lossTensor.data.firstOrNull() ?: 0f
                    lossTensor.backward()
                    optimizer.step()

                    epochLossSum += lossVal
                    stepCount++

                    if (stepCount == 1 || stepCount % notifyEvery == 0 || stepCount >= totalBatches) {
                        val formattedLoss = String.format(Locale.US, "%.4f", lossVal)
                        onProgress(
                            "[$stageLabel][Supra Mini v5] Epoch $epoch/$safeEpochs (Batch $stepCount/$totalBatches) - Loss: $formattedLoss"
                        )
                    }
                }

                val avgLoss = if (stepCount > 0) epochLossSum / stepCount.toFloat() else 0f
                val formattedAvg = String.format(Locale.US, "%.4f", avgLoss)
                onProgress("[$stageLabel][Supra Mini v5] Epoch $epoch/$safeEpochs - Loss: $formattedAvg")
            }

            onProgress("[$stageLabel][Supra Mini v5] Menyimpan bobot ke ${outputModelFile.name}...")
            model.save(outputModelFile)
            return outputModelFile
        } catch (oom: OutOfMemoryError) {
            System.gc()
            throw IllegalStateException(
                "RAM perangkat tidak mencukupi untuk Supra Mini v5 (Embed Size=$alignedEmbed, Layers=$safeLayers, Batch=$safeBatch). Turunkan hyperparameter dan coba lagi.",
                oom
            )
        }
    }

    private fun saveFloatWeights(
        model: Transformer,
        vocabSize: Int,
        embedSize: Int,
        numLayers: Int,
        file: File
    ) {
        val temp = File(file.parentFile, "${file.name}.tmp")
        try {
            val named = model.namedParameters()
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
                out.writeInt(vocabSize)
                out.writeInt(embedSize)
                out.writeInt(numLayers)
                out.writeInt(named.size)
                for ((name, tensor) in named) {
                    out.writeUTF(name)
                    out.writeInt(tensor.shape.size)
                    for (dim in tensor.shape) {
                        out.writeInt(dim)
                    }
                    val data = tensor.data
                    out.writeInt(data.size)
                    for (v in data) {
                        out.writeFloat(v)
                    }
                }
                out.flush()
            }
            if (file.exists()) file.delete()
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
        } catch (_: Throwable) {
            if (temp.exists()) temp.delete()
        }
    }

    private fun loadFloatWeightsIfCompatible(
        model: Transformer,
        expectedVocabSize: Int,
        expectedEmbedSize: Int,
        expectedNumLayers: Int,
        file: File
    ) {
        try {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                val savedVocabSize = input.readInt()
                val savedEmbedSize = input.readInt()
                val savedNumLayers = input.readInt()
                if (savedVocabSize != expectedVocabSize ||
                    savedEmbedSize != expectedEmbedSize ||
                    savedNumLayers != expectedNumLayers
                ) {
                    return
                }
                val count = input.readInt()
                val loadedMap = LinkedHashMap<String, Tensor>(count)
                for (i in 0 until count) {
                    val name = input.readUTF()
                    val shapeLen = input.readInt()
                    val shape = IntArray(shapeLen) { input.readInt() }
                    val dataLen = input.readInt()
                    val data = FloatArray(dataLen) { input.readFloat() }
                    loadedMap[name] = Tensor(data, shape)
                }
                model.loadParameters(loadedMap)
            }
        } catch (_: Throwable) {
            // Jika format/arsitektur berbeda, lanjutkan dengan inisialisasi bobot baru
        }
    }

    fun importModelFiles(context: Context, uris: List<Uri>): List<File> {
        val appCtx = context.applicationContext
        val modelDir = getModelDir(appCtx)
        val savedFiles = mutableListOf<File>()

        for (uri in uris) {
            val fileName = resolveDisplayName(appCtx, uri)
                ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                ?.ifBlank { null }
                ?: "kotensor_asset_${System.currentTimeMillis()}"
            val dest = File(modelDir, fileName)
            val temp = File(modelDir, "$fileName.tmp")

            val inputStream = appCtx.contentResolver.openInputStream(uri)
                ?: throw IOException("Tidak dapat membuka file $fileName")

            try {
                inputStream.use { input ->
                    FileOutputStream(temp).use { output ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                if (dest.exists()) dest.delete()
                if (!temp.renameTo(dest)) {
                    temp.copyTo(dest, overwrite = true)
                    temp.delete()
                }
                savedFiles.add(dest)
            } catch (t: Throwable) {
                if (temp.exists()) temp.delete()
                throw t
            }
        }
        return savedFiles
    }

    fun loadFineTunedModel(context: Context): KotensorLoadedModel {
        val appCtx = context.applicationContext
        val kotensorDir = getKotensorDir(appCtx)
        val modelDir = getModelDir(appCtx)

        MatMul.numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

        // 1. Prioritas utama: hasil fine-tuning (fine_tuned_model.bin) dengan GlosganoBPETokenizer
        val nativeFinetunedFile = getFineTunedModelFile(appCtx)
        if (nativeFinetunedFile.exists() && nativeFinetunedFile.length() > 0L) {
            val tokenizer = BpeTrainer.loadBpeTokenizer(appCtx)
                ?: throw IllegalStateException("Tokenizer BPE (bpe_model.json) belum ditemukan. Latih Tokenizer BPE terlebih dahulu.")
            if (SupraMiniModel.isSupraMiniFile(nativeFinetunedFile)) {
                val supra = SupraMiniModel.load(nativeFinetunedFile)
                return KotensorLoadedModel(
                    supraModel = supra,
                    tokenizer = tokenizer,
                    sourceLabel = "Supra Mini v5 (Fine-Tuned): ${nativeFinetunedFile.name}"
                )
            }
            val model = Transformer.loadQuantized(nativeFinetunedFile, memoryMapped = true)
            return KotensorLoadedModel(
                model = model,
                tokenizer = tokenizer,
                sourceLabel = "Fine-Tuned (BPE): ${nativeFinetunedFile.name}"
            )
        }

        // 2. Hasil pre-training (pretrained_model.bin) dengan GlosganoBPETokenizer
        val nativePretrainedFile = getPretrainedModelFile(appCtx)
        if (nativePretrainedFile.exists() && nativePretrainedFile.length() > 0L) {
            val tokenizer = BpeTrainer.loadBpeTokenizer(appCtx)
                ?: throw IllegalStateException("Tokenizer BPE (bpe_model.json) belum ditemukan. Latih Tokenizer BPE terlebih dahulu.")
            if (SupraMiniModel.isSupraMiniFile(nativePretrainedFile)) {
                val supra = SupraMiniModel.load(nativePretrainedFile)
                return KotensorLoadedModel(
                    supraModel = supra,
                    tokenizer = tokenizer,
                    sourceLabel = "Supra Mini v5 (Pre-Trained): ${nativePretrainedFile.name}"
                )
            }
            val model = Transformer.loadQuantized(nativePretrainedFile, memoryMapped = true)
            return KotensorLoadedModel(
                model = model,
                tokenizer = tokenizer,
                sourceLabel = "Pre-Trained (BPE): ${nativePretrainedFile.name}"
            )
        }

        // 3. File quantized Kotensor (.qkt / .kotensor) yang diimpor
        val quantizedFile = findQuantizedCheckpoint(modelDir) ?: findQuantizedCheckpoint(kotensorDir)
        if (quantizedFile != null) {
            val tokenizer = resolveImportedTokenizer(modelDir, kotensorDir, appCtx)
            if (SupraMiniModel.isSupraMiniFile(quantizedFile)) {
                val supra = SupraMiniModel.load(quantizedFile)
                return KotensorLoadedModel(
                    supraModel = supra,
                    tokenizer = tokenizer,
                    sourceLabel = "Supra Mini v5: ${quantizedFile.name}"
                )
            }
            val model = Transformer.loadQuantized(quantizedFile, memoryMapped = true)
            return KotensorLoadedModel(
                model = model,
                tokenizer = tokenizer,
                sourceLabel = "Quantized (mmap): ${quantizedFile.name}"
            )
        }

        // 4. Direktori model HuggingFace
        val hfDir = when {
            isHuggingFaceDir(modelDir) -> modelDir
            isHuggingFaceDir(kotensorDir) -> kotensorDir
            else -> null
        }
        if (hfDir != null) {
            val model = HuggingFaceModelLoader.load(hfDir, Quantization.INT8)
            val tokenizerFile = File(hfDir, "tokenizer.json")
            val tokenizer: Tokenizer = if (tokenizerFile.exists() && tokenizerFile.length() > 0L) {
                HuggingFaceModelLoader.loadTokenizer(hfDir)
            } else {
                resolveImportedTokenizer(hfDir, kotensorDir, appCtx)
            }
            return KotensorLoadedModel(
                model = model,
                tokenizer = tokenizer,
                sourceLabel = "HuggingFace INT8: ${hfDir.name}"
            )
        }

        throw IllegalStateException(
            "Model Kotensor belum tersedia. Latih Tokenizer BPE lalu jalankan Pre-training atau Fine-tuning."
        )
    }

    fun loadPretrainedModel(context: Context): KotensorLoadedModel {
        val appCtx = context.applicationContext
        MatMul.numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

        val nativePretrainedFile = getPretrainedModelFile(appCtx)
        if (!nativePretrainedFile.exists() || nativePretrainedFile.length() == 0L) {
            throw IllegalStateException(
                "Base model (pretrained_model.bin) belum tersedia. Jalankan Pre-training terlebih dahulu."
            )
        }

        val tokenizer = BpeTrainer.loadBpeTokenizer(appCtx)
            ?: throw IllegalStateException(
                "Tokenizer BPE (bpe_model.json) belum ditemukan. Latih Tokenizer BPE terlebih dahulu."
            )
        if (SupraMiniModel.isSupraMiniFile(nativePretrainedFile)) {
            val supra = SupraMiniModel.load(nativePretrainedFile)
            return KotensorLoadedModel(
                supraModel = supra,
                tokenizer = tokenizer,
                sourceLabel = "Supra Mini v5 (Base): ${nativePretrainedFile.name}"
            )
        }
        val model = Transformer.loadQuantized(nativePretrainedFile, memoryMapped = true)
        return KotensorLoadedModel(
            model = model,
            tokenizer = tokenizer,
            sourceLabel = "Pre-Trained (BPE): ${nativePretrainedFile.name}"
        )
    }

    private fun findQuantizedCheckpoint(dir: File): File? {
        if (!dir.exists() || !dir.isDirectory) return null
        val files = dir.listFiles() ?: return null
        return files.firstOrNull { file ->
            file.isFile && file.length() > 0L && (
                file.name.endsWith(".qkt", ignoreCase = true) ||
                    file.name.endsWith(".kotensor", ignoreCase = true) ||
                    file.name.equals(FINE_TUNED_MODEL_NAME, ignoreCase = true) ||
                    file.name.contains("quantized", ignoreCase = true)
                )
        }
    }

    private fun isHuggingFaceDir(dir: File): Boolean {
        if (!dir.exists() || !dir.isDirectory) return false
        val hasConfig = File(dir, "config.json").let { it.exists() && it.length() > 0L }
        val hasWeights = (dir.listFiles() ?: emptyArray()).any {
            it.isFile && it.length() > 0L && it.name.endsWith(".safetensors", ignoreCase = true)
        }
        return hasConfig && hasWeights
    }

    private fun resolveImportedTokenizer(primaryDir: File, fallbackDir: File, context: Context): Tokenizer {
        BpeTrainer.loadBpeTokenizer(context)?.let { return it }

        val tokPrimary = File(primaryDir, "tokenizer.json")
        if (tokPrimary.exists() && tokPrimary.length() > 0L) {
            return BPETokenizer.fromFile(tokPrimary)
        }
        val tokFallback = File(fallbackDir, "tokenizer.json")
        if (tokFallback.exists() && tokFallback.length() > 0L) {
            return BPETokenizer.fromFile(tokFallback)
        }
        throw IllegalStateException("Tokenizer BPE (bpe_model.json atau tokenizer.json) tidak ditemukan.")
    }

    fun clearAllFiles(context: Context) {
        val dir = getKotensorDir(context)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Throwable) {
            null
        }
    }
}

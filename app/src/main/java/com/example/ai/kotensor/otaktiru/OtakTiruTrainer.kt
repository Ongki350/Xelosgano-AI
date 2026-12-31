package com.example.ai.kotensor.otaktiru

import android.content.Context
import android.util.Log
import io.kotensor.core.AdamW
import io.kotensor.core.Tensor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Metrik evaluasi model Otak Tiru.
 */
data class EvalMetrics(
    val benar: Float,   // akurasi aksi dengan tujuan (%)
    val buta: Float,    // akurasi aksi tanpa tujuan (%)
    val ulang: Float,   // rasio mengulang aksi sebelumnya (%)
    val banyak: Float,  // baseline akurasi kelas mayoritas (%)
    val loss: Float
)

/**
 * Hasil akhir training Otak Tiru.
 */
data class ModelResult(
    val modelPath: String,
    val sizeBytes: Long,
    val bestEpoch: Int,
    val metrics: EvalMetrics,
    val durationSec: Long
)

data class OtakTiruLogEntry(
    val timestamp: String,
    val message: String,
    val isError: Boolean = false
)

data class OtakTiruUiState(
    val isScanning: Boolean = false,
    val isTraining: Boolean = false,
    val datasetDir: String = OtakTiruDataset.DEFAULT_DATASET_DIR,
    val datasetFiles: Int = 0,
    val datasetCuplikan: Int = 0,
    val datasetJamMain: Float = 0f,
    val modelLoaded: Boolean = false,
    val modelPath: String = OtakTiruTrainer.DEFAULT_MODEL_PATH,
    val modelSizeBytes: Long = 0L,
    val modelAccuracy: Float = 0f,
    val modelUkuran: String = "kecil",
    val currentStep: Int = 0,
    val totalSteps: Int = 0,
    val currentAcc: Float = 0f,
    val currentLoss: Float = 0f,
    val elapsedSec: Long = 0L,
    val statusMessage: String = "Siap",
    val lastPrediction: PrediksiTiru? = null,
    val logs: List<OtakTiruLogEntry> = emptyList()
)

/**
 * StateHolder singleton agar UI OtakTiruScreen & OtakTiruTrainingService selalu sinkron.
 */
object OtakTiruStateHolder {
    private const val MAX_LOGS = 120
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _state = MutableStateFlow(OtakTiruUiState())
    val state: StateFlow<OtakTiruUiState> = _state.asStateFlow()

    @Volatile
    var cachedDataset: DatasetInfo? = null

    fun update(transform: (OtakTiruUiState) -> OtakTiruUiState) {
        _state.update(transform)
    }

    fun addLog(message: String, isError: Boolean = false) {
        val ts = synchronized(timeFmt) { timeFmt.format(Date()) }
        val entry = OtakTiruLogEntry(ts, message, isError)
        _state.update { it.copy(logs = (it.logs + entry).takeLast(MAX_LOGS)) }
        if (isError) Log.e("OtakTiru", message) else Log.i("OtakTiru", message)
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }
}

/**
 * Trainer on-device Otak Tiru Transformer Encoder berbasis Kotensor AdamW.
 * Port langsung dari Python `satu_langkah`, `nilai`, dan `main`.
 */
object OtakTiruTrainer {
    private const val TAG = "OtakTiruTrainer"
    const val DEFAULT_MODEL_PATH = "/sdcard/Xelosgano/otak_tiru.ktn"
    private const val WEIGHT_DECAY = 0.1f
    private const val GRAD_CLIP = 1.0f
    private const val EARLY_STOP_PATIENCE = 8
    private const val EVAL_EVERY_STEPS = 100

    @Volatile
    private var stopRequested: Boolean = false

    fun requestStop() {
        stopRequested = true
    }

    fun resolveWritableModelFile(context: Context? = null, requestedPath: String = DEFAULT_MODEL_PATH): File {
        val target = File(requestedPath)
        val canWritePrimary = runCatching {
            val parent = target.parentFile ?: return@runCatching false
            if (!parent.exists()) parent.mkdirs()
            parent.exists() && parent.canWrite()
        }.getOrDefault(false)
        if (canWritePrimary) return target

        val fallbackDir = context?.getExternalFilesDir("Xelosgano")
            ?: context?.filesDir?.let { File(it, "Xelosgano") }
            ?: target.parentFile
        fallbackDir?.mkdirs()
        return File(fallbackDir, target.name)
    }

    private const val DEFAULT_BOBOT_REWARD = 2.0f
    private const val DEFAULT_PANDANGAN_LUAS = false
    private const val BROAD_VIEW_FLAG_IDX = 641 // 630 + 7 tujuan + 4 rumah = 641
    private const val HIST_START_IDX = 619      // T0 - 11 = 630 - 11
    private const val HIST_END_IDX = 630        // T0 = 630

    /**
     * Latih model Otak Tiru dari daftar `(fitur687, Label)` atau `segments`:
     * - Split 85% awal / 15% akhir per potongan (persis `latih_transformer_termux.py`)
     * - AdamW (lr=3e-4, weight_decay=0.1) + gradient clipping 1.0
     * - RL reward weighting `w = 1 + bobotReward * reward/1000` (headWeight: 1.0 aksi, 0.4 kepala lain)
     * - Masking `mati` untuk fitur kosong & `mati[641:] = true` bila `PANDANGAN_LUAS = false`
     * - Dropout fitur 30% pada riwayat aksi/belok & 30% pada tujuan saat latihan
     * - Early stop sabar 8, lalu latih ulang 100% data sebanyak putaran terbaik
     */
    fun latih(
        data: List<Pair<FloatArray, Label>>,
        ukuran: String = "kecil",
        epochs: Int = 20000,
        batchSize: Int = 16,
        lr: Float = 3e-4f,
        outputPath: String = DEFAULT_MODEL_PATH,
        context: Context? = null,
        segments: List<List<Pair<FloatArray, Label>>>? = null,
        pandanganLuas: Boolean = DEFAULT_PANDANGAN_LUAS,
        bobotReward: Float = DEFAULT_BOBOT_REWARD,
        onProgress: (step: Int, benarPct: Float, rugi: Float, elapsedSec: Long) -> Unit = { _, _, _, _ -> }
    ): ModelResult {
        stopRequested = false
        val startMs = System.currentTimeMillis()
        val safeEpochs = epochs.coerceIn(1, 100_000)
        val safeBatch = batchSize.coerceIn(1, 64)
        val safeLr = lr.coerceIn(1e-6f, 0.1f)
        val config = EncoderConfig.dariUkuran(ukuran)

        val allSegments: List<List<Pair<FloatArray, Label>>> = when {
            !segments.isNullOrEmpty() -> segments
            else -> listOf(data)
        }.filter { it.isNotEmpty() }

        val totalSamples = allSegments.sumOf { it.size }
        require(totalSamples >= 4) {
            "Dataset terlalu sedikit ($totalSamples cuplikan). Minimal 4 cuplikan rekaman .jsonl."
        }

        val maxSegLen = allSegments.maxOf { it.size }
        val effectiveSeqLen = minOf(config.seqLen, maxOf(4, maxSegLen))

        val msgStart = String.format(
            Locale.US,
            "OtakTiru: training mulai — ukuran=%s, potongan=%d, cuplikan=%d, L=%d, luas=%s, reward=%.1f",
            ukuran, allSegments.size, totalSamples, effectiveSeqLen, pandanganLuas, bobotReward
        )
        Log.i(TAG, msgStart)
        OtakTiruStateHolder.addLog(msgStart)

        // Split 85% awal untuk latihan, 15% akhir untuk uji per potongan (persis Python)
        val trainSegs = ArrayList<List<Pair<FloatArray, Label>>>(allSegments.size)
        val valWindows = ArrayList<SequenceWindow>()
        for (seg in allSegments) {
            if (seg.size >= 8) {
                val splitIdx = (seg.size * 0.85f).toInt().coerceIn(1, seg.size - 1)
                trainSegs.add(seg.subList(0, splitIdx))
                val valPart = seg.subList(splitIdx, seg.size)
                valWindows.addAll(
                    OtakTiruDataset.potongSequence(
                        data = valPart,
                        seqLen = minOf(effectiveSeqLen, valPart.size),
                        stride = maxOf(1, minOf(effectiveSeqLen, valPart.size) / 2)
                    )
                )
            } else {
                trainSegs.add(seg)
            }
        }
        val effectiveValWindows = if (valWindows.isNotEmpty()) {
            valWindows
        } else {
            OtakTiruDataset.potongSequence(allSegments.first(), effectiveSeqLen, maxOf(1, effectiveSeqLen / 2))
        }

        val matiTrain = computeMatiMask(trainSegs, config.inputDim, pandanganLuas)
        val matiCount = matiTrain.count { it }
        OtakTiruStateHolder.addLog("OtakTiru: masukan yang dimatikan (kosong/nonaktif): $matiCount/${config.inputDim}")

        val rng = Random(1)
        val encoder = OtakTiruEncoder(config = config, seed = 42)
        encoder.applyInputMask(matiTrain)
        val allParams = encoder.parameters()
        val decayParams = encoder.weightDecayParameters()
        val optimizer = AdamW(parameters = allParams, learningRate = safeLr)

        var bestLoss = Float.POSITIVE_INFINITY
        var bestEpoch = 1
        var bestMetrics = EvalMetrics(0f, 0f, 0f, 0f, Float.POSITIVE_INFINITY)
        var patience = 0
        var lastLogStep = 0
        var lastLoss = 0f

        val trainWeights = computeSamplingWeights(trainSegs, effectiveSeqLen)
        val effectiveEvalEvery = minOf(EVAL_EVERY_STEPS, maxOf(1, safeEpochs / 10))
        val outFile = resolveWritableModelFile(context, outputPath)

        for (step in 1..safeEpochs) {
            if (stopRequested) break
            lastLoss = satuLangkah(
                encoder = encoder,
                optimizer = optimizer,
                allParams = allParams,
                decayParams = decayParams,
                segments = trainSegs,
                weights = trainWeights,
                mati = matiTrain,
                seqLen = effectiveSeqLen,
                batchSize = safeBatch,
                lr = safeLr,
                bobotReward = bobotReward,
                rng = rng
            )

            if (step == 1 || step % effectiveEvalEvery == 0 || step == safeEpochs) {
                val metrics = nilai(encoder, effectiveValWindows, effectiveSeqLen, bobotReward)
                val elapsedSec = (System.currentTimeMillis() - startMs) / 1000L
                val logLine = String.format(
                    Locale.US,
                    "OtakTiru: putaran %d — benar %.1f%%, rugi %.3f, %d dtk",
                    step, metrics.benar, metrics.loss, elapsedSec
                )
                Log.i(TAG, logLine)
                OtakTiruStateHolder.addLog(logLine)
                onProgress(step, metrics.benar, metrics.loss, elapsedSec)
                lastLogStep = step

                if (metrics.loss + 1e-4f < bestLoss) {
                    bestLoss = metrics.loss
                    bestEpoch = step
                    bestMetrics = metrics
                    patience = 0
                    encoder.applyInputMask(matiTrain)
                    runCatching { encoder.saveKtn(outFile, accuracy = metrics.benar, ukuran = ukuran) }
                } else {
                    patience++
                    if (patience >= EARLY_STOP_PATIENCE) {
                        OtakTiruStateHolder.addLog(
                            "OtakTiru: early stop sabar=$EARLY_STOP_PATIENCE di putaran $step (terbaik: putaran $bestEpoch, rugi %.3f)".format(
                                Locale.US, bestLoss
                            )
                        )
                        break
                    }
                }
            }
        }

        val evalLog = String.format(
            Locale.US,
            "OtakTiru: evaluasi — benar %.1f%%, buta %.1f%%, ulang %.1f%%, banyak %.1f%%, terbaik putaran %d",
            bestMetrics.benar, bestMetrics.buta, bestMetrics.ulang, bestMetrics.banyak, bestEpoch
        )
        OtakTiruStateHolder.addLog(evalLog)

        // Latih ulang dari awal pada 100% data sebanyak putaran terbaik (persis Termux)
        val finalModel = if (!stopRequested && bestEpoch > 0) {
            val matiAll = computeMatiMask(allSegments, config.inputDim, pandanganLuas)
            val allWeights = computeSamplingWeights(allSegments, effectiveSeqLen)
            OtakTiruStateHolder.addLog("OtakTiru: latih ulang 100% data ($totalSamples cuplikan, $bestEpoch putaran)...")
            val fresh = OtakTiruEncoder(config = config, seed = 42)
            fresh.applyInputMask(matiAll)
            val freshParams = fresh.parameters()
            val freshDecay = fresh.weightDecayParameters()
            val freshOpt = AdamW(parameters = freshParams, learningRate = safeLr)
            for (step in 1..bestEpoch) {
                if (stopRequested) break
                val loss = satuLangkah(
                    encoder = fresh,
                    optimizer = freshOpt,
                    allParams = freshParams,
                    decayParams = freshDecay,
                    segments = allSegments,
                    weights = allWeights,
                    mati = matiAll,
                    seqLen = effectiveSeqLen,
                    batchSize = safeBatch,
                    lr = safeLr,
                    bobotReward = bobotReward,
                    rng = rng
                )
                if (step % effectiveEvalEvery == 0 || step == bestEpoch) {
                    val elapsedSec = (System.currentTimeMillis() - startMs) / 1000L
                    onProgress(step, bestMetrics.benar, loss, elapsedSec)
                }
            }
            fresh.applyInputMask(matiAll)
            fresh
        } else {
            encoder.applyInputMask(matiTrain)
            encoder
        }

        val finalMetrics = if (lastLogStep == 0) {
            EvalMetrics(0f, 0f, 0f, 0f, lastLoss)
        } else {
            bestMetrics
        }
        val savedBytes = finalModel.saveKtn(
            file = outFile,
            accuracy = finalMetrics.benar,
            ukuran = ukuran
        )
        val sizeMb = savedBytes / (1024f * 1024f)
        val savedMsg = String.format(
            Locale.US,
            "OtakTiru: model tersimpan %s (%.2f MB) — akurasi %.1f%%",
            outFile.name, sizeMb, finalMetrics.benar
        )
        Log.i(TAG, savedMsg)
        OtakTiruStateHolder.addLog(savedMsg)

        val totalSec = (System.currentTimeMillis() - startMs) / 1000L
        return ModelResult(
            modelPath = outFile.absolutePath,
            sizeBytes = savedBytes,
            bestEpoch = bestEpoch,
            metrics = finalMetrics,
            durationSec = totalSec
        )
    }

    /**
     * Hitung masker `mati` (kolom fitur selalu 0 atau pandangan luas dimatikan bila `pandanganLuas=false`
     * atau kurang dari 50% data memiliki flag pandangan luas aktif di index 641).
     */
    fun computeMatiMask(
        segments: List<List<Pair<FloatArray, Label>>>,
        inputDim: Int,
        pandanganLuas: Boolean
    ): BooleanArray {
        val hasAny = BooleanArray(inputDim)
        var totalFrames = 0
        var luasActiveFrames = 0
        for (seg in segments) {
            for ((feat, _) in seg) {
                totalFrames++
                val n = minOf(feat.size, inputDim)
                for (i in 0 until n) {
                    if (feat[i] != 0f) hasAny[i] = true
                }
                if (BROAD_VIEW_FLAG_IDX < n && feat[BROAD_VIEW_FLAG_IDX] != 0f) {
                    luasActiveFrames++
                }
            }
        }
        val mati = BooleanArray(inputDim) { !hasAny[it] }
        val luasRatio = if (totalFrames > 0) luasActiveFrames.toFloat() / totalFrames.toFloat() else 0f
        if (!pandanganLuas || luasRatio < 0.5f) {
            for (i in BROAD_VIEW_FLAG_IDX until inputDim) {
                mati[i] = true
            }
        }
        return mati
    }

    private fun computeSamplingWeights(
        segments: List<List<Pair<FloatArray, Label>>>,
        seqLen: Int
    ): DoubleArray {
        val raw = DoubleArray(segments.size) { i ->
            maxOf(0, segments[i].size - seqLen + 1).toDouble()
        }
        val sum = raw.sum()
        return if (sum > 0.0) {
            raw
        } else {
            DoubleArray(segments.size) { segments[it].size.toDouble().coerceAtLeast(1.0) }
        }
    }

    private fun pickWeightedSegmentIndex(weights: DoubleArray, rng: Random): Int {
        var total = 0.0
        for (w in weights) total += w
        if (total <= 0.0) return rng.nextInt(weights.size)
        var r = rng.nextDouble() * total
        for (i in weights.indices) {
            r -= weights[i]
            if (r <= 0.0) return i
        }
        return weights.lastIndex
    }

    /**
     * Satu langkah optimasi mini-batch dengan sampling berbobot panjang potongan,
     * dropout fitur riwayat aksi (30%) & tujuan (30%), gradient clipping 1.0,
     * RL reward weighting, dan decoupled weight decay 0.1.
     */
    private fun satuLangkah(
        encoder: OtakTiruEncoder,
        optimizer: AdamW,
        allParams: List<Tensor>,
        decayParams: List<Tensor>,
        segments: List<List<Pair<FloatArray, Label>>>,
        weights: DoubleArray,
        mati: BooleanArray,
        seqLen: Int,
        batchSize: Int,
        lr: Float,
        bobotReward: Float,
        rng: Random
    ): Float {
        optimizer.zeroGrad()
        var batchLoss = 0f
        val invBatch = 1f / batchSize.coerceAtLeast(1).toFloat()
        val inputDim = encoder.config.inputDim
        val padLabel = Label(aksi = -100, belok = -100, tinggi = -100, bahan = -100, jalan = -100, barang = -100, reward = 0)

        for (b in 0 until batchSize) {
            val seg = segments[pickWeightedSegmentIndex(weights, rng)]
            val start = if (seg.size > seqLen) rng.nextInt(seg.size - seqLen + 1) else 0
            val validLen = minOf(seqLen, seg.size - start)
            val hideGoal = rng.nextFloat() < 0.3f

            val featBuf = FloatArray(seqLen * inputDim)
            val labels = Array(seqLen) { padLabel }
            for (t in 0 until validLen) {
                val (f, l) = seg[start + t]
                val rowBase = t * inputDim
                val copyLen = minOf(f.size, inputDim)
                System.arraycopy(f, 0, featBuf, rowBase, copyLen)
                // Matikan fitur kosong/nonaktif
                for (c in 0 until inputDim) {
                    if (mati[c]) featBuf[rowBase + c] = 0f
                }
                // 30% sembunyikan aksi_lalu & belok_lalu agar tidak asal menyalin
                if (rng.nextFloat() < 0.3f) {
                    for (c in HIST_START_IDX until minOf(HIST_END_IDX, inputDim)) {
                        featBuf[rowBase + c] = 0f
                    }
                }
                // 30% sembunyikan tujuan untuk seluruh sequence
                if (hideGoal) {
                    for (c in OtakTiruFitur.FITUR_INTI until minOf(OtakTiruFitur.FITUR_INTI + OtakTiruFitur.FITUR_TUJUAN, inputDim)) {
                        featBuf[rowBase + c] = 0f
                    }
                }
                labels[t] = l
            }

            val input = Tensor(featBuf, intArrayOf(seqLen, inputDim))
            val outs = encoder.forwardTensors(input, seqLen, training = true)

            val rewards = IntArray(seqLen) { labels[it].reward }
            val tAksi = IntArray(seqLen) { labels[it].aksi }
            val tBelok = IntArray(seqLen) { labels[it].belok }
            val tTinggi = IntArray(seqLen) { labels[it].tinggi }
            val tBahan = IntArray(seqLen) { labels[it].bahan }
            val tJalan = IntArray(seqLen) { labels[it].jalan }
            val tBarang = IntArray(seqLen) { labels[it].barang }

            val (lossAksi, vAksi) = OtakTiruEncoder.weightedCrossEntropyLoss(outs.getValue("aksi"), tAksi, rewards, headWeight = 1.0f, bobotReward = bobotReward)
            val (lossBelok, vBelok) = OtakTiruEncoder.weightedCrossEntropyLoss(outs.getValue("belok"), tBelok, rewards, headWeight = 0.4f, bobotReward = bobotReward)
            val (lossTinggi, vTinggi) = OtakTiruEncoder.weightedCrossEntropyLoss(outs.getValue("tinggi"), tTinggi, rewards, headWeight = 0.4f, bobotReward = bobotReward)
            val (lossBahan, vBahan) = OtakTiruEncoder.weightedCrossEntropyLoss(outs.getValue("bahan"), tBahan, rewards, headWeight = 0.4f, bobotReward = bobotReward)
            val (lossJalan, vJalan) = OtakTiruEncoder.weightedCrossEntropyLoss(outs.getValue("jalan"), tJalan, rewards, headWeight = 0.4f, bobotReward = bobotReward)
            val (lossBarang, vBarang) = OtakTiruEncoder.weightedCrossEntropyLoss(outs.getValue("barang"), tBarang, rewards, headWeight = 0.4f, bobotReward = bobotReward)
            val lossReward = OtakTiruEncoder.rewardMseLoss(outs.getValue("reward"), rewards, validLen, weight = 0.05f)

            val stepLossVal = vAksi + vBelok + vTinggi + vBahan + vJalan + vBarang + lossReward.data[0]
            batchLoss += stepLossVal * invBatch

            val headLosses = listOf(lossAksi, lossBelok, lossTinggi, lossBahan, lossJalan, lossBarang, lossReward)
            for (hl in headLosses) {
                if (hl.parents.isNotEmpty()) {
                    hl.grad[0] = invBatch
                    hl.backward()
                }
            }
        }

        // Gradient clipping global L2 norm <= 1.0
        var sqNorm = 0.0
        for (p in allParams) {
            val g = p.grad
            for (v in g) {
                if (v.isFinite()) sqNorm += v.toDouble() * v.toDouble()
            }
        }
        val norm = sqrt(sqNorm).toFloat()
        if (norm > GRAD_CLIP && norm.isFinite()) {
            val scale = GRAD_CLIP / norm
            for (p in allParams) {
                val g = p.grad
                for (i in g.indices) g[i] *= scale
            }
        }

        // Decoupled weight decay (AdamW 0.1)
        val wdFactor = 1f - lr * WEIGHT_DECAY
        for (p in decayParams) {
            val d = p.data
            for (i in d.indices) d[i] *= wdFactor
        }

        optimizer.step()
        return if (batchLoss.isFinite()) batchLoss else 0f
    }

    /**
     * Evaluasi model pada validation windows:
     * - benar: akurasi prediksi aksi dengan fitur tujuan utuh
     * - buta: akurasi prediksi aksi dengan fitur tujuan (index 630..636) dinolkan
     * - ulang: baseline asal ulangi `aksi_lalu` (one-hot index 619..626)
     * - banyak: baseline kelas mayoritas pada label valid
     */
    fun nilai(
        encoder: OtakTiruEncoder,
        windows: List<SequenceWindow>,
        seqLen: Int,
        bobotReward: Float = DEFAULT_BOBOT_REWARD
    ): EvalMetrics {
        if (windows.isEmpty()) return EvalMetrics(0f, 0f, 0f, 0f, 0f)
        var correct = 0
        var correctButa = 0
        var total = 0
        var repeatMatch = 0
        var lossSum = 0f
        var lossCount = 0
        val classHist = IntArray(OtakTiruFitur.TIRU_AKSI.size)
        val inputDim = encoder.config.inputDim

        for (win in windows) {
            val winLen = win.validLen.coerceIn(1, seqLen)
            val outs = encoder.forward(win.features, batchSize = 1, seqLen = winLen, training = false)
            val aksiLogits = outs.getValue("aksi")

            // Versi buta: nolkan one-hot tujuan (630..636)
            val blindFeats = win.features.copyOf()
            for (t in 0 until winLen) {
                val base = t * inputDim + OtakTiruFitur.FITUR_INTI
                for (k in 0 until OtakTiruFitur.FITUR_TUJUAN) {
                    if (base + k < blindFeats.size) blindFeats[base + k] = 0f
                }
            }
            val blindOuts = encoder.forward(blindFeats, batchSize = 1, seqLen = winLen, training = false)
            val blindAksi = blindOuts.getValue("aksi")

            val rewards = IntArray(winLen) { win.labels[it].reward }
            val targets = IntArray(winLen) { win.labels[it].aksi }
            val (_, ceLoss) = OtakTiruEncoder.weightedCrossEntropyLoss(
                Tensor(aksiLogits, intArrayOf(winLen, OtakTiruFitur.TIRU_AKSI.size)),
                targets,
                rewards,
                headWeight = 1.0f,
                bobotReward = bobotReward
            )
            lossSum += ceLoss
            lossCount++

            for (t in 0 until winLen) {
                val target = win.labels[t].aksi
                if (target !in 0 until OtakTiruFitur.TIRU_AKSI.size) continue
                val pred = OtakTiruEncoder.argmaxRow(aksiLogits, t, OtakTiruFitur.TIRU_AKSI.size)
                val predButa = OtakTiruEncoder.argmaxRow(blindAksi, t, OtakTiruFitur.TIRU_AKSI.size)
                if (pred == target) correct++
                if (predButa == target) correctButa++

                // Baseline "asal ulangi yang tadi": argmax(aksi_lalu one-hot 619..626) == target
                val histBase = t * inputDim + HIST_START_IDX
                var bestHist = 0
                var bestHistVal = Float.NEGATIVE_INFINITY
                for (h in 0 until OtakTiruFitur.FITUR_AKSI_LALU) {
                    val v = win.features.getOrElse(histBase + h) { 0f }
                    if (v > bestHistVal) {
                        bestHistVal = v
                        bestHist = h
                    }
                }
                if (bestHist == target) repeatMatch++

                classHist[target]++
                total++
            }
        }

        if (total == 0) return EvalMetrics(0f, 0f, 0f, 0f, 0f)
        val maj = classHist.maxOrNull() ?: 0
        return EvalMetrics(
            benar = correct * 100f / total,
            buta = correctButa * 100f / total,
            ulang = repeatMatch * 100f / total,
            banyak = maj * 100f / total,
            loss = if (lossCount > 0) lossSum / lossCount else 0f
        )
    }
}

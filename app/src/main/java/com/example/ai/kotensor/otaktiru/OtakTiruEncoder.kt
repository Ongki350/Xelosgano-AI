package com.example.ai.kotensor.otaktiru

import android.util.Base64
import io.kotensor.core.Tensor
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Konfigurasi Transformer Encoder multi-head untuk Otak Tiru.
 */
data class EncoderConfig(
    val seqLen: Int = 128,
    val dModel: Int = 64,
    val numLayers: Int = 2,
    val numHeads: Int = 4,
    val dropout: Float = 0.25f,
    val inputDim: Int = OtakTiruFitur.TOTAL_FITUR
) {
    val ffnDim: Int get() = dModel * 4

    companion object {
        fun dariUkuran(ukuran: String): EncoderConfig = when (ukuran.trim().lowercase()) {
            "besar", "large" -> EncoderConfig(seqLen = 128, dModel = 160, numLayers = 4, numHeads = 4, dropout = 0.25f)
            else -> EncoderConfig(seqLen = 128, dModel = 64, numLayers = 2, numHeads = 4, dropout = 0.25f)
        }
    }
}

/**
 * Metadata yang disimpan bersama bobot model di file `.ktn`.
 */
data class KtnMetadata(
    val config: EncoderConfig,
    val accuracy: Float,
    val timestamp: Long,
    val ukuran: String,
    val vocabAksi: List<String>,
    val vocabTujuan: List<String>,
    val sizeBytes: Long
)

private fun initLinearWeightEnc(inDim: Int, outDim: Int, rng: Random = Random.Default): Tensor {
    val std = sqrt(1.0 / inDim.coerceAtLeast(1).toDouble()).toFloat()
    val data = FloatArray(inDim * outDim) {
        (rng.nextFloat() * 2f - 1f) * std
    }
    return Tensor(data, intArrayOf(inDim, outDim)).apply { requiresGrad = true }
}

private fun initBiasEnc(outDim: Int): Tensor =
    Tensor(FloatArray(outDim), intArrayOf(outDim)).apply { requiresGrad = true }

private fun initOnesEnc(dim: Int): Tensor =
    Tensor(FloatArray(dim) { 1f }, intArrayOf(dim)).apply { requiresGrad = true }

/**
 * Tambah bias [outDim] ke tensor [rows, outDim] dengan autograd.
 */
fun addBias(x: Tensor, bias: Tensor): Tensor {
    val dim = bias.data.size
    val rows = x.data.size / dim
    val xData = x.data
    val bData = bias.data
    val outData = FloatArray(xData.size)
    for (r in 0 until rows) {
        val base = r * dim
        for (j in 0 until dim) {
            outData[base + j] = xData[base + j] + bData[j]
        }
    }
    lateinit var out: Tensor
    out = Tensor(
        data = outData,
        shape = x.shape.copyOf(),
        parents = listOf(x, bias),
        backwardOp = {
            val dy = out.grad
            if (x.requiresGrad) {
                val dx = x.grad
                for (i in dx.indices) dx[i] += dy[i]
            }
            if (bias.requiresGrad) {
                val db = bias.grad
                for (r in 0 until rows) {
                    val base = r * dim
                    for (j in 0 until dim) {
                        db[j] += dy[base + j]
                    }
                }
            }
        }
    )
    return out
}

/**
 * LayerNorm berbasis Kotensor Tensor lengkap dengan backward pass.
 */
fun layerNorm(x: Tensor, gamma: Tensor, beta: Tensor, eps: Float = 1e-5f): Tensor {
    val dim = gamma.data.size
    require(dim > 0 && x.data.size % dim == 0) {
        "LayerNorm dimension mismatch: x.size=${x.data.size}, dim=$dim"
    }
    val rows = x.data.size / dim
    val xData = x.data
    val gData = gamma.data
    val bData = beta.data
    val outData = FloatArray(xData.size)
    val xNormArr = FloatArray(xData.size)
    val invStdArr = FloatArray(rows)

    for (r in 0 until rows) {
        val base = r * dim
        var mean = 0f
        for (j in 0 until dim) mean += xData[base + j]
        mean /= dim.toFloat()

        var varSum = 0f
        for (j in 0 until dim) {
            val d = xData[base + j] - mean
            varSum += d * d
        }
        val invStd = 1f / sqrt(varSum / dim.toFloat() + eps)
        invStdArr[r] = invStd

        for (j in 0 until dim) {
            val xn = (xData[base + j] - mean) * invStd
            xNormArr[base + j] = xn
            outData[base + j] = xn * gData[j] + bData[j]
        }
    }

    lateinit var out: Tensor
    out = Tensor(
        data = outData,
        shape = x.shape.copyOf(),
        parents = listOf(x, gamma, beta),
        backwardOp = {
            val dy = out.grad
            val dx = if (x.requiresGrad) x.grad else null
            val dg = if (gamma.requiresGrad) gamma.grad else null
            val db = if (beta.requiresGrad) beta.grad else null

            for (r in 0 until rows) {
                val base = r * dim
                val invStd = invStdArr[r]
                var sumDyG = 0f
                var sumDyGXn = 0f
                if (dx != null) {
                    for (j in 0 until dim) {
                        val dyG = dy[base + j] * gData[j]
                        sumDyG += dyG
                        sumDyGXn += dyG * xNormArr[base + j]
                    }
                    sumDyG /= dim.toFloat()
                    sumDyGXn /= dim.toFloat()
                }
                for (j in 0 until dim) {
                    val g = dy[base + j]
                    val xn = xNormArr[base + j]
                    if (dg != null) dg[j] += g * xn
                    if (db != null) db[j] += g
                    if (dx != null) {
                        dx[base + j] += invStd * (g * gData[j] - sumDyG - xn * sumDyGXn)
                    }
                }
            }
        }
    )
    return out
}

/**
 * GELU (tanh approximation) lengkap dengan backward pass.
 */
fun gelu(x: Tensor): Tensor {
    val c = sqrt(2.0 / PI).toFloat()
    val xData = x.data
    val outData = FloatArray(xData.size)
    val tArr = FloatArray(xData.size)
    val uArr = FloatArray(xData.size)

    for (i in xData.indices) {
        val v = xData[i]
        val u = c * (v + 0.044715f * v * v * v)
        val t = tanh(u.toDouble()).toFloat()
        uArr[i] = u
        tArr[i] = t
        outData[i] = 0.5f * v * (1f + t)
    }

    lateinit var out: Tensor
    out = Tensor(
        data = outData,
        shape = x.shape.copyOf(),
        parents = listOf(x),
        backwardOp = {
            if (x.requiresGrad) {
                val dy = out.grad
                val dx = x.grad
                for (i in xData.indices) {
                    val v = xData[i]
                    val t = tArr[i]
                    val sech2 = 1f - t * t
                    val duDv = c * (1f + 3f * 0.044715f * v * v)
                    val dGelu = 0.5f * (1f + t) + 0.5f * v * sech2 * duDv
                    dx[i] += dy[i] * dGelu
                }
            }
        }
    )
    return out
}

/**
 * Inverted dropout untuk training.
 */
fun dropoutTensor(x: Tensor, rate: Float, training: Boolean, rng: Random = Random.Default): Tensor {
    if (!training || rate <= 0f) return x
    val keepProb = (1f - rate).coerceIn(0.05f, 1f)
    val scale = 1f / keepProb
    val mask = FloatArray(x.data.size) { if (rng.nextFloat() < keepProb) scale else 0f }
    val outData = FloatArray(x.data.size) { x.data[it] * mask[it] }

    lateinit var out: Tensor
    out = Tensor(
        data = outData,
        shape = x.shape.copyOf(),
        parents = listOf(x),
        backwardOp = {
            if (x.requiresGrad) {
                val dy = out.grad
                val dx = x.grad
                for (i in dx.indices) dx[i] += dy[i] * mask[i]
            }
        }
    )
    return out
}

/**
 * Multi-Head Self-Attention NON-CAUSAL (bidirectional) untuk Transformer Encoder.
 */
class EncoderMultiHeadAttention(
    val dModel: Int,
    val numHeads: Int,
    val dropoutRate: Float = 0.25f,
    rng: Random = Random.Default
) {
    val headDim: Int = (dModel / numHeads).coerceAtLeast(1)
    private val scale: Float = 1f / sqrt(headDim.toFloat())

    val wQ: Tensor = initLinearWeightEnc(dModel, dModel, rng)
    val bQ: Tensor = initBiasEnc(dModel)
    val wK: Tensor = initLinearWeightEnc(dModel, dModel, rng)
    val bK: Tensor = initBiasEnc(dModel)
    val wV: Tensor = initLinearWeightEnc(dModel, dModel, rng)
    val bV: Tensor = initBiasEnc(dModel)
    val wO: Tensor = initLinearWeightEnc(dModel, dModel, rng)
    val bO: Tensor = initBiasEnc(dModel)

    fun parameters(): List<Tensor> = listOf(wQ, bQ, wK, bK, wV, bV, wO, bO)

    fun forward(x: Tensor, seqLen: Int, training: Boolean): Tensor {
        val q = addBias(x.matmul(wQ), bQ)
        val k = addBias(x.matmul(wK), bK)
        val v = addBias(x.matmul(wV), bV)
        val attnOut = fullScaledDotProductAttention(q, k, v, seqLen, training)
        return addBias(attnOut.matmul(wO), bO)
    }

    /**
     * Causal attention (persis `torch.triu(torch.ones(t, t), 1)` di `steve12.py`):
     * posisi i hanya memperhatikan posisi 0..i (masa lalu & saat ini).
     */
    private fun fullScaledDotProductAttention(
        q: Tensor,
        k: Tensor,
        v: Tensor,
        seqLen: Int,
        training: Boolean
    ): Tensor {
        val qData = q.data
        val kData = k.data
        val vData = v.data
        val outData = FloatArray(seqLen * dModel)
        val probsAll = FloatArray(numHeads * seqLen * seqLen)
        val scores = FloatArray(seqLen)

        for (h in 0 until numHeads) {
            val hOffset = h * headDim
            val headProbBase = h * seqLen * seqLen

            for (i in 0 until seqLen) {
                val qRowBase = i * dModel + hOffset
                var maxScore = Float.NEGATIVE_INFINITY
                for (j in 0..i) {
                    val kRowBase = j * dModel + hOffset
                    var dot = 0f
                    for (d in 0 until headDim) {
                        dot += qData[qRowBase + d] * kData[kRowBase + d]
                    }
                    val sc = dot * scale
                    scores[j] = sc
                    if (sc > maxScore) maxScore = sc
                }

                var expSum = 0f
                val probRowBase = headProbBase + i * seqLen
                for (j in 0..i) {
                    val e = exp((scores[j] - maxScore).toDouble()).toFloat()
                    probsAll[probRowBase + j] = e
                    expSum += e
                }
                val invSum = 1f / expSum.coerceAtLeast(1e-12f)
                for (j in 0..i) {
                    probsAll[probRowBase + j] *= invSum
                }

                val outRowBase = i * dModel + hOffset
                for (j in 0..i) {
                    val p = probsAll[probRowBase + j]
                    val vRowBase = j * dModel + hOffset
                    for (d in 0 until headDim) {
                        outData[outRowBase + d] += p * vData[vRowBase + d]
                    }
                }
            }
        }

        val attnTensor: Tensor
        lateinit var out: Tensor
        out = Tensor(
            data = outData,
            shape = intArrayOf(seqLen, dModel),
            parents = listOf(q, k, v),
            backwardOp = {
                val dy = out.grad
                val dq = if (q.requiresGrad) q.grad else null
                val dk = if (k.requiresGrad) k.grad else null
                val dv = if (v.requiresGrad) v.grad else null
                val dProbs = FloatArray(seqLen)

                for (h in 0 until numHeads) {
                    val hOffset = h * headDim
                    val headProbBase = h * seqLen * seqLen

                    for (i in 0 until seqLen) {
                        val outRowBase = i * dModel + hOffset
                        val probRowBase = headProbBase + i * seqLen

                        var weightedSum = 0f
                        for (j in 0..i) {
                            val p = probsAll[probRowBase + j]
                            val vRowBase = j * dModel + hOffset
                            var dp = 0f
                            for (d in 0 until headDim) {
                                val g = dy[outRowBase + d]
                                dp += g * vData[vRowBase + d]
                                if (dv != null) dv[vRowBase + d] += p * g
                            }
                            dProbs[j] = dp
                            weightedSum += p * dp
                        }

                        val qRowBase = i * dModel + hOffset
                        for (j in 0..i) {
                            val p = probsAll[probRowBase + j]
                            val dScore = p * (dProbs[j] - weightedSum) * scale
                            val kRowBase = j * dModel + hOffset
                            for (d in 0 until headDim) {
                                if (dq != null) dq[qRowBase + d] += dScore * kData[kRowBase + d]
                                if (dk != null) dk[kRowBase + d] += dScore * qData[qRowBase + d]
                            }
                        }
                    }
                }
            }
        )
        attnTensor = dropoutTensor(out, dropoutRate * 0.5f, training)
        return attnTensor
    }
}

/**
 * Feed-Forward Network dengan aktivasi GELU: D -> D*4 -> GELU -> Dropout -> D.
 */
class EncoderFFN(
    val dModel: Int,
    val ffnDim: Int,
    val dropoutRate: Float = 0.25f,
    rng: Random = Random.Default
) {
    val w1: Tensor = initLinearWeightEnc(dModel, ffnDim, rng)
    val b1: Tensor = initBiasEnc(ffnDim)
    val w2: Tensor = initLinearWeightEnc(ffnDim, dModel, rng)
    val b2: Tensor = initBiasEnc(dModel)

    fun parameters(): List<Tensor> = listOf(w1, b1, w2, b2)

    fun forward(x: Tensor, training: Boolean): Tensor {
        val hidden = dropoutTensor(gelu(addBias(x.matmul(w1), b1)), dropoutRate, training)
        return addBias(hidden.matmul(w2), b2)
    }
}

/**
 * Satu layer Transformer Encoder dengan Pre-LayerNorm (`norm_first = true`).
 */
class EncoderLayer(
    val dModel: Int,
    val numHeads: Int,
    val ffnDim: Int,
    val dropoutRate: Float = 0.25f,
    rng: Random = Random.Default
) {
    val ln1Gamma: Tensor = initOnesEnc(dModel)
    val ln1Beta: Tensor = initBiasEnc(dModel)
    val ln2Gamma: Tensor = initOnesEnc(dModel)
    val ln2Beta: Tensor = initBiasEnc(dModel)

    val attn = EncoderMultiHeadAttention(dModel, numHeads, dropoutRate, rng)
    val ffn = EncoderFFN(dModel, ffnDim, dropoutRate, rng)

    fun parameters(): List<Tensor> =
        listOf(ln1Gamma, ln1Beta, ln2Gamma, ln2Beta) + attn.parameters() + ffn.parameters()

    fun forward(x: Tensor, seqLen: Int, training: Boolean): Tensor {
        val normed1 = layerNorm(x, ln1Gamma, ln1Beta)
        val h = x + dropoutTensor(attn.forward(normed1, seqLen, training), dropoutRate, training)
        val normed2 = layerNorm(h, ln2Gamma, ln2Beta)
        return h + dropoutTensor(ffn.forward(normed2, training), dropoutRate, training)
    }
}

/**
 * Arsitektur lengkap Otak Tiru Transformer Encoder multi-head di atas Kotensor Tensor.
 *
 * Output 6 kepala klasifikasi + 1 kepala reward:
 * - aksi (15), belok (3), tinggi (4), bahan (6), jalan (5), barang (9), reward (1)
 */
class OtakTiruEncoder(
    val config: EncoderConfig = EncoderConfig(),
    seed: Int = 42
) {
    private val rng = Random(seed)

    val inputProj: Tensor = initLinearWeightEnc(config.inputDim, config.dModel, rng)
    val inputBias: Tensor = initBiasEnc(config.dModel)
    val posEmb: Tensor = Tensor(
        data = FloatArray(config.seqLen * config.dModel) { (rng.nextFloat() * 2f - 1f) * 0.02f },
        shape = intArrayOf(config.seqLen, config.dModel)
    ).apply { requiresGrad = true }

    val layers: List<EncoderLayer> = List(config.numLayers) {
        EncoderLayer(config.dModel, config.numHeads, config.ffnDim, config.dropout, rng)
    }

    val finalNormGamma: Tensor = initOnesEnc(config.dModel)
    val finalNormBeta: Tensor = initBiasEnc(config.dModel)

    // Multi-head outputs
    val headAksiW: Tensor = initLinearWeightEnc(config.dModel, HEAD_SIZES.getValue("aksi"), rng)
    val headAksiB: Tensor = initBiasEnc(HEAD_SIZES.getValue("aksi"))

    val headBelokW: Tensor = initLinearWeightEnc(config.dModel, HEAD_SIZES.getValue("belok"), rng)
    val headBelokB: Tensor = initBiasEnc(HEAD_SIZES.getValue("belok"))

    val headTinggiW: Tensor = initLinearWeightEnc(config.dModel, HEAD_SIZES.getValue("tinggi"), rng)
    val headTinggiB: Tensor = initBiasEnc(HEAD_SIZES.getValue("tinggi"))

    val headBahanW: Tensor = initLinearWeightEnc(config.dModel, HEAD_SIZES.getValue("bahan"), rng)
    val headBahanB: Tensor = initBiasEnc(HEAD_SIZES.getValue("bahan"))

    val headJalanW: Tensor = initLinearWeightEnc(config.dModel, HEAD_SIZES.getValue("jalan"), rng)
    val headJalanB: Tensor = initBiasEnc(HEAD_SIZES.getValue("jalan"))

    val headBarangW: Tensor = initLinearWeightEnc(config.dModel, HEAD_SIZES.getValue("barang"), rng)
    val headBarangB: Tensor = initBiasEnc(HEAD_SIZES.getValue("barang"))

    val headRewardW: Tensor = initLinearWeightEnc(config.dModel, HEAD_SIZES.getValue("reward"), rng)
    val headRewardB: Tensor = initBiasEnc(HEAD_SIZES.getValue("reward"))

    fun parameters(): List<Tensor> {
        val list = ArrayList<Tensor>()
        list.add(inputProj)
        list.add(inputBias)
        list.add(posEmb)
        for (layer in layers) list.addAll(layer.parameters())
        list.add(finalNormGamma)
        list.add(finalNormBeta)
        list.addAll(
            listOf(
                headAksiW, headAksiB,
                headBelokW, headBelokB,
                headTinggiW, headTinggiB,
                headBahanW, headBahanB,
                headJalanW, headJalanB,
                headBarangW, headBarangB,
                headRewardW, headRewardB
            )
        )
        return list
    }

    /**
     * Daftar parameter 2D yang menerima weight decay AdamW.
     */
    fun weightDecayParameters(): List<Tensor> = parameters().filter { it.shape.size == 2 }

    fun totalParameterCount(): Int = parameters().sumOf { it.data.size }

    /**
     * Nolkan bobot proyeksi masuk untuk kolom fitur yang tidak pernah berisi data / dimatikan
     * (persis `simpan["masuk.weight"][:, mati] = 0` di `latih_transformer_termux.py`).
     * `inputProj` berbentuk [inputDim, dModel].
     */
    fun applyInputMask(mati: BooleanArray) {
        val dModel = config.dModel
        val wData = inputProj.data
        val limit = minOf(mati.size, config.inputDim)
        for (feat in 0 until limit) {
            if (!mati[feat]) continue
            val row = feat * dModel
            for (d in 0 until dModel) {
                wData[row + d] = 0f
            }
        }
    }

    /**
     * Tambah positional encoding slice [0..seqLen] ke tensor [seqLen, dModel].
     */
    private fun addPositionalEncoding(x: Tensor, seqLen: Int): Tensor {
        val dim = config.dModel
        val posData = posEmb.data
        val xData = x.data
        val outData = FloatArray(seqLen * dim)
        for (t in 0 until seqLen) {
            val row = t * dim
            val posRow = (t % config.seqLen) * dim
            for (d in 0 until dim) {
                outData[row + d] = xData[row + d] + posData[posRow + d]
            }
        }
        lateinit var out: Tensor
        out = Tensor(
            data = outData,
            shape = intArrayOf(seqLen, dim),
            parents = listOf(x, posEmb),
            backwardOp = {
                val dy = out.grad
                if (x.requiresGrad) {
                    val dx = x.grad
                    for (i in dx.indices) dx[i] += dy[i]
                }
                if (posEmb.requiresGrad) {
                    val dp = posEmb.grad
                    for (t in 0 until seqLen) {
                        val row = t * dim
                        val posRow = (t % config.seqLen) * dim
                        for (d in 0 until dim) {
                            dp[posRow + d] += dy[row + d]
                        }
                    }
                }
            }
        )
        return out
    }

    /**
     * Forward pass dengan Kotensor Tensor untuk autograd training.
     * Input shape: [seqLen, 687].
     */
    fun forwardTensors(input: Tensor, seqLen: Int, training: Boolean = true): Map<String, Tensor> {
        var h = addBias(input.matmul(inputProj), inputBias)
        h = addPositionalEncoding(h, seqLen)
        h = dropoutTensor(h, config.dropout, training)
        for (layer in layers) {
            h = layer.forward(h, seqLen, training)
        }
        h = layerNorm(h, finalNormGamma, finalNormBeta)
        return mapOf(
            "aksi" to addBias(h.matmul(headAksiW), headAksiB),
            "belok" to addBias(h.matmul(headBelokW), headBelokB),
            "tinggi" to addBias(h.matmul(headTinggiW), headTinggiB),
            "bahan" to addBias(h.matmul(headBahanW), headBahanB),
            "jalan" to addBias(h.matmul(headJalanW), headJalanB),
            "barang" to addBias(h.matmul(headBarangW), headBarangB),
            "reward" to addBias(h.matmul(headRewardW), headRewardB)
        )
    }

    /**
     * Forward pass numerik untuk inference (batch=1 atau batch=N) dan evaluasi.
     */
    fun forward(
        x: FloatArray,
        batchSize: Int = 1,
        seqLen: Int = config.seqLen,
        training: Boolean = false
    ): Map<String, FloatArray> {
        val safeBatch = batchSize.coerceAtLeast(1)
        val safeSeqLen = seqLen.coerceIn(1, config.seqLen)
        val stepSize = safeSeqLen * config.inputDim
        val hasil = LinkedHashMap<String, FloatArray>(HEAD_SIZES.size)
        for ((name, classes) in HEAD_SIZES) {
            hasil[name] = FloatArray(safeBatch * safeSeqLen * classes)
        }

        for (b in 0 until safeBatch) {
            val slice = FloatArray(stepSize)
            val srcOffset = b * stepSize
            if (srcOffset < x.size) {
                System.arraycopy(x, srcOffset, slice, 0, minOf(stepSize, x.size - srcOffset))
            }
            val inputTensor = Tensor(slice, intArrayOf(safeSeqLen, config.inputDim))
            val outTensors = forwardTensors(inputTensor, safeSeqLen, training = training)
            for ((name, classes) in HEAD_SIZES) {
                val arr = outTensors.getValue(name).data
                val dst = hasil.getValue(name)
                System.arraycopy(arr, 0, dst, b * safeSeqLen * classes, minOf(arr.size, safeSeqLen * classes))
            }
        }
        return hasil
    }

    /**
     * Simpan model ke format `.ktn` (JSON metadata + binary float32 little-endian base64).
     */
    fun saveKtn(
        file: File,
        accuracy: Float = 0f,
        ukuran: String = if (config.dModel >= 128) "besar" else "kecil"
    ): Long {
        file.parentFile?.mkdirs()
        val params = parameters()
        val totalFloats = params.sumOf { it.data.size }
        val buf = ByteBuffer.allocate(totalFloats * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (p in params) {
            for (v in p.data) {
                buf.putFloat(if (v.isFinite()) v else 0f)
            }
        }
        val weightsB64 = Base64.encodeToString(buf.array(), Base64.NO_WRAP)

        val root = JSONObject().apply {
            put("format", "kotensor_otak_tiru_ktn_v1")
            put("L", config.seqLen)
            put("D", config.dModel)
            put("layers", config.numLayers)
            put("heads", config.numHeads)
            put("dropout", config.dropout.toDouble())
            put("inputDim", config.inputDim)
            put("ukuran", ukuran)
            put("accuracy", accuracy.toDouble())
            put("timestamp", System.currentTimeMillis())
            put("weightsCount", totalFloats)
            put("vocabAksi", JSONArray(OtakTiruFitur.TIRU_AKSI))
            put("vocabTujuan", JSONArray(OtakTiruFitur.TUJUAN))
            put("weightsBase64", weightsB64)
        }

        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(root.toString(), Charsets.UTF_8)
        if (file.exists()) file.delete()
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
        return file.length()
    }

    companion object {
        val HEAD_SIZES: Map<String, Int> = linkedMapOf(
            "aksi" to OtakTiruFitur.TIRU_AKSI.size, // 15
            "belok" to 3,
            "tinggi" to 4,
            "bahan" to 6, // 5 bahan + lainnya
            "jalan" to 5,
            "barang" to 9,
            "reward" to 1
        )

        /**
         * Muat model `.ktn` dan kembalikan encoder + metadata.
         */
        fun loadKtn(file: File): Pair<OtakTiruEncoder, KtnMetadata> {
            val text = file.readText(Charsets.UTF_8)
            val root = JSONObject(text)
            val config = EncoderConfig(
                seqLen = root.optInt("L", 128).coerceAtLeast(1),
                dModel = root.optInt("D", 64).coerceAtLeast(8),
                numLayers = root.optInt("layers", 2).coerceAtLeast(1),
                numHeads = root.optInt("heads", 4).coerceAtLeast(1),
                dropout = root.optDouble("dropout", 0.25).toFloat(),
                inputDim = root.optInt("inputDim", OtakTiruFitur.TOTAL_FITUR)
            )
            val encoder = OtakTiruEncoder(config)
            val weightsB64 = root.getString("weightsBase64")
            val rawBytes = Base64.decode(weightsB64, Base64.DEFAULT)
            val buf = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)

            for (p in encoder.parameters()) {
                val arr = p.data
                for (i in arr.indices) {
                    if (buf.remaining() >= 4) {
                        arr[i] = buf.float
                    }
                }
            }

            val aksiArr = root.optJSONArray("vocabAksi")
            val vocabAksi = if (aksiArr != null) {
                List(aksiArr.length()) { aksiArr.optString(it) }
            } else {
                OtakTiruFitur.TIRU_AKSI
            }
            val tujuanArr = root.optJSONArray("vocabTujuan")
            val vocabTujuan = if (tujuanArr != null) {
                List(tujuanArr.length()) { tujuanArr.optString(it) }
            } else {
                OtakTiruFitur.TUJUAN
            }

            val meta = KtnMetadata(
                config = config,
                accuracy = root.optDouble("accuracy", 0.0).toFloat(),
                timestamp = root.optLong("timestamp", file.lastModified()),
                ukuran = root.optString("ukuran", if (config.dModel >= 128) "besar" else "kecil"),
                vocabAksi = vocabAksi,
                vocabTujuan = vocabTujuan,
                sizeBytes = file.length()
            )
            return encoder to meta
        }

        /**
         * Hitung Weighted Cross-Entropy Loss dengan `ignore_index = -100` dan RL reward weighting:
         * `w_t = 1 + bobotReward * (reward_t / 1000)`, lalu hasil akhir dikalikan `headWeight`
         * (tidak boleh membatalkan `headWeight` di pembilang & penyebut).
         */
        fun weightedCrossEntropyLoss(
            logits: Tensor,
            targets: IntArray,
            rewards: IntArray,
            headWeight: Float = 1.0f,
            bobotReward: Float = 2.0f
        ): Pair<Tensor, Float> {
            val numClasses = logits.shape[1]
            val seqLen = logits.shape[0]
            val lData = logits.data
            val probs = FloatArray(lData.size)
            val weights = FloatArray(seqLen)

            var totalWeight = 0f
            var lossSum = 0f

            for (t in 0 until seqLen) {
                val target = targets.getOrElse(t) { -100 }
                if (target < 0 || target >= numClasses) continue
                val r = (rewards.getOrElse(t) { 0 }).coerceIn(0, 1000)
                val w = 1f + bobotReward * (r / 1000f)
                weights[t] = w
                totalWeight += w

                val base = t * numClasses
                var maxLogit = Float.NEGATIVE_INFINITY
                for (c in 0 until numClasses) {
                    val v = lData[base + c]
                    if (v > maxLogit) maxLogit = v
                }
                var sumExp = 0f
                for (c in 0 until numClasses) {
                    val e = exp((lData[base + c] - maxLogit).toDouble()).toFloat()
                    probs[base + c] = e
                    sumExp += e
                }
                val invSum = 1f / sumExp.coerceAtLeast(1e-12f)
                for (c in 0 until numClasses) {
                    probs[base + c] *= invSum
                }
                val pTarget = probs[base + target].coerceAtLeast(1e-7f)
                lossSum += -w * ln(pTarget.toDouble()).toFloat()
            }

            if (totalWeight <= 0f) {
                return Tensor(floatArrayOf(0f), intArrayOf(1)) to 0f
            }

            val meanLoss = (lossSum / totalWeight) * headWeight
            lateinit var out: Tensor
            out = Tensor(
                data = floatArrayOf(meanLoss),
                shape = intArrayOf(1),
                parents = listOf(logits),
                backwardOp = {
                    if (logits.requiresGrad) {
                        val upGrad = out.grad[0]
                        val dLogits = logits.grad
                        val invW = (upGrad * headWeight) / totalWeight
                        for (t in 0 until seqLen) {
                            val w = weights[t]
                            if (w <= 0f) continue
                            val target = targets[t]
                            val base = t * numClasses
                            for (c in 0 until numClasses) {
                                val g = probs[base + c] - if (c == target) 1f else 0f
                                dLogits[base + c] += g * w * invW
                            }
                        }
                    }
                }
            )
            return out to meanLoss
        }

        /**
         * Reward regression MSE loss (reward dinormalisasi 0..1).
         */
        fun rewardMseLoss(pred: Tensor, rewards: IntArray, validLen: Int, weight: Float = 0.1f): Tensor {
            val pData = pred.data
            val n = minOf(validLen, pData.size).coerceAtLeast(1)
            var sumSq = 0f
            for (t in 0 until n) {
                val target = (rewards.getOrElse(t) { 0 }.coerceIn(0, 1000)) / 1000f
                val diff = pData[t] - target
                sumSq += diff * diff
            }
            val lossVal = weight * (sumSq / n.toFloat())
            lateinit var out: Tensor
            out = Tensor(
                data = floatArrayOf(lossVal),
                shape = intArrayOf(1),
                parents = listOf(pred),
                backwardOp = {
                    if (pred.requiresGrad) {
                        val up = out.grad[0] * weight * (2f / n.toFloat())
                        val dp = pred.grad
                        for (t in 0 until n) {
                            val target = (rewards.getOrElse(t) { 0 }.coerceIn(0, 1000)) / 1000f
                            dp[t] += (pData[t] - target) * up
                        }
                    }
                }
            )
            return out
        }

        fun argmaxRow(data: FloatArray, row: Int, numClasses: Int): Int {
            val base = row * numClasses
            var bestIdx = 0
            var bestVal = Float.NEGATIVE_INFINITY
            for (c in 0 until numClasses) {
                val v = data.getOrElse(base + c) { Float.NEGATIVE_INFINITY }
                if (v > bestVal) {
                    bestVal = v
                    bestIdx = c
                }
            }
            return bestIdx
        }

        fun softmaxConfidence(data: FloatArray, row: Int, numClasses: Int): Float {
            val base = row * numClasses
            var maxV = Float.NEGATIVE_INFINITY
            for (c in 0 until numClasses) {
                val v = data.getOrElse(base + c) { Float.NEGATIVE_INFINITY }
                if (v > maxV) maxV = v
            }
            var sum = 0f
            for (c in 0 until numClasses) {
                sum += exp((data.getOrElse(base + c) { maxV } - maxV).toDouble()).toFloat()
            }
            return if (sum > 0f) 1f / sum else 0f
        }
    }
}

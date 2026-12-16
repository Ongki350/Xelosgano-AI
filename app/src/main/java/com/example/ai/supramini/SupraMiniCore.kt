package com.example.ai.supramini

import io.kotensor.core.Tensor
import io.kotensor.core.Tokenizer
import io.kotensor.core.crossEntropyLoss
import io.kotensor.core.noGrad
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Konfigurasi arsitektur Supra Mini v5 (Mini Llama) untuk perangkat Android.
 */
data class SupraConfig(
    val vocabSize: Int = 1024,
    val hiddenSize: Int = 192,
    val intermediateSize: Int = 512,
    val numLayers: Int = 8,
    val numHeads: Int = 4,
    val numKvHeads: Int = 4,
    val maxPos: Int = 512,
    val ropeTheta: Float = 10000.0f
) {
    companion object {
        const val MAX_MOBILE_VOCAB_SIZE = 4096
        const val MAX_MOBILE_HIDDEN_SIZE = 512

        /**
         * Membangun SupraConfig yang aman untuk RAM HP dari hyperparameter UI.
         */
        fun forMobile(
            vocabSize: Int,
            hiddenSize: Int,
            numLayers: Int,
            maxPos: Int = 512,
            ropeTheta: Float = 10000.0f
        ): SupraConfig {
            val safeVocab = vocabSize.coerceIn(2, MAX_MOBILE_VOCAB_SIZE)
            val alignedHidden = ((hiddenSize.coerceIn(32, MAX_MOBILE_HIDDEN_SIZE)) / 2) * 2
            val safeLayers = numLayers.coerceIn(1, 12)
            val validHeads = listOf(4, 2, 1).firstOrNull {
                alignedHidden % it == 0 && (alignedHidden / it) % 2 == 0
            } ?: 1
            val intermediate = if (alignedHidden == 192) {
                512
            } else {
                (((alignedHidden * 8) / 3 + 31) / 32) * 32
            }.coerceAtLeast(64)

            return SupraConfig(
                vocabSize = safeVocab,
                hiddenSize = alignedHidden,
                intermediateSize = intermediate,
                numLayers = safeLayers,
                numHeads = validHeads,
                numKvHeads = validHeads,
                maxPos = maxPos.coerceIn(32, 1024),
                ropeTheta = ropeTheta
            )
        }
    }
}

/**
 * RMSNorm berbasis Kotensor Tensor lengkap dengan backward pass (autograd).
 */
fun rmsNorm(x: Tensor, weight: Tensor, eps: Float = 1e-6f): Tensor {
    val dim = weight.data.size
    require(dim > 0 && x.data.size % dim == 0) {
        "RMSNorm dimension mismatch: x.size=${x.data.size}, weight.size=$dim"
    }
    val rows = x.data.size / dim
    val xData = x.data
    val wData = weight.data
    val outData = FloatArray(xData.size)
    val invRmsPerRow = FloatArray(rows)

    for (r in 0 until rows) {
        val base = r * dim
        var sqSum = 0f
        for (j in 0 until dim) {
            val v = xData[base + j]
            sqSum += v * v
        }
        val invRms = 1f / sqrt(sqSum / dim.toFloat() + eps)
        invRmsPerRow[r] = invRms
        for (j in 0 until dim) {
            outData[base + j] = xData[base + j] * invRms * wData[j]
        }
    }

    lateinit var out: Tensor
    out = Tensor(
        data = outData,
        shape = x.shape.copyOf(),
        parents = listOf(x, weight),
        backwardOp = {
            val dy = out.grad
            val xGrad = if (x.requiresGrad) x.grad else null
            val wGrad = if (weight.requiresGrad) weight.grad else null

            for (r in 0 until rows) {
                val base = r * dim
                val invRms = invRmsPerRow[r]
                var meanDyWNorm = 0f
                if (xGrad != null) {
                    var dot = 0f
                    for (j in 0 until dim) {
                        val xNorm = xData[base + j] * invRms
                        dot += dy[base + j] * wData[j] * xNorm
                    }
                    meanDyWNorm = dot / dim.toFloat()
                }

                for (j in 0 until dim) {
                    val xNorm = xData[base + j] * invRms
                    val g = dy[base + j]
                    if (wGrad != null) {
                        wGrad[j] += g * xNorm
                    }
                    if (xGrad != null) {
                        xGrad[base + j] += invRms * (g * wData[j] - xNorm * meanDyWNorm)
                    }
                }
            }
        }
    )
    return out
}

/**
 * Precompute tabel cos dan sin Rotary Position Embedding (RoPE) untuk posisi 0 until maxPos.
 * Shape output: Pair(cos[maxPos, dim/2], sin[maxPos, dim/2]).
 */
fun precomputeRope(dim: Int, maxPos: Int, theta: Float = 10000.0f): Pair<Tensor, Tensor> {
    val halfDim = (dim / 2).coerceAtLeast(1)
    val safeMaxPos = maxPos.coerceAtLeast(1)
    val cosData = FloatArray(safeMaxPos * halfDim)
    val sinData = FloatArray(safeMaxPos * halfDim)

    val invFreq = FloatArray(halfDim) { pairIdx ->
        1.0f / theta.toDouble().pow((2.0 * pairIdx) / dim.coerceAtLeast(2).toDouble()).toFloat()
    }

    for (pos in 0 until safeMaxPos) {
        val rowOffset = pos * halfDim
        for (j in 0 until halfDim) {
            val angle = pos.toFloat() * invFreq[j]
            cosData[rowOffset + j] = cos(angle.toDouble()).toFloat()
            sinData[rowOffset + j] = sin(angle.toDouble()).toFloat()
        }
    }

    val shape = intArrayOf(safeMaxPos, halfDim)
    return Pair(Tensor(cosData, shape), Tensor(sinData, shape))
}

/**
 * Menerapkan RoPE pada tensor Q atau K berbentuk [seqLen, totalDim] (autograd-ready).
 */
fun applyRope(x: Tensor, cos: Tensor, sin: Tensor): Tensor = applyRopeAt(x, cos, sin, posOffset = 0)

fun applyRopeAt(x: Tensor, cos: Tensor, sin: Tensor, posOffset: Int = 0): Tensor {
    val halfDim = cos.shape[1]
    val headDim = halfDim * 2
    val seqLen = x.shape[0]
    val totalDim = x.data.size / seqLen.coerceAtLeast(1)
    val nHeads = (totalDim / headDim).coerceAtLeast(1)
    val maxPos = cos.shape[0]

    val xData = x.data
    val cosData = cos.data
    val sinData = sin.data
    val outData = FloatArray(xData.size)

    for (t in 0 until seqLen) {
        val pos = (posOffset + t) % maxPos
        val ropeBase = pos * halfDim
        val rowBase = t * totalDim
        for (h in 0 until nHeads) {
            val headBase = rowBase + h * headDim
            for (j in 0 until halfDim) {
                val i0 = headBase + 2 * j
                val i1 = i0 + 1
                val x0 = xData[i0]
                val x1 = xData[i1]
                val c = cosData[ropeBase + j]
                val s = sinData[ropeBase + j]
                outData[i0] = x0 * c - x1 * s
                outData[i1] = x0 * s + x1 * c
            }
        }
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
                for (t in 0 until seqLen) {
                    val pos = (posOffset + t) % maxPos
                    val ropeBase = pos * halfDim
                    val rowBase = t * totalDim
                    for (h in 0 until nHeads) {
                        val headBase = rowBase + h * headDim
                        for (j in 0 until halfDim) {
                            val i0 = headBase + 2 * j
                            val i1 = i0 + 1
                            val dy0 = dy[i0]
                            val dy1 = dy[i1]
                            val c = cosData[ropeBase + j]
                            val s = sinData[ropeBase + j]
                            dx[i0] += dy0 * c + dy1 * s
                            dx[i1] += -dy0 * s + dy1 * c
                        }
                    }
                }
            }
        }
    )
    return out
}

/**
 * Multi-Head / Grouped-Query Self-Attention dengan RoPE dan Causal Scaled Dot-Product Attention.
 */
class Attention(
    val hidden: Int,
    val nHeads: Int,
    val nKvHeads: Int,
    val maxPos: Int = 512,
    val ropeTheta: Float = 10000.0f
) {
    val headDim: Int = (hidden / nHeads).coerceAtLeast(2)
    val kvDim: Int = nKvHeads * headDim
    private val kvGroupSize: Int = (nHeads / nKvHeads).coerceAtLeast(1)
    private val scale: Float = 1.0f / sqrt(headDim.toFloat())

    val wQ: Tensor = initLinearWeight(hidden, hidden)
    val wK: Tensor = initLinearWeight(hidden, kvDim)
    val wV: Tensor = initLinearWeight(hidden, kvDim)
    val wO: Tensor = initLinearWeight(hidden, hidden)

    private val ropeTables: Pair<Tensor, Tensor> = precomputeRope(headDim, maxPos, ropeTheta)

    fun parameters(): List<Tensor> = listOf(wQ, wK, wV, wO)

    fun forward(x: Tensor, posOffset: Int = 0): Tensor {
        val seqLen = x.shape[0]
        val q = applyRopeAt(x.matmul(wQ), ropeTables.first, ropeTables.second, posOffset)
        val k = applyRopeAt(x.matmul(wK), ropeTables.first, ropeTables.second, posOffset)
        val v = x.matmul(wV)
        val attnOut = causalScaledDotProductAttention(q, k, v, seqLen)
        return attnOut.matmul(wO)
    }

    private fun causalScaledDotProductAttention(
        q: Tensor,
        k: Tensor,
        v: Tensor,
        seqLen: Int
    ): Tensor {
        val qData = q.data
        val kData = k.data
        val vData = v.data
        val outData = FloatArray(seqLen * hidden)
        val probsAll = FloatArray(nHeads * seqLen * seqLen)
        val scores = FloatArray(seqLen)

        for (h in 0 until nHeads) {
            val kvH = h / kvGroupSize
            val qHeadOffset = h * headDim
            val kvHeadOffset = kvH * headDim
            val headProbBase = h * seqLen * seqLen

            for (i in 0 until seqLen) {
                val qRowBase = i * hidden + qHeadOffset
                var maxScore = Float.NEGATIVE_INFINITY
                for (j in 0..i) {
                    val kRowBase = j * kvDim + kvHeadOffset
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
                val invSum = 1.0f / expSum.coerceAtLeast(1e-12f)
                for (j in 0..i) {
                    probsAll[probRowBase + j] *= invSum
                }

                val outRowBase = i * hidden + qHeadOffset
                for (j in 0..i) {
                    val p = probsAll[probRowBase + j]
                    val vRowBase = j * kvDim + kvHeadOffset
                    for (d in 0 until headDim) {
                        outData[outRowBase + d] += p * vData[vRowBase + d]
                    }
                }
            }
        }

        lateinit var out: Tensor
        out = Tensor(
            data = outData,
            shape = intArrayOf(seqLen, hidden),
            parents = listOf(q, k, v),
            backwardOp = {
                val dy = out.grad
                val dq = if (q.requiresGrad) q.grad else null
                val dk = if (k.requiresGrad) k.grad else null
                val dv = if (v.requiresGrad) v.grad else null
                val dProbs = FloatArray(seqLen)

                for (h in 0 until nHeads) {
                    val kvH = h / kvGroupSize
                    val qHeadOffset = h * headDim
                    val kvHeadOffset = kvH * headDim
                    val headProbBase = h * seqLen * seqLen

                    for (i in 0 until seqLen) {
                        val outRowBase = i * hidden + qHeadOffset
                        val probRowBase = headProbBase + i * seqLen

                        var weightedSum = 0f
                        for (j in 0..i) {
                            val p = probsAll[probRowBase + j]
                            val vRowBase = j * kvDim + kvHeadOffset
                            var dp = 0f
                            for (d in 0 until headDim) {
                                val g = dy[outRowBase + d]
                                dp += g * vData[vRowBase + d]
                                if (dv != null) {
                                    dv[vRowBase + d] += p * g
                                }
                            }
                            dProbs[j] = dp
                            weightedSum += p * dp
                        }

                        val qRowBase = i * hidden + qHeadOffset
                        for (j in 0..i) {
                            val p = probsAll[probRowBase + j]
                            val dScore = p * (dProbs[j] - weightedSum) * scale
                            val kRowBase = j * kvDim + kvHeadOffset
                            for (d in 0 until headDim) {
                                if (dq != null) {
                                    dq[qRowBase + d] += dScore * kData[kRowBase + d]
                                }
                                if (dk != null) {
                                    dk[kRowBase + d] += dScore * qData[qRowBase + d]
                                }
                            }
                        }
                    }
                }
            }
        )
        return out
    }
}

/**
 * SwiGLU Feed-Forward Network: down(silu(gate(x)) * up(x)).
 */
class MLP(
    val hidden: Int,
    val inter: Int
) {
    val wGate: Tensor = initLinearWeight(hidden, inter)
    val wUp: Tensor = initLinearWeight(hidden, inter)
    val wDown: Tensor = initLinearWeight(inter, hidden)

    fun parameters(): List<Tensor> = listOf(wGate, wUp, wDown)

    fun forward(x: Tensor): Tensor {
        val gate = x.matmul(wGate).silu()
        val up = x.matmul(wUp)
        return (gate * up).matmul(wDown)
    }
}

/**
 * Satu Transformer Block arsitektur Supra Mini v5: Pre-RMSNorm + Attention + Residual + Pre-RMSNorm + SwiGLU MLP + Residual.
 */
class Block(
    val hidden: Int,
    val nHeads: Int,
    val nKvHeads: Int,
    val inter: Int,
    val maxPos: Int = 512,
    val ropeTheta: Float = 10000.0f
) {
    val attnNorm: Tensor = Tensor(FloatArray(hidden) { 1.0f }, intArrayOf(hidden)).apply {
        requiresGrad = true
    }
    val mlpNorm: Tensor = Tensor(FloatArray(hidden) { 1.0f }, intArrayOf(hidden)).apply {
        requiresGrad = true
    }
    val attn: Attention = Attention(hidden, nHeads, nKvHeads, maxPos, ropeTheta)
    val mlp: MLP = MLP(hidden, inter)

    fun parameters(): List<Tensor> = listOf(attnNorm, mlpNorm) + attn.parameters() + mlp.parameters()

    fun forward(x: Tensor, posOffset: Int = 0): Tensor {
        val h = x + attn.forward(rmsNorm(x, attnNorm), posOffset)
        return h + mlp.forward(rmsNorm(h, mlpNorm))
    }
}

/**
 * Model utama Supra Mini v5 (Mini Llama) berbasis Kotensor Tensor.
 */
class SupraMiniModel(val config: SupraConfig) {
    val tokEmb: Tensor = Tensor(
        data = FloatArray(config.vocabSize * config.hiddenSize) {
            (Random.nextFloat() * 2f - 1f) * 0.02f
        },
        shape = intArrayOf(config.vocabSize, config.hiddenSize)
    ).apply { requiresGrad = true }

    val blocks: List<Block> = List(config.numLayers) {
        Block(
            hidden = config.hiddenSize,
            nHeads = config.numHeads,
            nKvHeads = config.numKvHeads,
            inter = config.intermediateSize,
            maxPos = config.maxPos,
            ropeTheta = config.ropeTheta
        )
    }

    val finalNorm: Tensor = Tensor(
        data = FloatArray(config.hiddenSize) { 1.0f },
        shape = intArrayOf(config.hiddenSize)
    ).apply { requiresGrad = true }

    val lmHead: Tensor = initLinearWeight(config.hiddenSize, config.vocabSize)

    fun parameters(): List<Tensor> {
        val params = ArrayList<Tensor>(3 + blocks.size * 8)
        params.add(tokEmb)
        for (block in blocks) {
            params.addAll(block.parameters())
        }
        params.add(finalNorm)
        params.add(lmHead)
        return params
    }

    private fun embedTokens(tokenIds: IntArray): Tensor {
        val seqLen = tokenIds.size
        val dim = config.hiddenSize
        val embData = tokEmb.data
        val outData = FloatArray(seqLen * dim)
        val clampedIds = IntArray(seqLen)

        for (t in 0 until seqLen) {
            val id = tokenIds[t].coerceIn(0, config.vocabSize - 1)
            clampedIds[t] = id
            System.arraycopy(embData, id * dim, outData, t * dim, dim)
        }

        lateinit var out: Tensor
        out = Tensor(
            data = outData,
            shape = intArrayOf(seqLen, dim),
            parents = listOf(tokEmb),
            backwardOp = {
                if (tokEmb.requiresGrad) {
                    val dy = out.grad
                    val dEmb = tokEmb.grad
                    for (t in 0 until seqLen) {
                        val embBase = clampedIds[t] * dim
                        val gradBase = t * dim
                        for (d in 0 until dim) {
                            dEmb[embBase + d] += dy[gradBase + d]
                        }
                    }
                }
            }
        )
        return out
    }

    private fun forwardSequence(tokenIds: IntArray, posOffset: Int = 0): Tensor {
        var h = embedTokens(tokenIds)
        for (block in blocks) {
            h = block.forward(h, posOffset)
        }
        h = rmsNorm(h, finalNorm)
        return h.matmul(lmHead)
    }

    /**
     * Forward pass untuk training & evaluasi: menerima inputIds ([batchSize, seqLen] atau [seqLen])
     * dan opsional labels, lalu mengembalikan Pair(logits, lossFloat?).
     */
    fun forward(inputIds: Tensor, labels: Tensor? = null): Pair<Tensor, Float?> {
        val logits = computeLogits(inputIds)
        val lossValue = if (labels != null) {
            crossEntropyLoss(logits, labels).data[0]
        } else {
            null
        }
        return Pair(logits, lossValue)
    }

    /**
     * Forward pass yang mengembalikan Tensor loss agar dapat menjalankan `loss.backward()` dan `AdamW.step()`.
     */
    fun forwardTrainStep(inputIds: Tensor, labels: Tensor): Pair<Tensor, Tensor> {
        val logits = computeLogits(inputIds)
        val lossTensor = crossEntropyLoss(logits, labels)
        return Pair(logits, lossTensor)
    }

    private fun computeLogits(inputIds: Tensor): Tensor {
        val shape = inputIds.shape
        if (shape.size <= 1) {
            val ids = IntArray(inputIds.data.size) { i ->
                inputIds.data[i].toInt().coerceIn(0, config.vocabSize - 1)
            }
            return forwardSequence(ids)
        }

        val batchSize = shape[0].coerceAtLeast(1)
        val seqLen = (inputIds.data.size / batchSize).coerceAtLeast(1)
        if (batchSize == 1) {
            val ids = IntArray(seqLen) { i ->
                inputIds.data[i].toInt().coerceIn(0, config.vocabSize - 1)
            }
            return forwardSequence(ids)
        }

        val vocabSize = config.vocabSize
        val totalTokens = batchSize * seqLen
        val batchLogits = ArrayList<Tensor>(batchSize)
        val concatData = FloatArray(totalTokens * vocabSize)
        val stride = seqLen * vocabSize

        for (b in 0 until batchSize) {
            val offset = b * seqLen
            val ids = IntArray(seqLen) { t ->
                inputIds.data[offset + t].toInt().coerceIn(0, vocabSize - 1)
            }
            val bLogits = forwardSequence(ids)
            batchLogits.add(bLogits)
            System.arraycopy(bLogits.data, 0, concatData, b * stride, stride)
        }

        lateinit var combined: Tensor
        combined = Tensor(
            data = concatData,
            shape = intArrayOf(totalTokens, vocabSize),
            parents = batchLogits,
            backwardOp = {
                val dy = combined.grad
                for (b in 0 until batchSize) {
                    val child = batchLogits[b]
                    if (child.requiresGrad) {
                        val cGrad = child.grad
                        val base = b * stride
                        for (i in 0 until stride) {
                            cGrad[i] += dy[base + i]
                        }
                    }
                }
            }
        )
        return combined
    }

    /**
     * Sampling next-token untuk generasi teks streaming (tanpa membangun graf autograd).
     */
    fun generateStream(
        prompt: String,
        tokenizer: Tokenizer,
        maxTokens: Int = 128,
        temperature: Float = 0.8f,
        topK: Int = 40,
        isCancelled: () -> Boolean = { false },
        onUpdate: (generatedText: String, tokensGenerated: Int, tokensPerSecond: Float) -> Unit
    ): SupraGenerationResult {
        val promptIds = tokenizer.encode(prompt).let { encoded ->
            if (encoded.isEmpty()) intArrayOf(0) else encoded
        }
        val contextIds = ArrayList<Int>(promptIds.size + maxTokens)
        val keepPrompt = promptIds.takeLast((config.maxPos - 1).coerceAtLeast(1))
        for (id in keepPrompt) {
            contextIds.add(id.coerceIn(0, config.vocabSize - 1))
        }

        val generatedIds = ArrayList<Int>(maxTokens)
        val startMs = System.currentTimeMillis()
        var lastText = ""

        noGrad {
            for (step in 0 until maxTokens) {
                if (isCancelled()) break
                val windowStart = (contextIds.size - config.maxPos).coerceAtLeast(0)
                val window = IntArray(contextIds.size - windowStart) { idx ->
                    contextIds[windowStart + idx]
                }
                val logits = forwardSequence(window)
                val lastRowStart = (window.size - 1) * config.vocabSize
                val nextId = sampleTopK(logits.data, lastRowStart, config.vocabSize, temperature, topK)

                contextIds.add(nextId)
                generatedIds.add(nextId)

                val decoded = tokenizer.decode(generatedIds.toIntArray())
                lastText = decoded
                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000f
                val tokPerSec = generatedIds.size / elapsedSec
                onUpdate(decoded, generatedIds.size, tokPerSec)
            }
        }

        val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000f
        return SupraGenerationResult(
            generatedText = lastText,
            tokensGenerated = generatedIds.size,
            tokensPerSecond = generatedIds.size / elapsedSec
        )
    }

    fun save(file: File) {
        val temp = File(file.parentFile, "${file.name}.tmp")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
                out.writeInt(MAGIC_HEADER)
                out.writeInt(FORMAT_VERSION)
                out.writeInt(config.vocabSize)
                out.writeInt(config.hiddenSize)
                out.writeInt(config.intermediateSize)
                out.writeInt(config.numLayers)
                out.writeInt(config.numHeads)
                out.writeInt(config.numKvHeads)
                out.writeInt(config.maxPos)
                out.writeFloat(config.ropeTheta)

                val params = parameters()
                out.writeInt(params.size)
                for (tensor in params) {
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
        } catch (t: Throwable) {
            if (temp.exists()) temp.delete()
            throw t
        }
    }

    companion object {
        private const val MAGIC_HEADER = 0x534D5635 // "SMV5"
        private const val FORMAT_VERSION = 1

        fun isSupraMiniFile(file: File): Boolean {
            if (!file.exists() || file.length() < 8L) return false
            return try {
                DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                    input.readInt() == MAGIC_HEADER
                }
            } catch (_: Throwable) {
                false
            }
        }

        fun load(file: File): SupraMiniModel {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                val magic = input.readInt()
                require(magic == MAGIC_HEADER) { "File bukan model Supra Mini v5 yang valid." }
                val version = input.readInt()
                require(version == FORMAT_VERSION) { "Versi Supra Mini v5 tidak didukung: $version" }

                val config = SupraConfig(
                    vocabSize = input.readInt(),
                    hiddenSize = input.readInt(),
                    intermediateSize = input.readInt(),
                    numLayers = input.readInt(),
                    numHeads = input.readInt(),
                    numKvHeads = input.readInt(),
                    maxPos = input.readInt(),
                    ropeTheta = input.readFloat()
                )
                val model = SupraMiniModel(config)
                val params = model.parameters()
                val paramCount = input.readInt()
                require(paramCount == params.size) {
                    "Jumlah tensor parameter tidak cocok ($paramCount vs ${params.size})."
                }

                for (tensor in params) {
                    val len = input.readInt()
                    require(len == tensor.data.size) {
                        "Ukuran tensor tidak cocok ($len vs ${tensor.data.size})."
                    }
                    for (i in 0 until len) {
                        tensor.data[i] = input.readFloat()
                    }
                }
                return model
            }
        }
    }
}

data class SupraGenerationResult(
    val generatedText: String,
    val tokensGenerated: Int,
    val tokensPerSecond: Float
)

class SupraStreamingSession(
    private val model: SupraMiniModel,
    private val tokenizer: Tokenizer
) {
    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    fun stream(
        prompt: String,
        maxTokens: Int = 128,
        onUpdate: (SupraGenerationResult) -> Unit
    ): SupraGenerationResult {
        cancelled = false
        return model.generateStream(
            prompt = prompt,
            tokenizer = tokenizer,
            maxTokens = maxTokens,
            isCancelled = { cancelled }
        ) { text, count, tokPerSec ->
            onUpdate(SupraGenerationResult(text, count, tokPerSec))
        }
    }
}

private fun initLinearWeight(inFeatures: Int, outFeatures: Int): Tensor {
    val limit = sqrt(2.0 / (inFeatures + outFeatures).toDouble()).toFloat()
    val data = FloatArray(inFeatures * outFeatures) {
        (Random.nextFloat() * 2f - 1f) * limit
    }
    return Tensor(data, intArrayOf(inFeatures, outFeatures)).apply {
        requiresGrad = true
    }
}

private fun sampleTopK(
    logits: FloatArray,
    offset: Int,
    vocabSize: Int,
    temperature: Float,
    topK: Int
): Int {
    val safeTemp = temperature.coerceAtLeast(1e-3f)
    val k = topK.coerceIn(1, vocabSize)

    val topIndices = IntArray(k) { -1 }
    val topVals = FloatArray(k) { Float.NEGATIVE_INFINITY }

    for (i in 0 until vocabSize) {
        val v = logits[offset + i] / safeTemp
        if (v > topVals[k - 1]) {
            var pos = k - 1
            while (pos > 0 && v > topVals[pos - 1]) {
                topVals[pos] = topVals[pos - 1]
                topIndices[pos] = topIndices[pos - 1]
                pos--
            }
            topVals[pos] = v
            topIndices[pos] = i
        }
    }

    val maxVal = topVals[0]
    val probs = FloatArray(k)
    var sum = 0f
    for (i in 0 until k) {
        if (topIndices[i] >= 0) {
            val e = exp((topVals[i] - maxVal).toDouble()).toFloat()
            probs[i] = e
            sum += e
        }
    }
    if (sum <= 0f) return topIndices[0].coerceAtLeast(0)

    var r = Random.nextFloat() * sum
    for (i in 0 until k) {
        r -= probs[i]
        if (r <= 0f && topIndices[i] >= 0) {
            return topIndices[i]
        }
    }
    return topIndices[0].coerceAtLeast(0)
}

package com.example.ai.kotensor.otaktiru

import android.util.Log
import com.example.ai.minecraft120.Minecraft120Bot
import java.io.File
import java.util.Locale

/**
 * Hasil prediksi multi-head dari Otak Tiru Transformer Encoder.
 */
data class PrediksiTiru(
    val aksi: Int,
    val belok: Int,
    val tinggi: Int,
    val bahan: Int,
    val jalan: Int,
    val barang: Int,
    val reward: Int,
    val confidence: Float = 0f
) {
    fun aksiNama(): String = OtakTiruFitur.TIRU_AKSI.getOrElse(aksi) { "diam" }

    fun belokNama(): String = when (belok) {
        0 -> "kiri"
        2 -> "kanan"
        else -> "lurus"
    }

    fun tinggiNama(): String = when (tinggi) {
        0 -> "bawah"
        1 -> "kaki"
        3 -> "atas"
        else -> "mata"
    }

    fun bahanItemId(): Int = OtakTiruFitur.TIRU_BAHAN.getOrElse(bahan) { 4 }

    fun ringkas(): String = String.format(
        Locale.US,
        "aksi=%s, belok=%s, tinggi=%s, bahan=%d, jalan=%d, barang=%d, reward=%d",
        aksiNama(), belokNama(), tinggiNama(), bahanItemId(), jalan, barang, reward
    )
}

/**
 * Mesin inference Otak Tiru untuk Minecraft PE 1.2.0 Bridge.
 * Menyimpan riwayat konteks rolling hingga L=128 frame.
 */
class OtakTiruInference {
    companion object {
        private const val TAG = "OtakTiruInference"
    }

    @Volatile
    private var encoder: OtakTiruEncoder? = null

    @Volatile
    var metadata: KtnMetadata? = null
        private set

    @Volatile
    var aksiLalu: Int = 0

    @Volatile
    var belokLalu: Int = 1

    private val history = ArrayDeque<FloatArray>()

    fun isLoaded(): Boolean = encoder != null

    /**
     * Muat bobot model `.ktn`.
     */
    fun loadModel(filePath: String): Boolean {
        val file = File(filePath)
        if (!file.exists() || !file.isFile || file.length() == 0L) {
            Log.w(TAG, "OtakTiru: file model tidak ditemukan: $filePath")
            return false
        }
        return try {
            val (loaded, meta) = OtakTiruEncoder.loadKtn(file)
            encoder = loaded
            metadata = meta
            synchronized(history) { history.clear() }
            OtakTiruStateHolder.update {
                it.copy(
                    modelLoaded = true,
                    modelPath = file.absolutePath,
                    modelSizeBytes = meta.sizeBytes,
                    modelAccuracy = meta.accuracy,
                    modelUkuran = meta.ukuran,
                    statusMessage = String.format(
                        Locale.US,
                        "Model dimuat: %s (%.1f%%)",
                        file.name, meta.accuracy
                    )
                )
            }
            OtakTiruStateHolder.addLog(
                String.format(
                    Locale.US,
                    "OtakTiru: model dimuat %s (D=%d, L=%d, akurasi=%.1f%%)",
                    file.name, meta.config.dModel, meta.config.seqLen, meta.accuracy
                )
            )
            true
        } catch (t: Throwable) {
            Log.e(TAG, "OtakTiru: gagal memuat model: ${t.message}", t)
            OtakTiruStateHolder.addLog("OtakTiru: gagal memuat model — ${t.message}", isError = true)
            false
        }
    }

    fun resetContext() {
        synchronized(history) { history.clear() }
        aksiLalu = 0
        belokLalu = 1
    }

    /**
     * Prediksi aksi berikutnya dari 687 fitur state saat ini (memanfaatkan riwayat rolling L<=128).
     * Secara default memakai sampling suhu `undi(suhu = 0.8f)` seperti `steve12.py` agar bot bergerak alami.
     */
    fun predict(fitur: FloatArray, greedy: Boolean = false, suhu: Float = 0.8f): PrediksiTiru {
        val enc = encoder ?: return PrediksiTiru(
            aksi = 0, belok = 1, tinggi = 2, bahan = 0, jalan = 0, barang = 0, reward = 0, confidence = 0f
        )
        val inputDim = enc.config.inputDim
        val norm = FloatArray(inputDim)
        System.arraycopy(fitur, 0, norm, 0, minOf(fitur.size, inputDim))

        val seqArray: FloatArray
        val seqLen: Int
        synchronized(history) {
            history.addLast(norm)
            val maxCtx = minOf(enc.config.seqLen, 32) // jendela responsif <=32 frame untuk real-time
            while (history.size > maxCtx) history.removeFirst()
            seqLen = history.size
            seqArray = FloatArray(seqLen * inputDim)
            var t = 0
            for (frame in history) {
                System.arraycopy(frame, 0, seqArray, t * inputDim, inputDim)
                t++
            }
        }

        val outs = enc.forward(seqArray, batchSize = 1, seqLen = seqLen, training = false)
        val last = seqLen - 1

        fun pick(logits: FloatArray, count: Int): Int =
            if (greedy) {
                OtakTiruEncoder.argmaxRow(logits, last, count)
            } else {
                OtakTiruFitur.undi(logits, last * count, count, suhu)
            }

        val aksiLogits = outs.getValue("aksi")
        val aksiCount = OtakTiruFitur.TIRU_AKSI.size
        val aksi = pick(aksiLogits, aksiCount)
        val conf = OtakTiruEncoder.softmaxConfidence(aksiLogits, last, aksiCount)
        val belok = pick(outs.getValue("belok"), 3)
        val tinggi = pick(outs.getValue("tinggi"), 4)
        val bahan = pick(outs.getValue("bahan"), 6)
        val jalan = pick(outs.getValue("jalan"), 5)
        val barang = pick(outs.getValue("barang"), 9)
        val rawReward = outs.getValue("reward").getOrElse(last) { 0f }
        val reward = (rawReward.coerceIn(0f, 1f) * 1000f).toInt()

        return PrediksiTiru(
            aksi = aksi,
            belok = belok,
            tinggi = tinggi,
            bahan = bahan,
            jalan = jalan,
            barang = barang,
            reward = reward,
            confidence = conf
        )
    }

    fun actionLabel(aksi: Int): String = OtakTiruFitur.TIRU_AKSI.getOrElse(aksi) { "diam" }

    /**
     * Terjemahkan `PrediksiTiru` ke aksi nyata di `Minecraft120Bot` (fallback langsung jika tidak lewat `jalaniTiru`).
     */
    fun executeAction(p: PrediksiTiru, bot: Minecraft120Bot) {
        val label = actionLabel(p.aksi)

        // 1) Sesuaikan arah pandang berdasarkan belok (0 kiri, 1 lurus, 2 kanan) — persis steve12.py ±35°
        when (p.belok) {
            0 -> bot.tiruTurn(-35f)
            2 -> bot.tiruTurn(35f)
        }

        // 2) Eksekusi aksi utama
        val detail = when (label) {
            "maju" -> {
                bot.tiruMoveForward(speed = 4.0f, dtSec = 0.5f)
                "MovePlayer (4.0 bl/s)"
            }
            "lari" -> {
                bot.tiruMoveForward(speed = 6.0f, dtSec = 0.5f)
                "MovePlayer (lari 6.0 bl/s)"
            }
            "pelan" -> {
                bot.tiruMoveForward(speed = 2.0f, dtSec = 0.5f)
                "MovePlayer (pelan 2.0 bl/s)"
            }
            "mundur" -> {
                bot.tiruMoveForward(speed = -4.0f, dtSec = 0.5f)
                "MovePlayer (mundur)"
            }
            "kiri" -> {
                bot.tiruStrafe(-4.0f, dtSec = 0.5f)
                "MovePlayer (strafe kiri)"
            }
            "kanan" -> {
                bot.tiruStrafe(4.0f, dtSec = 0.5f)
                "MovePlayer (strafe kanan)"
            }
            "tambang" -> {
                bot.tiruBreakFront(p.tinggi)
                "PlayerAction (tambang tinggi=${p.tinggiNama()})"
            }
            "pasang" -> {
                val itemId = p.bahanItemId()
                bot.tiruPlaceBlock(itemId, p.tinggi)
                "UseItem (pasang id=$itemId)"
            }
            "pukul" -> {
                bot.tiruAttackNearest()
                "SwingArm + AttackEntity"
            }
            "lompat" -> {
                bot.tiruJump()
                "MovePlayer (lompat)"
            }
            "ganti" -> {
                bot.tiruSelectCategory(p.barang)
                "MobEquipment (kategori=${p.barang})"
            }
            "pintu" -> {
                bot.tiruInteractDoor()
                "UseItem (pintu)"
            }
            "makan" -> {
                bot.tiruEatFood()
                "UseItem (makan)"
            }
            "racik" -> {
                "skip (craft belum didukung di protokol 137)"
            }
            else -> {
                "diam"
            }
        }

        // 3) Simpan riwayat aksi/belok untuk langkah prediksi berikutnya
        aksiLalu = p.aksi
        belokLalu = p.belok

        Log.d(TAG, "OtakTiru: eksekusi $label → $detail")
    }
}

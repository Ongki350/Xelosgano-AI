package com.example.ai.kotensor.otaktiru

import android.util.Base64
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.Inflater

/**
 * Snapshot state perekam Minecraft PE 1.2.0 dari baris JSONL `t:"saat"`.
 */
data class Saat(
    val w: Long,
    val p: Triple<Float, Float, Float>,
    val yaw: Float,
    val pitch: Float,
    val blok: IntArray,
    val pegang: Int?,
    val jam: Int?,
    val hujan: Boolean,
    val mob: List<MobInfo>,
    val ayun: Boolean,
    val luas: ByteArray?,
    val tujuan: String? = null,
    val rumah: Pair<Float, Float>? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Saat) return false
        return w == other.w && p == other.p && yaw == other.yaw && pitch == other.pitch &&
            blok.contentEquals(other.blok) && pegang == other.pegang && jam == other.jam &&
            hujan == other.hujan && mob == other.mob && ayun == other.ayun &&
            ((luas == null && other.luas == null) || (luas != null && other.luas != null && luas.contentEquals(other.luas)))
    }

    override fun hashCode(): Int {
        var r = w.hashCode()
        r = 31 * r + p.hashCode()
        r = 31 * r + yaw.hashCode()
        r = 31 * r + pitch.hashCode()
        r = 31 * r + blok.contentHashCode()
        r = 31 * r + (pegang ?: 0)
        return r
    }
}

/**
 * Kejadian diskrit dalam rekaman JSONL (`pasang`, `hancur`, `pukul`, `racik`, `makan`, `pintu`).
 */
data class Kejadian(
    val w: Long,
    val t: String,
    val blok: Int,
    val di: Triple<Int, Int, Int>,
    val reward: Float? = null
)

/**
 * Label multi-head untuk 1 langkah waktu. Nilai -100 berarti diabaikan oleh cross-entropy.
 */
data class Label(
    val aksi: Int,
    val belok: Int = -100,
    val tinggi: Int = -100,
    val bahan: Int = -100,
    val jalan: Int = -100,
    val barang: Int = -100,
    val reward: Int = 0 // 0..1000
)

/**
 * Ringkasan hasil scan folder dataset rekaman .jsonl.
 */
data class DatasetInfo(
    val files: Int,
    val cuplikan: Int,
    val jamMain: Float,
    val data: List<Pair<FloatArray, Label>>,
    val segments: List<List<Pair<FloatArray, Label>>> = emptyList(),
    val rewardCuplikan: Int = 0
)

/**
 * Potongan sequence sepanjang L=128 untuk training Transformer Encoder.
 */
data class SequenceWindow(
    val features: FloatArray, // L * 687
    val labels: Array<Label>, // L
    val validLen: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SequenceWindow) return false
        return validLen == other.validLen && features.contentEquals(other.features) && labels.contentEquals(other.labels)
    }

    override fun hashCode(): Int {
        var r = validLen
        r = 31 * r + features.contentHashCode()
        r = 31 * r + labels.contentHashCode()
        return r
    }
}

/**
 * Pembaca dataset rekaman .jsonl (port langsung Python `baca` di `latih_transformer_termux.py`).
 */
object OtakTiruDataset {
    private const val TAG = "OtakTiruDataset"
    const val DEFAULT_DATASET_DIR = "/sdcard/Download/SteveAI/rekaman"
    const val DEFAULT_SEQ_LEN = 128
    const val DEFAULT_GAMMA = 0.9
    const val MIN_SEGMENT_LEN = 40

    private val IDX_GANTI = OtakTiruFitur.TIRU_AKSI.indexOf("ganti")
    private val IDX_LOMPAT = OtakTiruFitur.TIRU_AKSI.indexOf("lompat")
    private val IDX_LARI = OtakTiruFitur.TIRU_AKSI.indexOf("lari")
    private val IDX_PELAN = OtakTiruFitur.TIRU_AKSI.indexOf("pelan")
    private val IDX_RACIK = OtakTiruFitur.TIRU_AKSI.indexOf("racik")
    private val IDX_PINTU = OtakTiruFitur.TIRU_AKSI.indexOf("pintu")
    private val IDX_MAKAN = OtakTiruFitur.TIRU_AKSI.indexOf("makan")

    /**
     * Baca satu file .jsonl menjadi daftar potongan utuh (dipisah bila jeda waktu > 3 detik, minimal 40 cuplikan).
     */
    fun bacaPotongan(
        filePath: String,
        gamma: Double = DEFAULT_GAMMA,
        minSegmentLen: Int = MIN_SEGMENT_LEN
    ): List<List<Pair<FloatArray, Label>>> {
        val file = File(filePath)
        if (!file.exists() || !file.isFile || !file.canRead()) {
            return emptyList()
        }

        val daftarSaat = ArrayList<Saat>()
        val daftarKejadian = ArrayList<Kejadian>()
        val racik = ArrayList<Long>()
        val makan = ArrayList<Long>()
        val pintu = ArrayList<Long>()

        try {
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (raw in lines) {
                    val trimmed = raw.trim()
                    if (trimmed.isEmpty() || !trimmed.startsWith("{")) continue
                    val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: continue
                    val tipe = obj.optString("t", "").trim().lowercase(Locale.ROOT)
                    val w = if (obj.has("w") && !obj.isNull("w")) {
                        val wDouble = obj.optDouble("w", Double.NaN)
                        when {
                            !wDouble.isFinite() -> daftarSaat.lastOrNull()?.w ?: 0L
                            wDouble < 1e11 -> (wDouble * 1000.0).toLong() // detik float -> milidetik
                            else -> wDouble.toLong()
                        }
                    } else {
                        daftarSaat.lastOrNull()?.w ?: 0L
                    }
                    when (tipe) {
                        "saat" -> parseSaat(obj, w)?.let { daftarSaat.add(it) }
                        "pasang", "hancur" -> daftarKejadian.add(parseKejadian(obj, tipe, w))
                        "makan" -> makan.add(w)
                        "pintu" -> pintu.add(w)
                        "racik" -> racik.add(w)
                        else -> {
                            if (obj.has("blok") && obj.has("p")) {
                                parseSaat(obj, w)?.let { daftarSaat.add(it) }
                            }
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal membaca rekaman $filePath: ${t.message}")
            return emptyList()
        }

        if (daftarSaat.size < 2) return emptyList()

        daftarKejadian.sortBy { it.w }
        val hadiah = daftarKejadian.mapNotNull { ev ->
            val r = ev.reward ?: return@mapNotNull null
            if (r != 0f) ev.w to r.toDouble() else null
        }

        val pasangPts = daftarKejadian.filter { it.t == "pasang" }.map { it.di }
        val rumahTebakan: Pair<Float, Float>? = if (pasangPts.size >= 10) {
            medianInt(pasangPts.map { it.first }) to medianInt(pasangPts.map { it.third })
        } else {
            null
        }

        // 1) Tindakan tiap cuplikan (persis Python `baca`)
        val n = daftarSaat.size
        val aksi = IntArray(n)
        val belok = IntArray(n)
        val tinggi = IntArray(n) { -100 }
        val bahan = IntArray(n) { -100 }
        val jalan = IntArray(n)
        val barang = IntArray(n) { -100 }

        var k = 0
        for (i in 0 until n) {
            val a = daftarSaat[i]
            val b = if (i + 1 < n) daftarSaat[i + 1] else a
            while (k < daftarKejadian.size && daftarKejadian[k].w <= a.w) {
                k++
            }
            val dekat = ArrayList<Kejadian>()
            var j = k
            while (j < daftarKejadian.size && daftarKejadian[j].w <= a.w + 1_200L) {
                dekat.add(daftarKejadian[j])
                j++
            }

            val (depan, kananVec) = OtakTiruFitur.kuadran(a.yaw)
            val (fx, fz) = depan
            val (rx, rz) = kananVec
            val dx = b.p.first - a.p.first
            val dz = b.p.third - a.p.third
            val putar = ((b.yaw - a.yaw + 180f) % 360f + 360f) % 360f - 180f
            val musuh = a.mob.any { it.jenis in OtakTiruFitur.MONSTER && kotlin.math.hypot(it.dx, it.dz) < 4.5f }

            val ev = dekat.firstOrNull { it.t == "hancur" }
                ?: dekat.firstOrNull { it.t == "pasang" && it.w <= b.w }

            val maju = dx * fx + dz * fz
            val kanan = dx * rx + dz * rz
            val dist = kotlin.math.hypot(dx, dz)
            val arah = when {
                dist <= 0.1f -> 0
                kotlin.math.abs(maju) >= kotlin.math.abs(kanan) -> if (maju > 0f) 1 else 2
                else -> if (kanan > 0f) 4 else 3
            }

            var x: Int
            var t = -100
            var h = -100

            if (b.ayun && musuh && ev == null) {
                x = 7 // pukul
            } else if (ev != null) {
                x = if (ev.t == "hancur") 5 else 6
                val kakiY = kotlin.math.floor(a.p.second + 0.2f).toInt()
                t = (ev.di.second - kakiY + 1).coerceIn(0, 3)
                if (x == 6) {
                    val bIdx = OtakTiruFitur.TIRU_BAHAN.indexOf(ev.blok)
                    h = if (bIdx >= 0) bIdx else OtakTiruFitur.TIRU_BAHAN.size
                }
            } else {
                x = arah
                val lamaB = (b.w - a.w) / 1000.0
                if (OtakTiruFitur.kategoriBarang(b.pegang) != OtakTiruFitur.kategoriBarang(a.pegang)) {
                    x = IDX_GANTI
                } else if (arah == 1 && lamaB > 0.0 && lamaB <= 1.5) {
                    val laju = dist / lamaB
                    val sebelum = if (i > 0) {
                        val prev = daftarSaat[i - 1]
                        val dtPrev = ((a.w - prev.w) / 1000.0).coerceAtLeast(0.1)
                        kotlin.math.hypot(a.p.first - prev.p.first, a.p.third - prev.p.third) / dtPrev
                    } else {
                        9.0
                    }
                    when {
                        b.p.second - a.p.second >= 0.8f -> x = IDX_LOMPAT
                        laju > 4.8 -> x = IDX_LARI
                        laju in 0.3..1.6 && sebelum in 0.3..1.6 -> x = IDX_PELAN
                    }
                }
            }

            aksi[i] = x
            belok[i] = when {
                putar < -20f -> 0
                putar > 20f -> 2
                else -> 1
            }
            tinggi[i] = t
            bahan[i] = h
            jalan[i] = arah
            barang[i] = if (x == IDX_GANTI) OtakTiruFitur.kategoriBarang(b.pegang) else -100
        }

        // Tandai retroaktif "racik" (hingga 4 frame sebelum kejadian, < 5 detik)
        for (w in racik) {
            val candidates = (0 until n).filter { daftarSaat[it].w <= w }.takeLast(4)
            for (idx in candidates) {
                if (w - daftarSaat[idx].w < 5_000L) {
                    aksi[idx] = IDX_RACIK
                }
            }
        }

        // Tandai retroaktif "pintu" (<= 1s) dan "makan" (<= 2s)
        for (w in pintu) {
            for (i in 0 until n) {
                val diff = w - daftarSaat[i].w
                if (diff in 0L..1_000L) aksi[i] = IDX_PINTU
            }
        }
        for (w in makan) {
            for (i in 0 until n) {
                val diff = w - daftarSaat[i].w
                if (diff in 0L..2_000L) aksi[i] = IDX_MAKAN
            }
        }

        // 2) Fitur + tujuan + pemisahan potongan saat jeda > 3 detik
        val potongan = ArrayList<List<Pair<FloatArray, Label>>>()
        var current = ArrayList<Pair<FloatArray, Label>>()
        val aksiList = aksi.toList()
        k = 0
        var aksiLalu = 0
        var belokLalu = 1

        for (i in 0 until n - 1) {
            val a = daftarSaat[i]
            val next = daftarSaat[i + 1]
            if (next.w - a.w > 3_000L) {
                if (current.size >= minSegmentLen) potongan.add(current)
                current = ArrayList()
                aksiLalu = 0
                belokLalu = 1
                continue
            }
            while (k < daftarKejadian.size && daftarKejadian[k].w <= a.w) {
                k++
            }
            val rumah = a.rumah ?: rumahTebakan
            val tujuan = a.tujuan ?: OtakTiruFitur.tebakTujuan(
                saat = daftarSaat,
                kejadian = daftarKejadian,
                aksi = aksiList,
                i = i,
                k = k,
                rumah = rumah
            ) ?: ""

            val inti = OtakTiruFitur.fiturTiru(
                blok = a.blok,
                pegang = a.pegang,
                pitch = a.pitch,
                jam = a.jam,
                hujan = a.hujan,
                mob = a.mob,
                yaw = a.yaw,
                aksiLalu = aksiLalu,
                belokLalu = belokLalu
            )
            val tambahan = OtakTiruFitur.fiturTambahan(
                tujuan = tujuan,
                pos = a.p,
                yaw = a.yaw,
                rumah = rumah,
                luas = a.luas
            )
            val fitur687 = OtakTiruFitur.gabungFitur(inti, tambahan)

            // Return RL: reward * GAMMA^(2 * (w - a.w)) untuk kayu dalam 10 detik ke depan
            var maxReturn = 0.0
            for ((rw, rVal) in hadiah) {
                val dtSec = (rw - a.w) / 1000.0
                if (dtSec in 0.0..10.0) {
                    val discounted = rVal * Math.pow(gamma, 2.0 * dtSec)
                    if (discounted > maxReturn) maxReturn = discounted
                }
            }
            val rewardInt = kotlin.math.round(1000.0 * minOf(maxReturn, 1.0)).toInt().coerceIn(0, 1000)

            current.add(
                fitur687 to Label(
                    aksi = aksi[i],
                    belok = belok[i],
                    tinggi = tinggi[i],
                    bahan = bahan[i],
                    jalan = jalan[i],
                    barang = barang[i],
                    reward = rewardInt
                )
            )
            aksiLalu = aksi[i]
            belokLalu = belok[i]
        }
        if (current.size >= minSegmentLen) potongan.add(current)
        return potongan
    }

    /**
     * Baca satu file .jsonl dan gabungkan semua potongannya (kompatibilitas pemanggil lama).
     */
    fun bacaRekaman(filePath: String): List<Pair<FloatArray, Label>> =
        bacaPotongan(filePath).flatten()

    /**
     * Scan seluruh file `.jsonl` secara rekursif dalam folder (termasuk subfolder),
     * dedup dengan MD5, pisahkan potongan > 3 detik, dan hitung total jam main & reward kayu.
     */
    fun bacaFolder(folderPath: String = DEFAULT_DATASET_DIR): DatasetInfo {
        val dir = File(folderPath)
        if (!dir.exists() || !dir.isDirectory) {
            Log.w(TAG, "OtakTiru: folder dataset tidak ditemukan: $folderPath")
            return DatasetInfo(files = 0, cuplikan = 0, jamMain = 0f, data = emptyList())
        }

        val jsonlFiles = dir.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".jsonl", ignoreCase = true) && it.length() > 0L }
            .sortedBy { it.absolutePath }
            .toList()

        val seenHashes = HashSet<String>()
        val allSegments = ArrayList<List<Pair<FloatArray, Label>>>()
        val combined = ArrayList<Pair<FloatArray, Label>>()
        var validFiles = 0

        for (file in jsonlFiles) {
            val md5 = runCatching { computeMd5(file) }.getOrNull()
            if (md5 != null && !seenHashes.add(md5)) {
                Log.d(TAG, "OtakTiru: skip duplikat ${file.name}")
                continue
            }
            val segments = bacaPotongan(file.absolutePath)
            if (segments.isNotEmpty()) {
                validFiles++
                allSegments.addAll(segments)
                for (seg in segments) combined.addAll(seg)
            }
        }

        val rewardCount = combined.count { it.second.reward > 0 }
        // Estimasi jam main persis Termux: total / 7200 (~0.5 detik per cuplikan)
        val jamMain = combined.size / 7200f
        val logMsg = String.format(
            Locale.US,
            "OtakTiru: dataset %d file, %d potongan, %d cuplikan (~%.2f jam main, reward=%d)",
            validFiles, allSegments.size, combined.size, jamMain, rewardCount
        )
        Log.i(TAG, logMsg)
        return DatasetInfo(
            files = validFiles,
            cuplikan = combined.size,
            jamMain = jamMain,
            data = combined,
            segments = allSegments,
            rewardCuplikan = rewardCount
        )
    }

    private fun medianInt(values: List<Int>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid].toFloat()
        } else {
            (sorted[mid - 1] + sorted[mid]) * 0.5f
        }
    }

    /**
     * Potong daftar `(fitur687, Label)` menjadi sequence windows berukuran `seqLen`.
     */
    fun potongSequence(
        data: List<Pair<FloatArray, Label>>,
        seqLen: Int = DEFAULT_SEQ_LEN,
        stride: Int = seqLen / 2
    ): List<SequenceWindow> {
        if (data.isEmpty()) return emptyList()
        val safeSeqLen = seqLen.coerceAtLeast(1)
        val safeStride = stride.coerceAtLeast(1)
        val windows = ArrayList<SequenceWindow>()
        val padLabel = Label(aksi = -100, belok = -100, tinggi = -100, bahan = -100, jalan = -100, barang = -100, reward = 0)

        var start = 0
        while (start < data.size) {
            val end = minOf(start + safeSeqLen, data.size)
            val len = end - start
            val feats = FloatArray(safeSeqLen * OtakTiruFitur.TOTAL_FITUR)
            val labels = Array(safeSeqLen) { padLabel }
            for (t in 0 until len) {
                val (f, l) = data[start + t]
                System.arraycopy(f, 0, feats, t * OtakTiruFitur.TOTAL_FITUR, minOf(f.size, OtakTiruFitur.TOTAL_FITUR))
                labels[t] = l
            }
            windows.add(SequenceWindow(feats, labels, len))
            if (end == data.size) break
            start += safeStride
        }
        return windows
    }

    private fun parseSaat(obj: JSONObject, w: Long): Saat? {
        val posArr = obj.optJSONArray("p") ?: return null
        if (posArr.length() < 3) return null
        val p = Triple(
            posArr.optDouble(0, 0.0).toFloat(),
            posArr.optDouble(1, 64.0).toFloat(),
            posArr.optDouble(2, 0.0).toFloat()
        )
        val yaw = obj.optDouble("yaw", 0.0).toFloat()
        val pitch = obj.optDouble("pitch", 0.0).toFloat()
        val blokArr = obj.optJSONArray("blok")
        val blok = IntArray(100)
        if (blokArr != null) {
            val n = minOf(blokArr.length(), 100)
            for (i in 0 until n) {
                blok[i] = blokArr.optInt(i, 0)
            }
        }
        val pegang = if (obj.has("pegang") && !obj.isNull("pegang")) obj.optInt("pegang", 0) else null
        val jam = if (obj.has("jam") && !obj.isNull("jam")) obj.optInt("jam", 6000) else null
        val hujan = parseBoolOrInt(obj, "hujan")
        val ayun = parseBoolOrInt(obj, "ayun")
        val tujuan = obj.optString("tj", "").trim().lowercase(Locale.ROOT).takeIf { it in OtakTiruFitur.TUJUAN }
        val rumah = obj.optJSONArray("rumah")?.takeIf { it.length() >= 2 }?.let {
            it.optDouble(0, 0.0).toFloat() to it.optDouble(1, 0.0).toFloat()
        }

        val mobs = ArrayList<MobInfo>()
        val mobArr = obj.optJSONArray("mob")
        if (mobArr != null) {
            for (i in 0 until mobArr.length()) {
                val item = mobArr.optJSONArray(i) ?: continue
                if (item.length() >= 4) {
                    mobs.add(
                        MobInfo(
                            dx = item.optDouble(0, 0.0).toFloat(),
                            dy = item.optDouble(1, 0.0).toFloat(),
                            dz = item.optDouble(2, 0.0).toFloat(),
                            jenis = item.optInt(3, 0)
                        )
                    )
                }
            }
        }

        val luas = obj.optString("luas", "").takeIf { it.isNotBlank() }?.let { decodeLuas(it) }

        return Saat(
            w = w,
            p = p,
            yaw = yaw,
            pitch = pitch,
            blok = blok,
            pegang = pegang,
            jam = jam,
            hujan = hujan,
            mob = mobs,
            ayun = ayun,
            luas = luas,
            tujuan = tujuan,
            rumah = rumah
        )
    }

    private fun parseBoolOrInt(obj: JSONObject, key: String): Boolean {
        if (!obj.has(key) || obj.isNull(key)) return false
        val raw = obj.opt(key) ?: return false
        return when (raw) {
            is Boolean -> raw
            is Number -> raw.toDouble() != 0.0
            is String -> raw == "1" || raw.equals("true", ignoreCase = true)
            else -> false
        }
    }

    private fun parseKejadian(obj: JSONObject, tipe: String, w: Long): Kejadian {
        val blok = obj.optInt("blok", obj.optInt("id", 0))
        val diArr = obj.optJSONArray("di") ?: obj.optJSONArray("p")
        val di = if (diArr != null && diArr.length() >= 3) {
            Triple(diArr.optInt(0, 0), diArr.optInt(1, 0), diArr.optInt(2, 0))
        } else {
            Triple(0, 0, 0)
        }
        val reward = if (obj.has("reward") && !obj.isNull("reward")) obj.optDouble("reward", 0.0).toFloat() else null
        return Kejadian(w = w, t = tipe, blok = blok, di = di, reward = reward)
    }

    private fun decodeLuas(b64: String): ByteArray? {
        return try {
            val raw = Base64.decode(b64, Base64.DEFAULT)
            val inflater = Inflater()
            inflater.setInput(raw)
            val out = ByteArrayOutputStream(11 * 6 * 11)
            val buf = ByteArray(1024)
            try {
                while (!inflater.finished() && !inflater.needsInput()) {
                    val n = inflater.inflate(buf)
                    if (n > 0) out.write(buf, 0, n) else break
                }
            } finally {
                inflater.end()
            }
            out.toByteArray()
        } catch (_: Throwable) {
            null
        }
    }

    private fun computeReward(ev: Kejadian?, aksiTarget: Int): Int {
        if (ev?.reward != null) {
            return ev.reward.toInt().coerceIn(0, 1000)
        }
        return when (ev?.t) {
            "hancur" -> if (ev.blok in OtakTiruFitur._BATU || ev.blok in OtakTiruFitur.KAYU) 650 else 350
            "pasang" -> 500
            "pukul", "serang" -> 700
            "racik" -> 850
            "makan" -> 450
            "pintu" -> 250
            else -> when (aksiTarget) {
                5, 6, 7 -> 300
                8 -> 400
                1, 10 -> 100
                else -> 0
            }
        }
    }

    private fun findNearestSaatIndex(list: List<Saat>, timestamp: Long): Int {
        var low = 0
        var high = list.lastIndex
        var bestIdx = -1
        var bestDiff = Long.MAX_VALUE
        while (low <= high) {
            val mid = (low + high) ushr 1
            val diff = kotlin.math.abs(list[mid].w - timestamp)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = mid
            }
            if (list[mid].w < timestamp) low = mid + 1 else high = mid - 1
        }
        return if (bestDiff <= 2500L) bestIdx else -1
    }

    private fun computeMd5(file: File): String {
        val md = MessageDigest.getInstance("MD5")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

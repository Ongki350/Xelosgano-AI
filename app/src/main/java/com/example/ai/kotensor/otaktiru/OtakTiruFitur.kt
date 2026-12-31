package com.example.ai.kotensor.otaktiru

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Informasi mob relatif terhadap bot/pemain: (dx, dy, dz, jenis).
 */
data class MobInfo(
    val dx: Float,
    val dy: Float,
    val dz: Float,
    val jenis: Int
)

/**
 * Ekstraktor 687 fitur state Minecraft PE 1.2.0 untuk Otak Tiru Transformer Encoder.
 * Port langsung dari fungsi Python `fitur_tiru`, `fitur_tambahan`, `ringkas_luas`, dan `tebak_tujuan`.
 */
object OtakTiruFitur {
    const val FITUR_BLOK = 600          // 100 blok (5x4x5) x 6 jenis one-hot
    const val FITUR_BARANG = 9          // kategori barang dipegang
    const val FITUR_KONDISI = 5         // pitch, sisa yaw, sin fase, cos fase, hujan
    const val FITUR_MOB = 5             // ada, jarak, sin arah relatif, cos arah relatif, dy
    const val FITUR_AKSI_LALU = 8       // bucket one-hot aksi sebelumnya
    const val FITUR_BELOK_LALU = 3      // kiri, lurus, kanan
    const val FITUR_INTI = 630          // 600 + 9 + 5 + 5 + 8 + 3

    const val FITUR_TUJUAN = 7          // one-hot TUJUAN
    const val FITUR_RUMAH = 4           // ada, jarak, komponen maju, komponen kanan
    const val FITUR_LUAS = 46           // ringkasan 11x6x11 pandangan luas
    const val FITUR_TAMBAHAN = 57       // 7 + 4 + 46

    const val TOTAL_FITUR = FITUR_INTI + FITUR_TAMBAHAN // 687

    val TEMBUS: Set<Int> = setOf(
        171, 0, 6, 31, 32, 37, 38, 39, 40, 50, 59, 63, 66, 68, 69, 70, 72,
        75, 76, 77, 78, 83, 104, 105, 106, 141, 142, 175, 244
    )

    val MONSTER: Map<Int, String> = mapOf(
        32 to "zombie",
        33 to "creeper",
        34 to "skeleton",
        35 to "laba-laba",
        37 to "slime",
        39 to "silverfish",
        40 to "laba-laba gua",
        44 to "zombie desa",
        45 to "penyihir",
        46 to "stray",
        47 to "husk",
        48 to "wither skeleton"
    )

    val PEDANG: Map<Int, String> = mapOf(
        276 to "berlian",
        267 to "besi",
        272 to "batu",
        268 to "kayu",
        283 to "emas"
    )

    val TIRU_AKSI: List<String> = listOf(
        "diam", "maju", "mundur", "kiri", "kanan",
        "tambang", "pasang", "pukul", "racik", "lompat",
        "lari", "pelan", "ganti", "pintu", "makan"
    )

    val TIRU_BAHAN: List<Int> = listOf(4, 5, 3, 13, 50)

    val TUJUAN: List<String> = listOf(
        "tebang", "tambang", "bangun", "pulang", "lawan", "jelajah", "istirahat"
    )

    val _BATU: Set<Int> = setOf(1, 7, 14, 15, 16, 21, 49, 56, 73, 74, 87, 129)
    val _TANAH: Set<Int> = setOf(2, 3, 12, 13, 60, 80, 82, 110, 198, 243)

    val KAYU: Set<Int> = setOf(17, 162)
    val DAUN: Set<Int> = setOf(18, 161)
    val CAIRAN: Set<Int> = setOf(8, 9, 10, 11)
    val PINTU_IDS: Set<Int> = setOf(64, 193, 194, 195, 196, 197, 96, 107, 183, 184, 185, 186, 187)

    val KAPAK_IDS: Set<Int> = setOf(271, 286, 275, 258, 279)
    val BELIUNG_IDS: Set<Int> = setOf(257, 270, 274, 278, 285)
    val SEKOP_IDS: Set<Int> = setOf(256, 269, 273, 277, 284)
    val MAKANAN_IDS: Set<Int> = setOf(
        260, 282, 297, 319, 320, 322, 349, 350, 357, 360, 363, 364, 365,
        366, 367, 391, 392, 393, 394, 396, 400, 412, 424, 459, 463
    )

    /**
     * Jenis blok (persis `steve12.py`):
     * 0 = kosong/tembus (kecuali air 8,9), 1 = tanah, 2 = batu, 3 = kayu, 4 = daun, 5 = cairan, 6 = buatan.
     */
    fun jenisBlok(n: Int?): Int {
        if (n == null || (n in TEMBUS && n != 8 && n != 9)) return 0
        return when {
            n in _TANAH -> 1
            n in _BATU -> 2
            n in KAYU -> 3
            n in DAUN -> 4
            n in CAIRAN -> 5
            else -> 6
        }
    }

    /**
     * Vektor satuan kardinal (depan, kanan) berdasarkan yaw MCPE (derajat).
     * 0° = +Z (Selatan), 90° = -X (Barat), 180° = -Z (Utara), 270° = +X (Timur).
     */
    fun kuadran(yaw: Float): Pair<Pair<Int, Int>, Pair<Int, Int>> {
        val norm = normalizeYaw(yaw)
        val (fx, fz) = when {
            norm >= -45f && norm < 45f -> 0 to 1
            norm >= 45f && norm < 135f -> -1 to 0
            norm >= -135f && norm < -45f -> 1 to 0
            else -> 0 to -1
        }
        val rx = -fz
        val rz = fx
        return (fx to fz) to (rx to rz)
    }

    fun normalizeYaw(yaw: Float): Float {
        var y = yaw % 360f
        if (y > 180f) y -= 360f
        if (y < -180f) y += 360f
        return y
    }

    /**
     * Kategori barang (persis `steve12.py`):
     * 0 kosong, 1 beliung, 2 kapak, 3 pedang, 4 batu, 5 kayu, 6 tanah, 7 obor, 8 lainnya.
     */
    fun kategoriBarang(pegang: Int?): Int {
        val id = pegang ?: return 0
        return when {
            id <= 0 -> 0
            id in BELIUNG_IDS -> 1
            id in KAPAK_IDS -> 2
            id in PEDANG -> 3
            id in setOf(1, 4, 98) -> 4
            id in setOf(5, 17) -> 5
            id in setOf(2, 3) -> 6
            id == 50 -> 7
            else -> 8
        }
    }

    /**
     * Ekstrak 630 fitur inti (persis `fitur_tiru` di `steve12.py`).
     * `blok` adalah 100 ID koordinat DUNIA dengan urutan:
     *   for dx in -2..2: for dy in -1..2: for dz in -2..2
     * Lalu diputar ikut `kuadran(yaw)`.
     */
    fun fiturTiru(
        blok: IntArray,
        pegang: Int?,
        pitch: Float,
        jam: Int?,
        hujan: Boolean,
        mob: List<MobInfo>,
        yaw: Float,
        aksiLalu: Int,
        belokLalu: Int
    ): FloatArray {
        val out = FloatArray(FITUR_INTI)
        val (depan, kananVec) = kuadran(yaw)
        val (fx, fz) = depan
        val (rx, rz) = kananVec

        // 1) 100 blok x 6 jenis = 600 fitur (diputar ikut arah hadap)
        var pos = 0
        for (kanan in -2..2) {
            for (dy in 0..3) {
                for (maju in -2..2) {
                    val dx = kanan * rx + maju * fx
                    val dz = kanan * rz + maju * fz
                    if (dx in -2..2 && dz in -2..2) {
                        val idx = ((dx + 2) * 4 + dy) * 5 + (dz + 2)
                        val bId = if (idx in blok.indices) blok[idx] else 0
                        val j = jenisBlok(bId)
                        if (j in 1..6) {
                            out[pos + (j - 1)] = 1f
                        }
                    }
                    pos += 6
                }
            }
        }
        // pos == 600

        // 2) 9 kategori barang dipegang
        val kat = kategoriBarang(pegang).coerceIn(0, FITUR_BARANG - 1)
        out[pos + kat] = 1f
        pos += FITUR_BARANG

        // 3) 5 kondisi: pitch/90, sisa yaw/45, sin fase, cos fase, hujan
        val yawMod = ((yaw % 360f) + 360f) % 360f
        val sisa = (((yawMod % 90f) + 45f) % 90f) - 45f
        val fase = ((jam ?: 0) / 24000f) * (2f * PI.toFloat())
        out[pos] = (pitch / 90f).coerceIn(-1f, 1f)
        out[pos + 1] = (sisa / 45f).coerceIn(-1f, 1f)
        out[pos + 2] = sin(fase)
        out[pos + 3] = cos(fase)
        out[pos + 4] = if (hujan) 1f else 0f
        pos += FITUR_KONDISI

        // 4) 5 fitur monster terdekat (persis `steve12.py`: ada, jarak/16, fwd/d, right/d, isCreeper)
        val musuh = mob.filter { it.jenis in MONSTER && abs(it.dy) < 5f }
        val nearest = musuh.minByOrNull { hypot(it.dx, it.dz) }
        if (nearest != null) {
            val jauh = hypot(nearest.dx, nearest.dz)
            val denom = maxOf(jauh, 1f)
            out[pos] = 1f
            out[pos + 1] = minOf(jauh, 16f) / 16f
            out[pos + 2] = (nearest.dx * fx + nearest.dz * fz) / denom
            out[pos + 3] = (nearest.dx * rx + nearest.dz * rz) / denom
            out[pos + 4] = if (nearest.jenis == 33) 1f else 0f
        } else {
            out[pos] = 0f
            out[pos + 1] = 1f
            out[pos + 2] = 0f
            out[pos + 3] = 0f
            out[pos + 4] = 0f
        }
        pos += FITUR_MOB

        // 5) 8 bucket aksi_lalu (lompat/lari/pelan = maju)
        val aksiBucket = mapAksiBucket(aksiLalu)
        out[pos + aksiBucket] = 1f
        pos += FITUR_AKSI_LALU

        // 6) 3 belok_lalu (0 kiri, 1 lurus, 2 kanan)
        val belokIdx = belokLalu.coerceIn(0, 2)
        out[pos + belokIdx] = 1f

        return out
    }

    private fun mapAksiBucket(aksi: Int): Int = when (aksi) {
        0 -> 0           // diam
        1, 10, 11 -> 1   // maju / lari / pelan
        2 -> 2           // mundur
        3, 4 -> 3        // kiri / kanan
        5 -> 4           // tambang
        6 -> 5           // pasang
        7 -> 6           // pukul
        else -> 7        // racik / lompat / ganti / pintu / makan
    }

    /**
     * Ekstrak 57 fitur tambahan: 7 tujuan + 4 arah rumah + 46 ringkasan pandangan luas.
     */
    fun fiturTambahan(
        tujuan: String,
        pos: Triple<Float, Float, Float>,
        yaw: Float,
        rumah: Pair<Float, Float>?,
        luas: ByteArray?
    ): FloatArray {
        val out = FloatArray(FITUR_TAMBAHAN)
        var offset = 0

        // 7 tujuan one-hot
        val tIdx = TUJUAN.indexOf(tujuan.trim().lowercase())
        if (tIdx in 0 until FITUR_TUJUAN) {
            out[offset + tIdx] = 1f
        }
        offset += FITUR_TUJUAN

        // 4 fitur arah rumah relatif (pakai kuadran yaw persis `steve12.py`)
        if (rumah != null) {
            val (depan, kananVec) = kuadran(yaw)
            val (fx, fz) = depan
            val (rx, rz) = kananVec
            val dx = rumah.first - pos.first
            val dz = rumah.second - pos.third
            val jauh = hypot(dx, dz)
            val denom = maxOf(jauh, 1f)
            out[offset] = 1f
            out[offset + 1] = minOf(jauh, 64f) / 64f
            out[offset + 2] = (dx * fx + dz * fz) / denom
            out[offset + 3] = (dx * rx + dz * rz) / denom
        }
        offset += FITUR_RUMAH

        // 46 fitur pandangan luas
        if (luas != null && luas.isNotEmpty()) {
            val ringkas = ringkasLuas(luas, yaw)
            System.arraycopy(ringkas, 0, out, offset, minOf(ringkas.size, FITUR_LUAS))
        }

        return out
    }

    /**
     * Gabung 630 fitur inti + 57 fitur tambahan menjadi 687 fitur.
     */
    fun gabungFitur(inti: FloatArray, tambahan: FloatArray): FloatArray {
        val out = FloatArray(TOTAL_FITUR)
        System.arraycopy(inti, 0, out, 0, minOf(inti.size, FITUR_INTI))
        System.arraycopy(tambahan, 0, out, FITUR_INTI, minOf(tambahan.size, FITUR_TAMBAHAN))
        return out
    }

    /**
     * Ringkas array pandangan luas 11x6x11 (urutan dx, dy, dz — 726 byte jenis blok) menjadi 46 fitur
     * (persis `ringkas_luas` di `steve12.py`):
     * `[1.0] + 9 sektor (3x3 maju x kanan) x 5 jenis (tanah, batu, kayu, daun, buatan)`.
     */
    fun ringkasLuas(luas: ByteArray, yaw: Float): FloatArray {
        val out = FloatArray(FITUR_LUAS)
        if (luas.size < 11 * 6 * 11) return out
        val (depan, kananVec) = kuadran(yaw)
        val (fx, fz) = depan
        val (rx, rz) = kananVec

        val hitung = Array(9) { IntArray(5) }
        val banyak = IntArray(9)

        for (i in 0 until 11 * 6 * 11) {
            val j = luas[i].toInt() and 0xFF
            val dx = (i / 66) - 5
            val dz = (i % 11) - 5
            val maju = dx * fx + dz * fz
            val kanan = dx * rx + dz * rz
            val sMaju = if (maju < -1) 0 else if (maju < 2) 1 else 2
            val sKanan = if (kanan < -1) 0 else if (kanan < 2) 1 else 2
            val sektor = sMaju * 3 + sKanan
            banyak[sektor]++
            val col = when (j) {
                1 -> 0 // tanah
                2 -> 1 // batu
                3 -> 2 // kayu
                4 -> 3 // daun
                6 -> 4 // buatan
                else -> -1
            }
            if (col >= 0) hitung[sektor][col]++
        }

        out[0] = 1f
        var offset = 1
        for (s in 0 until 9) {
            val denom = maxOf(banyak[s], 1).toFloat()
            for (c in 0 until 5) {
                out[offset++] = minOf(1f, 3f * hitung[s][c] / denom)
            }
        }
        return out
    }

    /**
     * Sampling berbobot suhu (persis `undi(skor, suhu=0.8)` di `steve12.py`)
     * agar bot bergerak alami dan tidak terjebak selalu memilih aksi "diam".
     */
    fun undi(logits: FloatArray, offset: Int, count: Int, suhu: Float = 0.8f): Int {
        if (count <= 1) return 0
        val safeT = suhu.coerceAtLeast(0.05f)
        var maxV = Float.NEGATIVE_INFINITY
        for (i in 0 until count) {
            val v = logits[offset + i]
            if (v.isFinite() && v > maxV) maxV = v
        }
        if (!maxV.isFinite()) return 0
        val probs = DoubleArray(count)
        var sum = 0.0
        for (i in 0 until count) {
            val e = kotlin.math.exp(((logits[offset + i] - maxV) / safeT).toDouble())
            val safeE = if (e.isFinite()) e else 0.0
            probs[i] = safeE
            sum += safeE
        }
        if (sum <= 0.0) return 0
        var r = Math.random() * sum
        for (i in 0 until count) {
            r -= probs[i]
            if (r <= 0.0) return i
        }
        return count - 1
    }

    /**
     * Simpulkan tujuan dari kejadian dan aksi dalam jendela 10 detik ke depan
     * (persis `tebak_tujuan` di `latih_transformer_termux.py`).
     */
    fun tebakTujuan(
        saat: List<Saat>,
        kejadian: List<Kejadian>,
        aksi: List<Int>,
        i: Int,
        k: Int,
        rumah: Pair<Float, Float>?
    ): String? {
        if (i !in saat.indices) return null
        val a = saat[i]
        val t0 = a.w
        val batas = t0 + 10_000L

        var akhir = i
        while (akhir + 1 < saat.size && saat[akhir + 1].w - t0 <= 10_000L) {
            akhir++
        }

        val nanti = ArrayList<Kejadian>()
        var kk = k.coerceAtLeast(0)
        while (kk < kejadian.size && kejadian[kk].w <= batas) {
            if (kejadian[kk].w > t0) {
                nanti.add(kejadian[kk])
            }
            kk++
        }

        val endAksi = minOf(akhir, aksi.lastIndex)
        for (j in i..endAksi) {
            if (aksi[j] == 7) return "lawan"
        }
        if (nanti.any { it.t == "pasang" }) return "bangun"
        if (nanti.isNotEmpty()) {
            val kayu = nanti.count { it.blok in KAYU }
            return if (kayu * 2 >= nanti.size) "tebang" else "tambang"
        }
        val b = saat[akhir]
        val pindah = hypot(b.p.first - a.p.first, b.p.third - a.p.third)
        if (rumah != null) {
            val jauhA = hypot(a.p.first - rumah.first, a.p.third - rumah.second)
            val jauhB = hypot(b.p.first - rumah.first, b.p.third - rumah.second)
            if (jauhA > 6f && (jauhA - jauhB) >= 3f) return "pulang"
        }
        return when {
            pindah >= 5f -> "jelajah"
            pindah < 1.5f -> "istirahat"
            else -> null
        }
    }

    /**
     * Bantu konversi array 5x4x5 ID blok ke array byte 11x6x11 (padded dengan 0 di luar 5x4x5).
     */
    fun luasKosong(): ByteArray = ByteArray(11 * 6 * 11)

    fun belokDariDeltaYaw(deltaYaw: Float): Int {
        val d = normalizeYaw(deltaYaw)
        return when {
            d < -5f -> 0  // kiri
            d > 5f -> 2   // kanan
            else -> 1     // lurus
        }
    }

    fun estimasiAksiDariPerubahan(prev: Saat?, curr: Saat, ev: Kejadian?): Int {
        if (ev != null) {
            when (ev.t) {
                "hancur" -> return 5   // tambang
                "pasang" -> return 6   // pasang
                "pukul", "serang" -> return 7 // pukul
                "racik" -> return 8    // racik
                "pintu" -> return 13   // pintu
                "makan" -> return 14   // makan
            }
        }
        if (curr.ayun) {
            val nearMob = curr.mob.any { hypot(it.dx, it.dz) <= 4.0f }
            return if (nearMob) 7 else 5
        }
        if (prev == null) return 0
        val dtSec = ((curr.w - prev.w).coerceAtLeast(50L)) / 1000f
        val dx = curr.p.first - prev.p.first
        val dy = curr.p.second - prev.p.second
        val dz = curr.p.third - prev.p.third
        val speed = hypot(dx, dz) / dtSec
        if (dy > 0.35f) return 9 // lompat
        if (speed < 0.35f) {
            if (curr.pegang != prev.pegang) return 12 // ganti
            return 0 // diam
        }
        val rad = Math.toRadians(curr.yaw.toDouble()).toFloat()
        val fwdX = -sin(rad)
        val fwdZ = cos(rad)
        val rightX = -fwdZ
        val rightZ = fwdX
        val fwdDot = dx * fwdX + dz * fwdZ
        val rightDot = dx * rightX + dz * rightZ
        return when {
            abs(rightDot) > abs(fwdDot) * 1.2f && rightDot < 0f -> 3 // kiri
            abs(rightDot) > abs(fwdDot) * 1.2f && rightDot > 0f -> 4 // kanan
            fwdDot < -0.08f -> 2 // mundur
            speed >= 5.2f -> 10  // lari
            speed <= 2.2f -> 11  // pelan
            else -> 1            // maju
        }
    }

    fun estimasiJalan(dx: Float, dz: Float, yaw: Float): Int {
        val dist = hypot(dx, dz)
        if (dist < 0.08f) return 0
        val rad = Math.toRadians(yaw.toDouble()).toFloat()
        val fwdDot = dx * (-sin(rad)) + dz * cos(rad)
        val rightDot = dx * (-cos(rad)) + dz * (-sin(rad))
        return when {
            abs(fwdDot) >= abs(rightDot) && fwdDot >= 0f -> 1 // maju
            abs(fwdDot) >= abs(rightDot) && fwdDot < 0f -> 2  // mundur
            rightDot < 0f -> 3 // kiri
            else -> 4 // kanan
        }
    }

    fun estimasiTinggi(pitch: Float): Int = when {
        pitch > 35f -> 0   // bawah
        pitch > 10f -> 1   // kaki
        pitch > -20f -> 2  // mata
        else -> 3          // atas
    }

    fun indexBahan(blockId: Int): Int {
        val idx = OtakTiruFitur.TIRU_BAHAN.indexOf(blockId)
        return if (idx >= 0) idx else 5 // 5 = lainnya
    }

    fun clampSequenceIndex(value: Int, size: Int): Int =
        if (size <= 0) 0 else value.coerceIn(0, size - 1)

    fun roundToIntSafe(v: Float): Int = if (v.isFinite()) v.roundToInt() else 0
}

package com.example.ai.minecraft

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Rumah Modern 7x7 dua lantai: dinding cobblestone, jendela kaca lebar (2x1 di Lt.1, 2x2 di Lt.2),
 * lantai pemisah papan, tangga placeholder, atap dak datar + pagar, teras + tiang + obor,
 * obor dalam, dan pintu kayu paling akhir.
 * Mengikuti pola Rumah.kt dan memakai ulang Titik, Blok, Langkah.
 * (bx, kaki, bz) = blok tengah rumah; (ux, uz) = arah pintu.
 */
class RumahModern(bx: Int, kaki: Int, bz: Int, private val ux: Int, private val uz: Int) {
    private val cx = bx + 0.5f
    private val cz = bz + 0.5f
    private val depan = Titik(cx + ux * R, cz + uz * R)

    val langkah: List<Langkah> = denah(bx, kaki, bz)

    /** Titik di depan teras, tempat bot berdiri setelah selesai. */
    val keluar: Titik = Titik(cx + ux * 5f, cz + uz * 5f)

    private fun denah(bx: Int, kaki: Int, bz: Int): List<Langkah> {
        // Arah tegak lurus untuk lebar dinding depan/samping & teras
        val px = -uz
        val pz = ux

        // Sisi blok yang menghadap ke arah pintu: 2=z- 3=z+ 4=x- 5=x+
        val mukaPintu = faceFor(ux, uz)
        val mukaKiri = faceFor(-px, -pz)
        val mukaKanan = faceFor(px, pz)

        // Keliling 7x7 (-3..3) searah jarum jam, diputar agar mulai dari sisi belakang rumah
        val rawRing = (-3 until 3).map { it to -3 } +
            (-3 until 3).map { 3 to it } +
            (3 downTo -2).map { it to 3 } +
            (3 downTo -2).map { -3 to it }
        val startIdx = rawRing.indexOfFirst { it.first == -3 * ux && it.second == -3 * uz }
            .takeIf { it >= 0 } ?: 0
        val keliling = rawRing.drop(startIdx) + rawRing.take(startIdx)

        fun berdiriDinding(i: Int, k: Int, tinggi: Float = 0f): Titik =
            if (abs(i) == 3) {
                Titik(cx + if (i > 0) R else -R, cz + k, tinggi)
            } else {
                Titik(cx + i, cz + if (k > 0) R else -R, tinggi)
            }

        fun isCorner(i: Int, k: Int): Boolean = abs(i) == 3 && abs(k) == 3
        fun isDoorCol(i: Int, k: Int): Boolean = i == 3 * ux && k == 3 * uz
        fun isFrontWall(i: Int, k: Int): Boolean = (i * ux + k * uz) == 9
        fun perpCoord(i: Int, k: Int): Int = i * px + k * pz

        fun isFloor1Window(i: Int, k: Int): Boolean {
            if (isCorner(i, k) || isDoorCol(i, k)) return false
            val p = perpCoord(i, k)
            return if (isFrontWall(i, k)) {
                // Depan: 2 kaca simetris di kiri-kanan pintu (dengan pilar batu di samping pintu & sudut)
                abs(p) == 2
            } else {
                // Belakang, kiri, kanan: jendela kaca lebar 2 blok di tengah
                p == 0 || p == 1
            }
        }

        fun isFloor2Window(i: Int, k: Int): Boolean {
            if (isCorner(i, k)) return false
            val p = perpCoord(i, k)
            return p == 0 || p == 1
        }

        val hasil = mutableListOf<Langkah>()
        val jendelaL1 = mutableListOf<Langkah>()
        val lantai1Tinggi = 3

        // 1. Lantai 1 dinding (y = kaki .. kaki+2), mulai dari belakang berputar
        for (t in 0 until lantai1Tinggi) {
            for ((i, k) in keliling) {
                if (isDoorCol(i, k)) continue // lubang pintu tinggi 2 + ambang di t=2
                if (t == 1 && isFloor1Window(i, k)) {
                    jendelaL1 += Langkah(
                        berdiri = berdiriDinding(i, k),
                        blok = Blok(bx + i, kaki + t, bz + k),
                        sandaran = Blok(bx + i, kaki + t - 1, bz + k),
                        sisi = 1,
                        bahan = KACA
                    )
                    continue
                }
                hasil += Langkah(
                    berdiri = berdiriDinding(i, k),
                    blok = Blok(bx + i, kaki + t, bz + k),
                    sandaran = Blok(bx + i, kaki + t - 1, bz + k),
                    sisi = 1,
                    bahan = BATU
                )
            }
        }
        // Ambang pintu (y = kaki+2) ditempel ke dinding sebelahnya
        val i0 = 3 * ux
        val k0 = 3 * uz
        hasil += Langkah(
            berdiri = depan,
            blok = Blok(bx + i0, kaki + 2, bz + k0),
            sandaran = Blok(bx + i0 - abs(uz), kaki + 2, bz + k0 - abs(ux)),
            sisi = if (uz != 0) 5 else 3,
            bahan = BATU
        )

        // 2. Jendela kaca lantai 1
        hasil += jendelaL1

        // 3. Dasar dinding lantai 2 (y = kaki+3) agar lantai pemisah punya sandaran valid
        val ySep = kaki + 3
        val tengahL2 = Titik(cx, cz, TERBANG_L2)
        for ((i, k) in keliling) {
            hasil += Langkah(
                berdiri = berdiriDinding(i, k, 0f),
                blok = Blok(bx + i, ySep, bz + k),
                sandaran = Blok(bx + i, ySep - 1, bz + k),
                sisi = 1,
                bahan = BATU
            )
        }

        // 4. Lantai pemisah lantai 1 & 2 (PAPAN di dalam -2..2), kecuali lubang tangga (2, 2)
        val tanggaSkip = setOf(2 to 2)
        // Ring r=2 menempel ke dinding keliling y=kaki+3
        val ring2 = (-2 until 2).map { it to -2 } +
            (-2 until 2).map { 2 to it } +
            (2 downTo -1).map { it to 2 } +
            (2 downTo -1).map { -2 to it }
        for ((i, k) in ring2) {
            if ((i to k) in tanggaSkip) continue
            val (sandaran, sisi) = attachFromOuter(bx, ySep, bz, i, k, 2)
            hasil += Langkah(tengahL2, Blok(bx + i, ySep, bz + k), sandaran, sisi, PAPAN)
        }
        // Ring r=1 menempel ke ring r=2
        val ring1 = (-1 until 1).map { it to -1 } +
            (-1 until 1).map { 1 to it } +
            (1 downTo 0).map { it to 1 } +
            (1 downTo 0).map { -1 to it }
        for ((i, k) in ring1) {
            val (sandaran, sisi) = attachFromOuter(bx, ySep, bz, i, k, 1)
            hasil += Langkah(tengahL2, Blok(bx + i, ySep, bz + k), sandaran, sisi, PAPAN)
        }
        // Pusat (0, 0) menempel ke (-1, 0) sisi +x (5)
        hasil += Langkah(tengahL2, Blok(bx, ySep, bz), Blok(bx - 1, ySep, bz), 5, PAPAN)

        // 5. Tangga placeholder di sudut dalam (i=2, k=2) — y = kaki, kaki+1, kaki+2
        for (dy in 0..2) {
            hasil += Langkah(
                berdiri = Titik(cx + 1f, cz + 1f, 0f),
                blok = Blok(bx + 2, kaki + dy, bz + 2),
                sandaran = Blok(bx + 2, kaki + dy - 1, bz + 2),
                sisi = 1,
                bahan = BATU
            )
        }

        // 6. Lantai 2 dinding + jendela 2x2 (y = kaki+4 dan kaki+5)
        for (t in 1..2) {
            val y = ySep + t
            for ((i, k) in keliling) {
                val bahan = if (isFloor2Window(i, k)) KACA else BATU
                hasil += Langkah(
                    berdiri = berdiriDinding(i, k, 3.2f),
                    blok = Blok(bx + i, y, bz + k),
                    sandaran = Blok(bx + i, y - 1, bz + k),
                    sisi = 1,
                    bahan = bahan
                )
            }
        }

        // 7. Atap dak datar 7x7 (PAPAN di y = kaki+6) sambil terbang di TERBANG = 6.5f
        val tengahAtap = Titik(cx, cz, TERBANG)
        val yAtap = kaki + 6
        for ((i, k) in keliling) {
            hasil += Langkah(tengahAtap, Blok(bx + i, yAtap, bz + k), Blok(bx + i, yAtap - 1, bz + k), 1, PAPAN)
        }
        for ((i, k) in ring2) {
            val (sandaran, sisi) = attachFromOuter(bx, yAtap, bz, i, k, 2)
            hasil += Langkah(tengahAtap, Blok(bx + i, yAtap, bz + k), sandaran, sisi, PAPAN)
        }
        for ((i, k) in ring1) {
            val (sandaran, sisi) = attachFromOuter(bx, yAtap, bz, i, k, 1)
            hasil += Langkah(tengahAtap, Blok(bx + i, yAtap, bz + k), sandaran, sisi, PAPAN)
        }
        hasil += Langkah(tengahAtap, Blok(bx, yAtap, bz), Blok(bx - 1, yAtap, bz), 5, PAPAN)

        // 8. Pagar pembatas atap (BATU di keliling y = kaki+7)
        val yPagar = kaki + 7
        for ((i, k) in keliling) {
            hasil += Langkah(tengahAtap, Blok(bx + i, yPagar, bz + k), Blok(bx + i, yPagar - 1, bz + k), 1, BATU)
        }

        // 9. Teras 3x2 PAPAN di depan pintu + 2 tiang BATU + 2 obor di atas tiang
        val berdiriTeras = Titik(cx + ux * 6.5f, cz + uz * 6.5f, 0f)
        for (d in 4..5) {
            for (w in -1..1) {
                val tx = bx + ux * d + px * w
                val tz = bz + uz * d + pz * w
                hasil += Langkah(
                    berdiri = berdiriTeras,
                    blok = Blok(tx, kaki, tz),
                    sandaran = Blok(tx, kaki - 1, tz),
                    sisi = 1,
                    bahan = PAPAN
                )
            }
        }
        for (w in listOf(-2, 2)) {
            val tx = bx + ux * 5 + px * w
            val tz = bz + uz * 5 + pz * w
            for (dy in 0..1) {
                hasil += Langkah(
                    berdiri = berdiriTeras,
                    blok = Blok(tx, kaki + dy, tz),
                    sandaran = Blok(tx, kaki + dy - 1, tz),
                    sisi = 1,
                    bahan = BATU
                )
            }
            hasil += Langkah(
                berdiri = berdiriTeras,
                blok = Blok(tx, kaki + 2, tz),
                sandaran = Blok(tx, kaki + 1, tz),
                sisi = 1,
                bahan = OBOR
            )
        }

        // 10. Obor dalam (2 obor di dinding kiri & kanan lantai 1, y = kaki+2)
        val dalamBerdiri = Titik(cx, cz, 0f)
        val dindingKiri = Blok(bx + px * 3, kaki + 2, bz + pz * 3)
        hasil += Langkah(
            berdiri = dalamBerdiri,
            blok = Blok(dindingKiri.x - px, kaki + 2, dindingKiri.z - pz),
            sandaran = dindingKiri,
            sisi = mukaKiri,
            bahan = OBOR
        )
        val dindingKanan = Blok(bx - px * 3, kaki + 2, bz - pz * 3)
        hasil += Langkah(
            berdiri = dalamBerdiri,
            blok = Blok(dindingKanan.x + px, kaki + 2, dindingKanan.z + pz),
            sandaran = dindingKanan,
            sisi = mukaKanan,
            bahan = OBOR
        )

        // 11. Pintu kayu paling akhir (y = kaki; di MCPE 0.6.1 pintu otomatis menempati y & y+1)
        hasil += Langkah(
            berdiri = depan,
            blok = Blok(bx + i0, kaki, bz + k0),
            sandaran = Blok(bx + i0, kaki - 1, bz + k0),
            sisi = 1,
            bahan = PINTU
        )
        // Penanda konteks arah pintu (dipakai juga bila server membedakan orientasi)
        @Suppress("UNUSED_VARIABLE")
        val _mukaPintu = mukaPintu

        return hasil
    }

    /** Menentukan blok sandaran di ring luar (radius + 1) dan sisi hadap ke dalam. */
    private fun attachFromOuter(bx: Int, y: Int, bz: Int, i: Int, k: Int, ring: Int): Pair<Blok, Int> =
        when {
            k == -ring -> Blok(bx + i, y, bz - (ring + 1)) to 3 // +z
            k == ring -> Blok(bx + i, y, bz + (ring + 1)) to 2  // -z
            i == -ring -> Blok(bx - (ring + 1), y, bz + k) to 5 // +x
            else -> Blok(bx + (ring + 1), y, bz + k) to 4       // -x
        }

    private fun faceFor(fx: Int, fz: Int): Int = when {
        fz == -1 -> 2
        fz == 1 -> 3
        fx == -1 -> 4
        else -> 5
    }

    /** Jalan di tanah keliling rumah, atau terbang di atas rumah. */
    fun rute(dari: Titik, ke: Titik): List<Titik> {
        val diTanah = dari.tinggi < 0.1f
        val keTanah = ke.tinggi < 0.1f
        return when {
            diTanah && keTanah -> jalur(dari, ke)
            diTanah -> jalur(dari, depan) + depan.copy(tinggi = ke.tinggi) + ke // lepas landas
            keTanah -> listOf(depan.copy(tinggi = dari.tinggi), depan) + jalur(depan, ke) // mendarat
            else -> listOf(ke)
        }
    }

    /** Titik yang dilewati supaya tidak menembus dinding 7x7. */
    private fun jalur(dari: Titik, ke: Titik): List<Titik> {
        fun diDalam(p: Titik) = max(abs(p.x - cx), abs(p.z - cz)) < 3f
        if (diDalam(dari) && diDalam(ke)) return listOf(ke)
        if (diDalam(ke)) return jalur(dari, depan) + ke
        if (diDalam(dari)) return listOf(depan) + jalur(depan, ke)

        fun tempel(p: Titik): Pair<Float, Float> {
            val x = p.x - cx
            val z = p.z - cz
            return if (abs(x) >= abs(z)) {
                (if (x >= 0) R else -R) to max(-R, min(R, z))
            } else {
                max(-R, min(R, x)) to (if (z >= 0) R else -R)
            }
        }
        fun posisi(q: Pair<Float, Float>): Float {
            val (x, z) = q
            return when {
                z == -R -> x + R
                x == R -> 2 * R + z + R
                z == R -> 4 * R + R - x
                else -> 6 * R + R - z
            }
        }
        val a = tempel(dari)
        val b = tempel(ke)
        val total = 8 * R
        val sa = posisi(a)
        val sb = posisi(b)
        val arah = if ((sb - sa).mod(total) <= total / 2) 1 else -1
        val jarak = (arah * (sb - sa)).mod(total)
        val sudut = listOf(0f to (-R to -R), 2 * R to (R to -R), 4 * R to (R to R), 6 * R to (-R to R))
        val lewat = sudut
            .map { (s, q) -> (arah * (s - sa)).mod(total) to q }
            .filter { it.first > 0f && it.first < jarak }
            .sortedBy { it.first }
            .map { it.second }
        return (listOf(a) + lewat + b).map { Titik(cx + it.first, cz + it.second) } + ke
    }

    companion object {
        const val BATU = 4
        const val PAPAN = 5
        const val KACA = 20
        const val OBOR = 50
        const val PINTU = 324 // item pintu kayu
        private const val R = 4.5f // jarak jalur kerja dari tengah (rumah 7x7)
        private const val TERBANG = 6.5f // tinggi kaki saat memasang atap dak lantai 2
        private const val TERBANG_L2 = 4.2f // tinggi kaki saat memasang lantai pemisah
    }
}

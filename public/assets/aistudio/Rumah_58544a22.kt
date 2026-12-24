package com.example.ai.minecraft

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Titik jalur: x, z, dan tinggi kaki di atas tanah (0 = berjalan, >0 = terbang). */
data class Titik(val x: Float, val z: Float, val tinggi: Float = 0f)

data class Blok(val x: Int, val y: Int, val z: Int)

/** Satu blok rumah: tempat berdiri, posisi blok, blok yang diklik, sisinya, dan bahan. */
data class Langkah(
    val berdiri: Titik,
    val blok: Blok,
    val sandaran: Blok,
    val sisi: Int,
    val bahan: Int
)

/**
 * Rumah 5x5: dinding cobblestone tinggi 3, jendela kaca, atap papan,
 * obor di dalam dan di luar, serta pintu kayu. Port dari steve_bot.py.
 * (bx, kaki, bz) = blok tengah rumah; (ux, uz) = arah pintu.
 */
class Rumah(bx: Int, kaki: Int, bz: Int, private val ux: Int, private val uz: Int) {
    private val cx = bx + 0.5f
    private val cz = bz + 0.5f
    private val depan = Titik(cx + ux * R, cz + uz * R)

    val langkah: List<Langkah> = denah(bx, kaki, bz)

    /** Titik di depan pintu, tempat bot berdiri setelah selesai. */
    val keluar: Titik get() = depan

    private fun denah(bx: Int, kaki: Int, bz: Int): List<Langkah> {
        val keliling = (-2 until 2).map { it to -2 } + (-2 until 2).map { 2 to it } +
            (2 downTo -1).map { it to 2 } + (2 downTo -1).map { -2 to it }
        val hasil = mutableListOf<Langkah>()

        for (t in 0 until 3) {
            for ((i, k) in keliling) {
                if (i == 2 * ux && k == 2 * uz) continue // lubang pintu
                val berdiri = if (abs(i) == 2) {
                    Titik(cx + if (i > 0) R else -R, cz + k)
                } else {
                    Titik(cx + i, cz + if (k > 0) R else -R)
                }
                val jendela = t == 1 && (i == 0 || k == 0)
                hasil += Langkah(
                    berdiri, Blok(bx + i, kaki + t, bz + k), Blok(bx + i, kaki + t - 1, bz + k),
                    1, if (jendela) KACA else BATU
                )
            }
        }

        val i0 = 2 * ux
        val k0 = 2 * uz
        // ambang pintu tidak punya alas, jadi ditempel ke dinding sebelahnya
        hasil += Langkah(
            depan, Blok(bx + i0, kaki + 2, bz + k0),
            Blok(bx + i0 - abs(uz), kaki + 2, bz + k0 - abs(ux)),
            if (uz != 0) 5 else 3, BATU
        )
        // sisi blok yang menghadap ke arah pintu: 2=z- 3=z+ 4=x- 5=x+
        val mukaPintu = when {
            uz == -1 -> 2
            uz == 1 -> 3
            ux == -1 -> 4
            else -> 5
        }
        // obor di dinding belakang
        val belakang = Blok(bx - i0, kaki + 2, bz - k0)
        hasil += Langkah(
            Titik(cx, cz), Blok(belakang.x + ux, kaki + 2, belakang.z + uz), belakang, mukaPintu, OBOR
        )

        // atap dipasang sambil terbang
        val tengah = Titik(cx, cz, TERBANG)
        val atas = kaki + 3
        for ((i, k) in keliling) {
            hasil += Langkah(tengah, Blok(bx + i, atas, bz + k), Blok(bx + i, atas - 1, bz + k), 1, PAPAN)
        }
        val dalam = listOf(-1 to -1, 0 to -1, 1 to -1, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, 0 to 0)
        for ((i, k) in dalam) {
            val (sandaran, muka) = when {
                k == -1 -> Blok(bx + i, atas, bz - 2) to 3
                k == 1 -> Blok(bx + i, atas, bz + 2) to 2
                i == -1 -> Blok(bx - 2, atas, bz) to 5
                i == 1 -> Blok(bx + 2, atas, bz) to 4
                else -> Blok(bx - 1, atas, bz) to 5
            }
            hasil += Langkah(tengah, Blok(bx + i, atas, bz + k), sandaran, muka, PAPAN)
        }

        // obor luar di samping pintu, lalu pintu paling akhir
        val dinding = Blok(bx + i0 + abs(uz), kaki + 1, bz + k0 + abs(ux))
        hasil += Langkah(depan, Blok(dinding.x + ux, kaki + 1, dinding.z + uz), dinding, mukaPintu, OBOR)
        hasil += Langkah(depan, Blok(bx + i0, kaki, bz + k0), Blok(bx + i0, kaki - 1, bz + k0), 1, PINTU)
        return hasil
    }

    /** Jalan di tanah, atau terbang di atas rumah. */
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

    /** Titik yang dilewati supaya tidak menembus dinding. */
    private fun jalur(dari: Titik, ke: Titik): List<Titik> {
        fun diDalam(p: Titik) = max(abs(p.x - cx), abs(p.z - cz)) < 2f
        if (diDalam(dari) && diDalam(ke)) return listOf(ke)
        if (diDalam(ke)) return jalur(dari, depan) + ke
        if (diDalam(dari)) return listOf(depan) + jalur(depan, ke)

        // di luar: ke jalur kerja dulu, lalu memutar lewat sudut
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
        private const val R = 3.5f // jarak jalur kerja dari tengah rumah
        private const val TERBANG = 4.2f // tinggi kaki bot saat memasang atap
    }
}

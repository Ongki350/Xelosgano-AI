package com.example.ai.minecraft

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Jembatan cobblestone sepanjang [panjang] ke arah ([arahX], [arahZ])
 * dengan lebar [lebar] tegak lurus.
 * Memakai ulang [Titik], [Blok], [Langkah] dari Rumah.kt.
 */
class Jembatan(
    bx: Int,
    kaki: Int,
    bz: Int,
    arahX: Int,
    arahZ: Int,
    val panjang: Int = 10,
    val lebar: Int = 2
) {
    private val dx: Int
    private val dz: Int
    private val perpX: Int
    private val perpZ: Int
    private val safePanjang = panjang.coerceAtLeast(1)
    private val safeLebar = lebar.coerceAtLeast(1)
    private val halfLebar = safeLebar / 2

    init {
        when {
            abs(arahX) >= abs(arahZ) && arahX != 0 -> {
                dx = if (arahX > 0) 1 else -1
                dz = 0
            }
            arahZ != 0 -> {
                dx = 0
                dz = if (arahZ > 0) 1 else -1
            }
            else -> {
                dx = 1
                dz = 0
            }
        }
        perpX = -dz
        perpZ = dx
    }

    val langkah: List<Langkah> = denah(bx, kaki, bz)

    /** Titik di ujung jembatan setelah selesai. */
    val keluar: Titik = Titik(
        x = bx + dx * safePanjang + 0.5f,
        z = bz + dz * safePanjang + 0.5f
    )

    private fun denah(bx: Int, kaki: Int, bz: Int): List<Langkah> {
        val hasil = mutableListOf<Langkah>()
        val sideOffset = max(1, safeLebar - halfLebar) + 0.5f
        for (p in 0 until safePanjang) {
            for (w in 0 until safeLebar) {
                val offset = w - halfLebar
                val x = bx + dx * p + perpX * offset
                val z = bz + dz * p + perpZ * offset
                val berdiri = Titik(
                    x = bx + dx * p + perpX * sideOffset + 0.5f,
                    z = bz + dz * p + perpZ * sideOffset + 0.5f
                )
                hasil += Langkah(
                    berdiri = berdiri,
                    blok = Blok(x, kaki, z),
                    sandaran = Blok(x, kaki - 1, z),
                    sisi = 1,
                    bahan = BATU
                )
            }
        }
        return hasil
    }

    /** Jalur sederhana di samping jembatan agar tidak jatuh. */
    fun rute(dari: Titik, ke: Titik): List<Titik> = listOf(ke)

    companion object {
        const val BATU = 4
    }
}

/**
 * Petak kebun ukuran × ukuran dengan placeholder cobblestone (BATU = 4)
 * sampai ID blok farmland tersedia di Minecraft PE 0.6.1.
 */
class Petak(
    bx: Int,
    kaki: Int,
    bz: Int,
    val ukuran: Int = 5
) {
    private val safeUkuran = ukuran.coerceAtLeast(1)
    private val half = safeUkuran / 2

    val langkah: List<Langkah> = denah(bx, kaki, bz)

    /** Titik di depan petak setelah selesai. */
    val keluar: Titik = Titik(
        x = bx + 0.5f,
        z = bz + (safeUkuran - half) + 1.5f
    )

    private fun denah(bx: Int, kaki: Int, bz: Int): List<Langkah> {
        val hasil = mutableListOf<Langkah>()
        for (iz in 0 until safeUkuran) {
            val k = iz - half
            val z = bz + k
            for (ix in 0 until safeUkuran) {
                val i = ix - half
                val x = bx + i
                // Berdiri di baris luar di belakang blok yang sedang dipasang
                val berdiri = Titik(
                    x = x + 0.5f,
                    z = bz - half - 1.5f
                )
                hasil += Langkah(
                    berdiri = berdiri,
                    blok = Blok(x, kaki, z),
                    sandaran = Blok(x, kaki - 1, z),
                    sisi = 1,
                    bahan = BATU
                )
            }
        }
        return hasil
    }

    fun rute(dari: Titik, ke: Titik): List<Titik> = listOf(ke)

    companion object {
        const val BATU = 4
    }
}

/**
 * Pola tambang berbentuk diamond (|i| + |k| <= radius) dari y = kaki sampai kaki - radius.
 * Setiap Langkah memakai bahan = 0 untuk penanda destroy.
 */
class Tambang(
    bx: Int,
    kaki: Int,
    bz: Int,
    val radius: Int = 3
) {
    private val safeRadius = radius.coerceAtLeast(1)

    val langkah: List<Langkah> = denah(bx, kaki, bz)

    /** Titik di tepi area tambang. */
    val keluar: Titik = Titik(
        x = bx + safeRadius + 1.5f,
        z = bz + 0.5f
    )

    private fun denah(bx: Int, kaki: Int, bz: Int): List<Langkah> {
        val hasil = mutableListOf<Langkah>()
        for (y in kaki downTo (kaki - safeRadius)) {
            if (y < 1) break
            for (i in -safeRadius..safeRadius) {
                for (k in -safeRadius..safeRadius) {
                    if (abs(i) + abs(k) <= safeRadius) {
                        val x = bx + i
                        val z = bz + k
                        // Berdiri sedikit di luar blok pada level permukaan tambang
                        val berdiri = Titik(
                            x = x + 0.5f,
                            z = z + 0.5f,
                            tinggi = (y - kaki).toFloat()
                        )
                        hasil += Langkah(
                            berdiri = berdiri,
                            blok = Blok(x, y, z),
                            sandaran = Blok(x, y - 1, z),
                            sisi = 1,
                            bahan = 0
                        )
                    }
                }
            }
        }
        return hasil
    }

    fun rute(dari: Titik, ke: Titik): List<Titik> = listOf(ke)
}

/**
 * Membersihkan area berbentuk diamond (|i| + |k| <= radius) pada y = kaki..kaki+2.
 * Setiap Langkah memakai bahan = 0 untuk penanda destroy.
 */
class ClearArea(
    bx: Int,
    kaki: Int,
    bz: Int,
    val radius: Int = 2
) {
    private val safeRadius = radius.coerceAtLeast(1)

    val langkah: List<Langkah> = denah(bx, kaki, bz)

    /** Titik di tepi area yang dibersihkan. */
    val keluar: Titik = Titik(
        x = bx + safeRadius + 1.5f,
        z = bz + 0.5f
    )

    private fun denah(bx: Int, kaki: Int, bz: Int): List<Langkah> {
        val hasil = mutableListOf<Langkah>()
        for (y in kaki..(kaki + 2)) {
            if (y !in 1..127) continue
            for (i in -safeRadius..safeRadius) {
                for (k in -safeRadius..safeRadius) {
                    if (abs(i) + abs(k) <= safeRadius) {
                        val x = bx + i
                        val z = bz + k
                        val berdiri = Titik(
                            x = bx + (if (i >= 0) safeRadius + 1 else -(safeRadius + 1)) + 0.5f,
                            z = z + 0.5f
                        )
                        hasil += Langkah(
                            berdiri = berdiri,
                            blok = Blok(x, y, z),
                            sandaran = Blok(x, y - 1, z),
                            sisi = 1,
                            bahan = 0
                        )
                    }
                }
            }
        }
        return hasil
    }

    fun rute(dari: Titik, ke: Titik): List<Titik> = listOf(ke)
}

/**
 * Rute interpolasi lurus dengan langkah 0.5 blok menuju koordinat target.
 * Bukan blueprint Langkah.
 */
class GotoRoute(
    val targetX: Float,
    val targetY: Float,
    val targetZ: Float
) {
    fun rute(dari: Titik, refGroundY: Float = 0f): List<Titik> {
        val startY = refGroundY + dari.tinggi
        val dx = targetX - dari.x
        val dy = targetY - startY
        val dz = targetZ - dari.z
        val jarak = sqrt(dx * dx + dy * dy + dz * dz)
        if (jarak < 0.01f) {
            return listOf(Titik(targetX, targetZ, targetY - refGroundY))
        }
        val steps = ceil(jarak / STEP_BLOCKS).toInt().coerceAtLeast(1)
        val hasil = ArrayList<Titik>(steps)
        for (s in 1..steps) {
            val t = s.toFloat() / steps.toFloat()
            val nx = dari.x + dx * t
            val ny = startY + dy * t
            val nz = dari.z + dz * t
            hasil += Titik(nx, nz, ny - refGroundY)
        }
        return hasil
    }

    companion object {
        private const val STEP_BLOCKS = 0.5f
    }
}

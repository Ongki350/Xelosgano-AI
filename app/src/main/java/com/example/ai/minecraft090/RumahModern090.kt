package com.example.ai.minecraft090

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Blueprint rumah modern putih minimalis 5x5 untuk MCPE 0.9.0 build 8:
 * - Dinding utama: Quartz default (155:0) + aksen Chiseled Quartz (155:1) di samping pintu
 * - Sudut: Quartz Pillar (155:2) tinggi 3
 * - Jendela: Glass (20:0) lebar 2 blok di 3 sisi non-pintu (t==1)
 * - Atap dak datar: Quartz (155:0) dengan tepi Stone Brick (98:0) + Glowstone (89:0) di tengah
 * - Teras depan: 3x2 Stone Brick (98:0) + 2 tiang Quartz Pillar tinggi 2 + Torch (50:0) di atas tiang
 * - 2 Torch (50:0) di dinding dalam + Pintu kayu (324:0) di tengah depan
 */
class RumahModern090(bx: Int, kaki: Int, bz: Int, private val ux: Int, private val uz: Int) {
    private val cx = bx.toFloat()
    private val cz = bz.toFloat()
    private val r = Minecraft090Packet.R
    private val terbang = Minecraft090Packet.TERBANG
    private val px = abs(uz)
    private val pz = abs(ux)

    val depan: Titik090 = Titik090(cx + ux * r, cz + uz * r)
    val keluar: Titik090 = Titik090(cx + ux * (r + 2.0f), cz + uz * (r + 2.0f))

    val langkah: List<Langkah090> = denah(bx, kaki, bz)

    private fun denah(bx: Int, kaki: Int, bz: Int): List<Langkah090> {
        // Keliling 5x5 (-2..2) searah jarum jam (16 blok)
        val keliling = (-2 until 2).map { it to -2 } +
            (-2 until 2).map { 2 to it } +
            (2 downTo -1).map { it to 2 } +
            (2 downTo -1).map { -2 to it }

        val i0 = 2 * ux
        val k0 = 2 * uz
        val mukaPintu = when {
            uz == -1 -> 2
            uz == 1 -> 3
            ux == -1 -> 4
            else -> 5
        }

        fun berdiri(i: Int, k: Int): Titik090 = when {
            i == 2 -> Titik090(cx + r, cz + k + 0.5f)
            i == -2 -> Titik090(cx - r, cz + k + 0.5f)
            k == 2 -> Titik090(cx + i + 0.5f, cz + r)
            else -> Titik090(cx + i + 0.5f, cz - r)
        }

        val hasil = mutableListOf<Langkah090>()

        // 1) Dinding 3 tingkat: Quartz default, Quartz Pillar di sudut, Chiseled Quartz aksen depan, Glass lebar 2
        for (t in 0 until 3) {
            for ((i, k) in keliling) {
                if (i == i0 && k == k0) continue // lubang pintu & ambang atas
                val isCorner = abs(i) == 2 && abs(k) == 2
                val dotFront = i * ux + k * uz
                val isDoorSide = dotFront == 2
                val isBackSide = dotFront == -2
                val alongAxis = if (ux != 0) k else i
                val sideAxis = if (ux != 0) i else k

                val (bahan, meta) = when {
                    isCorner -> Minecraft090Packet.ID_QUARTZ to Minecraft090Packet.META_QUARTZ_PILLAR
                    t == 1 && isDoorSide -> Minecraft090Packet.ID_QUARTZ to Minecraft090Packet.META_QUARTZ_CHISELED
                    t == 1 && isBackSide && alongAxis in listOf(-1, 0) ->
                        Minecraft090Packet.ID_GLASS to 0
                    t == 1 && !isDoorSide && !isBackSide && sideAxis in listOf(-1, 0) ->
                        Minecraft090Packet.ID_GLASS to 0
                    else -> Minecraft090Packet.ID_QUARTZ to Minecraft090Packet.META_QUARTZ_DEFAULT
                }

                hasil += Langkah090(
                    berdiri = berdiri(i, k),
                    blok = Blok090(bx + i, kaki + t, bz + k),
                    sandaran = Blok090(bx + i, kaki + t - 1, bz + k),
                    sisi = 1,
                    bahan = bahan,
                    meta = meta
                )
            }
        }

        // 2) Ambang pintu (y = kaki + 2) menempel ke dinding di samping
        val lintelNeighborFace = if (uz != 0) 4 else 2
        hasil += Langkah090(
            berdiri = depan,
            blok = Blok090(bx + i0, kaki + 2, bz + k0),
            sandaran = Blok090(bx + i0 + px, kaki + 2, bz + k0 + pz),
            sisi = lintelNeighborFace,
            bahan = Minecraft090Packet.ID_QUARTZ,
            meta = Minecraft090Packet.META_QUARTZ_DEFAULT
        )

        // 3) 2 Obor dalam di dinding belakang
        val tengahDalam = Titik090(cx, cz)
        for (perp in listOf(-1, 1)) {
            val backWall = Blok090(bx - 2 * ux + perp * px, kaki + 2, bz - 2 * uz + perp * pz)
            hasil += Langkah090(
                berdiri = tengahDalam,
                blok = Blok090(backWall.x + ux, kaki + 2, backWall.z + uz),
                sandaran = backWall,
                sisi = mukaPintu,
                bahan = Minecraft090Packet.ID_TORCH,
                meta = 0
            )
        }

        // 4) Atap dak datar 5x5 (terbang TERBANG = 4.2f)
        val tengahAtas = Titik090(cx, cz, terbang)
        val atas = kaki + 3
        // Tepi Stone Brick (16 blok)
        for ((i, k) in keliling) {
            hasil += Langkah090(
                berdiri = tengahAtas,
                blok = Blok090(bx + i, atas, bz + k),
                sandaran = Blok090(bx + i, atas - 1, bz + k),
                sisi = 1,
                bahan = Minecraft090Packet.ID_STONE_BRICK,
                meta = 0
            )
        }
        // Bagian dalam 3x3: Quartz (8 blok) + Glowstone di tengah (0,0)
        val dalam = listOf(
            Triple(-1, -1, Blok090(bx - 2, atas, bz - 1) to 5),
            Triple(0, -1, Blok090(bx, atas, bz - 2) to 3),
            Triple(1, -1, Blok090(bx + 2, atas, bz - 1) to 4),
            Triple(-1, 0, Blok090(bx - 2, atas, bz) to 5),
            Triple(1, 0, Blok090(bx + 2, atas, bz) to 4),
            Triple(-1, 1, Blok090(bx - 2, atas, bz + 1) to 5),
            Triple(0, 1, Blok090(bx, atas, bz + 2) to 2),
            Triple(1, 1, Blok090(bx + 2, atas, bz + 1) to 4)
        )
        for ((i, k, attach) in dalam) {
            hasil += Langkah090(
                berdiri = tengahAtas,
                blok = Blok090(bx + i, atas, bz + k),
                sandaran = attach.first,
                sisi = attach.second,
                bahan = Minecraft090Packet.ID_QUARTZ,
                meta = Minecraft090Packet.META_QUARTZ_DEFAULT
            )
        }
        // Glowstone lampu utama di tengah atap
        hasil += Langkah090(
            berdiri = tengahAtas,
            blok = Blok090(bx, atas, bz),
            sandaran = Blok090(bx, atas, bz - 1),
            sisi = 3,
            bahan = Minecraft090Packet.ID_GLOWSTONE,
            meta = 0
        )

        // 5) Teras depan 3x2 Stone Brick (d = 3..4, perp = -1..1) + 2 tiang Quartz Pillar tinggi 2 + Torch
        for (d in 3..4) {
            for (perp in -1..1) {
                val tx = bx + d * ux + perp * px
                val tz = bz + d * uz + perp * pz
                hasil += Langkah090(
                    berdiri = keluar,
                    blok = Blok090(tx, kaki, tz),
                    sandaran = Blok090(tx, kaki - 1, tz),
                    sisi = 1,
                    bahan = Minecraft090Packet.ID_STONE_BRICK,
                    meta = 0
                )
            }
        }
        for (perp in listOf(-1, 1)) {
            val tx = bx + 4 * ux + perp * px
            val tz = bz + 4 * uz + perp * pz
            for (t in 1..2) {
                hasil += Langkah090(
                    berdiri = keluar,
                    blok = Blok090(tx, kaki + t, tz),
                    sandaran = Blok090(tx, kaki + t - 1, tz),
                    sisi = 1,
                    bahan = Minecraft090Packet.ID_QUARTZ,
                    meta = Minecraft090Packet.META_QUARTZ_PILLAR
                )
            }
            hasil += Langkah090(
                berdiri = keluar,
                blok = Blok090(tx, kaki + 3, tz),
                sandaran = Blok090(tx, kaki + 2, tz),
                sisi = 1,
                bahan = Minecraft090Packet.ID_TORCH,
                meta = 0
            )
        }

        // 6) Pintu kayu paling akhir
        hasil += Langkah090(
            berdiri = depan,
            blok = Blok090(bx + i0, kaki, bz + k0),
            sandaran = Blok090(bx + i0, kaki - 1, bz + k0),
            sisi = 1,
            bahan = Minecraft090Packet.ID_DOOR_WOOD,
            meta = 0
        )

        return hasil
    }

    /** Rute jalan di tanah mengelilingi footprint 5x5 atau terbang di atas atap. */
    fun rute(dari: Titik090, ke: Titik090): List<Titik090> {
        val diTanah = dari.tinggi < 0.1f
        val keTanah = ke.tinggi < 0.1f
        return when {
            diTanah && keTanah -> jalur(dari, ke)
            diTanah -> jalur(dari, depan) + depan.copy(tinggi = ke.tinggi) + ke
            keTanah -> listOf(depan.copy(tinggi = dari.tinggi), depan) + jalur(depan, ke)
            else -> listOf(ke)
        }
    }

    private fun jalur(dari: Titik090, ke: Titik090): List<Titik090> {
        fun diDalam(p: Titik090) = max(abs(p.x - cx), abs(p.z - cz)) < 2.1f
        if (diDalam(dari) && diDalam(ke)) return listOf(ke)
        val dalam = Titik090(cx, cz)
        if (diDalam(ke)) return jalur(dari, depan) + dalam + ke
        if (diDalam(dari)) return listOf(dalam, depan) + jalur(depan, ke)

        fun tempel(p: Titik090): Pair<Float, Float> {
            val x = p.x - cx
            val z = p.z - cz
            return if (abs(x) >= abs(z)) {
                (if (x >= 0) r else -r) to max(-r, min(r, z))
            } else {
                max(-r, min(r, x)) to (if (z >= 0) r else -r)
            }
        }
        fun posisi(q: Pair<Float, Float>): Float {
            val (x, z) = q
            return when {
                z == -r -> x + r
                x == r -> 2 * r + z + r
                z == r -> 4 * r + r - x
                else -> 6 * r + r - z
            }
        }
        val a = tempel(dari)
        val b = tempel(ke)
        val total = 8 * r
        val sa = posisi(a)
        val sb = posisi(b)
        val arah = if ((sb - sa).mod(total) <= total / 2) 1 else -1
        val jarak = (arah * (sb - sa)).mod(total)
        val sudut = listOf(0f to (-r to -r), 2 * r to (r to -r), 4 * r to (r to r), 6 * r to (-r to r))
        val lewat = sudut
            .map { (s, q) -> (arah * (s - sa)).mod(total) to q }
            .filter { it.first > 0f && it.first < jarak }
            .sortedBy { it.first }
            .map { it.second }
        return (listOf(a) + lewat + b).map { Titik090(cx + it.first, cz + it.second) } + ke
    }
}

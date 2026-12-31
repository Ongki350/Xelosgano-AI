package com.example.ai.minecraft120

import kotlin.random.Random

/** Satu kotak blok. Koordinat relatif: x lebar, y tinggi (0 = lantai), z dalam (0 = depan). */
data class Bagian(
    val x1: Int, val y1: Int, val z1: Int,
    val x2: Int, val y2: Int, val z2: Int,
    val blok: String, val data: Int = 0
)

data class Rancangan(val nama: String, val bagian: List<Bagian>) {
    val lebar get() = bagian.maxOf { it.x2 } + 1
    val tinggi get() = bagian.maxOf { it.y2 } + 1
    val dalam get() = bagian.maxOf { it.z2 } + 1
}

/** Denah rumah dari AI (atau acak), dibaca dengan longgar dan dibatasi supaya aman. */
object Minecraft120Rancang {
    private const val MAKS_XZ = 31
    private const val MAKS_Y = 11
    private const val MAKS_BAGIAN = 60

    private val BLOK = setOf(
        "air", "stone", "cobblestone", "planks", "log", "leaves", "glass", "glass_pane",
        "wool", "carpet", "concrete", "sandstone", "stonebrick", "brick_block",
        "quartz_block", "gold_block", "bookshelf", "glowstone", "torch", "fence"
    )

    val PROMPT = """
Kamu arsitek Minecraft PE 1.2.0. Rancang SATU bangunan sesuai permintaan.
Balas HANYA JSON: {"nama":"...","bagian":[[x1,y1,z1,x2,y2,z2,"blok",data], ...]}
Koordinat bulat mulai dari 0. x = lebar (0..30), y = tinggi (0..10, y=0 lantai), z = kedalaman (0..30, z=0 sisi depan).
Kalau permintaan menyebut ukuran (misalnya 30x30), pakai ukuran itu. Kalau tidak, pakai 7 sampai 13.
Bagian ditulis berurutan: bagian belakangan menimpa yang sebelumnya.
Urutan: lantai, dinding, lubang pintu (blok "air"), jendela, atap, hiasan. Maksimal 40 bagian.
Blok yang boleh: ${BLOK.joinToString(", ")}.
data: planks/log 0..5 (jenis kayu), wool/carpet/concrete 0..15 (warna, 14 merah, 11 biru, 0 putih).
Pintu = lubang "air" 1x2 di dinding depan. Jangan pakai kotak padat besar; rumah harus bisa dimasuki.
Perabot dan obor diletakkan di y=1 atau lebih, jangan di lantai (y=0).
Beri ciri khas sesuai jenis bangunan, disusun dari blok: gereja punya atap miring bertingkat, menara di depan,
dan salib di puncak menara; masjid punya kubah dan menara; kastil punya menara sudut dan pagar di atas.

CONTOH (hanya contoh format, UBAH bentuk, ukuran, bahan, dan atapnya sesukamu):
{"nama":"Pondok Kayu","bagian":[
[0,0,0,6,0,6,"cobblestone",0],
[0,1,0,6,3,0,"planks",0],[0,1,6,6,3,6,"planks",0],[0,1,0,0,3,6,"planks",0],[6,1,0,6,3,6,"planks",0],
[0,1,0,0,3,0,"log",0],[6,1,0,6,3,0,"log",0],[0,1,6,0,3,6,"log",0],[6,1,6,6,3,6,"log",0],
[3,1,0,3,2,0,"air",0],[1,2,0,1,2,0,"glass",0],[5,2,0,5,2,0,"glass",0],
[0,4,0,6,4,6,"brick_block",0],[1,5,1,5,5,5,"brick_block",0],[2,6,2,4,6,4,"brick_block",0],
[1,1,5,2,1,5,"bookshelf",0],[5,1,5,5,1,5,"glowstone",0]]}
""".trimIndent()

    private val POLA = Regex(
        """\[\s*(-?\d+)\s*,\s*(-?\d+)\s*,\s*(-?\d+)\s*,\s*(-?\d+)\s*,\s*(-?\d+)\s*,\s*(-?\d+)\s*,\s*"(?:minecraft:)?([a-z_]+)"\s*(?:,\s*(\d+))?\s*\]"""
    )
    private val POLA_NAMA = Regex(""""(?:nama|name)"\s*:\s*"([^"]{1,40})"""")

    /**
     * Membaca jawaban AI. Sengaja longgar: teks tambahan, ```json, atau jawaban yang
     * terpotong di tengah tetap terbaca selama bagian-bagiannya utuh.
     * null kalau bagiannya terlalu sedikit untuk disebut bangunan.
     */
    fun baca(jawaban: String): Rancangan? {
        val bagian = POLA.findAll(jawaban.lowercase()).mapNotNull { m ->
            val g = m.groupValues
            val n = (1..6).map { g[it].toIntOrNull() ?: return@mapNotNull null }
            val blok = g[7]
            if (blok !in BLOK) return@mapNotNull null
            // obor di lantai melubangi lantai: naikkan satu blok
            val naik = if (blok == "torch" && minOf(n[1], n[4]) <= 0) 1 else 0
            Bagian(
                minOf(n[0], n[3]).coerceIn(0, MAKS_XZ - 1),
                (minOf(n[1], n[4]) + naik).coerceIn(0, MAKS_Y - 1),
                minOf(n[2], n[5]).coerceIn(0, MAKS_XZ - 1),
                maxOf(n[0], n[3]).coerceIn(0, MAKS_XZ - 1),
                (maxOf(n[1], n[4]) + naik).coerceIn(0, MAKS_Y - 1),
                maxOf(n[2], n[5]).coerceIn(0, MAKS_XZ - 1),
                blok, (g[8].toIntOrNull() ?: 0).coerceIn(0, 15)
            )
        }.take(MAKS_BAGIAN).toList()
        if (bagian.count { it.blok != "air" } < 5) return null
        val nama = POLA_NAMA.find(jawaban)?.groupValues?.get(1) ?: "Rumah AI"
        return Rancangan(nama, bagian)
    }

    private val POLA_UKURAN = Regex("""(\d{1,3})\s*[x×*]\s*(\d{1,3})""")

    /** "rumah 30x30" -> (30, 30), dibatasi 5..31. */
    fun ukuran(teks: String): Pair<Int, Int>? = POLA_UKURAN.find(teks.lowercase())?.let {
        it.groupValues[1].toInt().coerceIn(5, MAKS_XZ) to it.groupValues[2].toInt().coerceIn(5, MAKS_XZ)
    }

    /** Cadangan tanpa AI: ukuran (kalau tidak diminta), bahan, dan atap diacak. */
    fun acak(r: Random = Random.Default, ukuran: Pair<Int, Int>? = null): Rancangan {
        data class Gaya(val nama: String, val lantai: String, val dinding: String, val tiang: String, val atap: String)
        val gaya = listOf(
            Gaya("Pondok Kayu", "cobblestone", "planks", "log", "brick_block"),
            Gaya("Vila Putih", "stonebrick", "quartz_block", "log", "concrete"),
            Gaya("Rumah Batu", "planks", "stonebrick", "cobblestone", "planks"),
            Gaya("Rumah Pasir", "stonebrick", "sandstone", "log", "wool"),
            Gaya("Rumah Bata", "planks", "brick_block", "quartz_block", "cobblestone")
        ).random(r)
        val w = ukuran?.first ?: (r.nextInt(3, 6) * 2 + 1)    // 7, 9, 11
        val d = ukuran?.second ?: (r.nextInt(3, 6) * 2 + 1)
        val t = r.nextInt(3, 5)                  // tinggi dinding
        val x = w - 1
        val z = d - 1
        val warna = listOf(14, 11, 13, 1, 12).random(r)
        val dataAtap = if (gaya.atap == "concrete" || gaya.atap == "wool") warna else 0
        val out = mutableListOf<Bagian>()
        fun k(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int, b: String, dt: Int = 0) {
            out.add(Bagian(x1, y1, z1, x2, y2, z2, b, dt))
        }
        k(0, 0, 0, x, 0, z, gaya.lantai)
        k(0, 1, 0, x, t, 0, gaya.dinding); k(0, 1, z, x, t, z, gaya.dinding)
        k(0, 1, 0, 0, t, z, gaya.dinding); k(x, 1, 0, x, t, z, gaya.dinding)
        for (px in listOf(0, x)) for (pz in listOf(0, z)) k(px, 1, pz, px, t, pz, gaya.tiang)
        k(w / 2, 1, 0, w / 2, 2, 0, "air")
        k(1, 2, 0, w / 2 - 2, 2, 0, "glass"); k(w / 2 + 2, 2, 0, x - 1, 2, 0, "glass")
        k(0, 2, 2, 0, 2, z - 2, "glass"); k(x, 2, 2, x, 2, z - 2, "glass")
        // rumah lebar: atap miring tidak muat, jadi atap datar
        when (if (w > 13 || d > 13) 2 else r.nextInt(3)) {
            0 -> {                               // atap limas bertingkat
                var i = 0
                while (i * 2 < minOf(w, d) && t + 1 + i < MAKS_Y) {
                    k(i, t + 1 + i, i, x - i, t + 1 + i, z - i, gaya.atap, dataAtap); i++
                }
            }
            1 -> {                               // atap pelana
                var i = 0
                while (i * 2 < w && t + 1 + i < MAKS_Y) {
                    k(i, t + 1 + i, 0, i, t + 1 + i, z, gaya.atap, dataAtap)
                    k(x - i, t + 1 + i, 0, x - i, t + 1 + i, z, gaya.atap, dataAtap)
                    if (x - i - 1 >= i + 1) {    // tutup segitiga depan & belakang
                        k(i + 1, t + 1 + i, 0, x - i - 1, t + 1 + i, 0, gaya.dinding)
                        k(i + 1, t + 1 + i, z, x - i - 1, t + 1 + i, z, gaya.dinding)
                    }
                    i++
                }
            }
            else -> {                            // atap datar berpagar
                k(0, t + 1, 0, x, t + 1, z, gaya.atap, dataAtap)
                k(0, t + 2, 0, x, t + 2, 0, "fence"); k(0, t + 2, z, x, t + 2, z, "fence")
                k(0, t + 2, 0, 0, t + 2, z, "fence"); k(x, t + 2, 0, x, t + 2, z, "fence")
            }
        }
        k(1, 1, z - 1, 2, 1, z - 1, "bookshelf")
        k(x - 1, 1, z - 1, x - 1, 1, z - 1, "glowstone")
        k(2, 1, 2, x - 2, 1, z - 2, "carpet", warna)
        return Rancangan("${gaya.nama} ${w}x$d", out)
    }

    /** Dipotong per lapis dan per beberapa blok supaya terlihat dibangun sedikit demi sedikit. */
    fun potong(b: Bagian, panjang: Int = 4): List<Bagian> {
        val out = mutableListOf<Bagian>()
        val sepanjangX = (b.x2 - b.x1) >= (b.z2 - b.z1)
        for (y in b.y1..b.y2) {
            if (sepanjangX) {
                for (x in b.x1..b.x2 step panjang) out.add(b.copy(x1 = x, x2 = minOf(x + panjang - 1, b.x2), y1 = y, y2 = y))
            } else {
                for (z in b.z1..b.z2 step panjang) out.add(b.copy(z1 = z, z2 = minOf(z + panjang - 1, b.z2), y1 = y, y2 = y))
            }
        }
        return out
    }
}

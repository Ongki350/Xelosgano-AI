package com.example.ai.minecraft120

import android.util.Log
import com.example.ai.kotensor.otaktiru.MobInfo
import com.example.ai.kotensor.otaktiru.OtakTiruFitur
import com.example.ai.kotensor.otaktiru.OtakTiruInference
import com.example.ai.kotensor.otaktiru.OtakTiruTrainer
import com.example.ai.kotensor.otaktiru.PrediksiTiru
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.util.Locale
import java.util.PriorityQueue
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Mesin bot otonom & klien sesi Minecraft PE 1.2.0 (protokol 137) dengan:
 * - Enkripsi AES-256-CFB8 + ECDH P-384 + JWT ES384
 * - Chat commands (ikuti, diam, sini, jaga, tebang, tas, pedang, lompat, posisi, bantuan)
 * - Mode Presiden + Kuasa (/time, /weather, /give, /kill) + Pidato + Hormat
 * - Istana Negara 21x15x12 (Quartz + Brick via /fill + terbang + A* + hidup di istana)
 */
object Minecraft120Bot {
    private const val TAG = "Minecraft120Bot"
    const val BOT_NAME = "SteveAI"
    val BOT_UUID: UUID = Minecraft120Crypto.uuid3Dns("steveai.lokal")

    private const val WALK_SPEED = 4.3f
    private const val FLY_SPEED = 8.0f
    private const val GRAVITY = 24.0f
    private const val JUMP_SPEED = 8.6f

    private val MONSTER = mapOf(
        32 to "Zombie",
        33 to "Creeper",
        34 to "Skeleton",
        35 to "Spider",
        37 to "Slime",
        39 to "Silverfish",
        40 to "Cave Spider",
        44 to "Zombie Villager",
        45 to "Witch",
        46 to "Stray",
        47 to "Husk",
        48 to "Wither Skeleton"
    )

    private val PEDANG = mapOf(
        276 to 4, // Diamond Sword
        267 to 3, // Iron Sword
        272 to 2, // Stone Sword
        268 to 1, // Wooden Sword
        283 to 1  // Golden Sword
    )

    private val KAYU = setOf(17, 162)
    private val DAUN = setOf(18, 161)
    private val KAPAK = setOf(279, 258, 275, 271, 286)

    private val TEMBUS = setOf(
        0, 6, 8, 9, 10, 11, 27, 28, 30, 31, 32, 37, 38, 39, 40,
        50, 51, 55, 59, 63, 65, 66, 68, 69, 70, 72, 75, 76, 77,
        78, 83, 90, 93, 94, 104, 105, 106, 115, 119, 126, 131,
        132, 141, 142, 143, 147, 148, 149, 150, 171, 175
    )

    private val BAHAYA = setOf(10, 11, 51, 81)

    private val NOMOR_BLOK = mapOf(
        1 to "Batu", 2 to "Rumput", 3 to "Tanah", 4 to "Cobblestone",
        5 to "Papan", 12 to "Pasir", 14 to "Bijih Emas", 15 to "Bijih Besi",
        16 to "Batu Bara", 17 to "Kayu Oak", 18 to "Daun", 20 to "Kaca",
        45 to "Bata", 50 to "Obor", 89 to "Glowstone", 155 to "Quartz",
        162 to "Kayu Acacia", 258 to "Kapak Besi", 267 to "Pedang Besi",
        268 to "Pedang Kayu", 271 to "Kapak Kayu", 272 to "Pedang Batu",
        275 to "Kapak Batu", 276 to "Pedang Diamond", 279 to "Kapak Diamond",
        283 to "Pedang Emas", 286 to "Kapak Emas", 297 to "Roti", 364 to "Steak"
    )

    val KUASA_COMMANDS: Map<String, List<String>> = mapOf(
        "siang" to listOf("/time set day"),
        "malam" to listOf("/time set night"),
        "cerah" to listOf("/weather clear"),
        "hujan" to listOf("/weather rain"),
        "bansos" to listOf(
            "/give @a bread 16",
            "/give @a cooked_beef 8",
            "/give @a torch 16"
        ),
        "senjata" to listOf(
            "/give @a diamond_sword 1",
            "/give @a diamond_chestplate 1",
            "/give @a diamond_helmet 1"
        ),
        "usir_monster" to listOf(
            "/kill @e[type=zombie]",
            "/kill @e[type=skeleton]",
            "/kill @e[type=creeper]",
            "/kill @e[type=spider]"
        )
    )

    private val PIDATO = listOf(
        "Warga sekalian, mari bangun dunia ini dengan damai!",
        "Keamanan dan kesejahteraan rakyat adalah prioritas kita.",
        "Istana Negara berdiri megah sebagai simbol persatuan.",
        "Terus berkarya, jaga kebersamaan, dan selalu waspada!"
    )

    private data class Titik3(val x: Int, val y: Int, val z: Int)

    private data class TaskAction(
        val label: String,
        val targetX: Float? = null,
        val targetY: Float? = null,
        val targetZ: Float? = null,
        val onArrive: (suspend () -> Unit)? = null
    )

    private val botScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var networkJob: Job? = null
    private var movementJob: Job? = null
    private var taskJob: Job? = null

    @Volatile
    private var raknet: Minecraft120RakNet? = null

    @Volatile
    private var sessionCrypto: Minecraft120Crypto.SessionCrypto120? = null

    @Volatile
    private var privKey: BigInteger? = null

    @Volatile
    private var pubKeyB64: String = ""

    @Volatile
    private var connected: Boolean = false

    @Volatile
    private var loggedIn: Boolean = false

    @Volatile
    private var encryptionActive: Boolean = false

    @Volatile
    private var loginSent: Boolean = false

    @Volatile
    private var currentHost: String = Minecraft120Repository.DEFAULT_HOST

    @Volatile
    private var currentPort: Int = Minecraft120Repository.DEFAULT_PORT

    @Volatile
    private var eid: Long = 0L

    @Volatile
    private var posX: Float = 0f

    @Volatile
    private var posY: Float = 64f // kaki Y

    @Volatile
    private var posZ: Float = 0f

    @Volatile
    private var yaw: Float = 0f

    @Volatile
    private var pitch: Float = 0f

    @Volatile
    private var velY: Float = 0f
    private var macetSejak: Long = 0L

    @Volatile
    private var onGround: Boolean = true

    @Volatile
    private var terbang: Boolean = false

    @Volatile
    private var membangun: Boolean = false

    @Volatile
    private var mode: String = "diam"

    @Volatile
    private var presiden: Boolean = false

    @Volatile
    private var operator: Boolean = false

    // ox, oy, oz, fx, fz
    @Volatile
    private var istana: IntArray? = null

    @Volatile
    private var bos: Long? = null

    @Volatile
    private var bosName: String = ""

    @Volatile
    private var slot: Int = 0

    @Volatile
    private var activeCommandLabel: String = "idle"

    @Volatile
    private var pingMs: Long = -1L

    @Volatile
    private var statusMessage: String = "Belum terhubung"

    @Volatile
    private var lastCommandWasAdmin: Boolean = false

    @Volatile
    private var lastAttackTimeMs: Long = 0L

    @Volatile
    private var lastIdleLifeMs: Long = 0L

    @Volatile
    private var lastMoveSendMs: Long = 0L

    @Volatile
    private var lastStatePushMs: Long = 0L

    @Volatile
    private var lastTasMs: Long = 0L

    @Volatile
    private var lastPingMs: Long = 0L

    @Volatile
    private var idUnik: Long = 0L

    @Volatile
    private var sudahSapa: Boolean = false

    // ====================== MODE TIRU (OTAK TIRU TRANSFORMER) ======================
    @Volatile
    private var modeTiru: Boolean = false

    @Volatile
    var otakTiru: OtakTiruInference? = null

    @Volatile
    var tiruIntervalMs: Long = 500L

    @Volatile
    private var tujuanTiru: String = "jelajah"

    @Volatile
    private var lastTiruMs: Long = 0L

    @Volatile
    private var lastTiruLogMs: Long = 0L

    // State pergerakan otomatis Otak Tiru (port `jalani_tiru` steve12.py)
    private var tiruRumah: Titik3? = null
    private var tiruTujuanLangkah: Titik3? = null
    private var tiruLanjut: Pair<Int, Int>? = null
    private var tiruLaju: Float = 4.0f
    private var tiruDiamCount: Int = 0
    private var tiruPitch: Float = 0f
    private var tiruEatingUntilMs: Long = 0L
    private var tiruEatingSlot: Int = 0
    private var tiruEatingItem: ItemSlot120? = null
    private var tiruSusul: Int? = null

    @Volatile
    private var jamDunia: Int = 6000

    @Volatile
    private var hujanAktif: Boolean = false

    @Volatile
    var lastPrediksiTiru: PrediksiTiru? = null
        private set

    private val pemain = ConcurrentHashMap<Long, TrackedPlayer120>()
    private val mob = ConcurrentHashMap<Long, TrackedMob120>()
    private val unik = ConcurrentHashMap<Long, Long>()
    private val barangJatuh = ConcurrentHashMap<Long, DroppedItem120>()
    private val tas = ConcurrentHashMap<Int, ItemSlot120>()
    private val chunk = ConcurrentHashMap<Pair<Int, Int>, Array<ByteArray?>>()
    private val jejak = ArrayDeque<Titik3>()
    private val antrean = CopyOnWriteArrayList<TaskAction>()
    private val currentPath = CopyOnWriteArrayList<Titik3>()

    private fun logInfo(msg: String) {
        Log.d(TAG, msg)
        Minecraft120Repository.addLog(msg, isError = false)
    }

    private fun logError(msg: String) {
        Log.e(TAG, msg)
        Minecraft120Repository.addLog(msg, isError = true)
        Minecraft120Repository.setError(msg)
    }

    suspend fun testConnection(host: String, port: Int): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            val client = Minecraft120RakNet(logger = { m, err ->
                if (err) logError(m) else logInfo(m)
            })
            val result = client.testConnection(host.trim(), port)
            if (result.first) {
                logInfo(result.second)
            } else {
                logError(result.second)
            }
            result
        }

    suspend fun connect(host: String, port: Int): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            disconnect()
            currentHost = host.trim().ifBlank { Minecraft120Repository.DEFAULT_HOST }
            currentPort = port
            statusMessage = "Menghubungkan ke $currentHost:$currentPort..."
            pushState(force = true)

            val client = Minecraft120RakNet(logger = { m, err ->
                if (err) logError(m) else logInfo(m)
            })
            val (ok, msg) = client.connectAndHandshake(currentHost, currentPort)
            if (!ok) {
                statusMessage = msg
                logError(msg)
                pushState(force = true)
                return@withContext false to msg
            }

            raknet = client
            connected = true
            loggedIn = false
            encryptionActive = false
            loginSent = false
            sessionCrypto = null
            statusMessage = "Handshake RakNet v${client.raknetVersion.toInt() and 0xFF} selesai, menunggu login..."

            // Buat kunci ECDH P-384 baru untuk sesi ini
            privKey = Minecraft120Crypto.generatePrivateKey()
            pubKeyB64 = Minecraft120Crypto.kunciPublikB64(privKey!!)
            pushState(force = true)

            startLoops()
            true to msg
        }

    fun disconnect() {
        networkJob?.cancel()
        movementJob?.cancel()
        taskJob?.cancel()
        networkJob = null
        movementJob = null
        taskJob = null

        runCatching { raknet?.close() }
        raknet = null
        sessionCrypto = null
        connected = false
        loggedIn = false
        encryptionActive = false
        loginSent = false
        sudahSapa = false
        membangun = false
        terbang = false
        mode = "diam"
        activeCommandLabel = "idle"
        pemain.clear()
        mob.clear()
        unik.clear()
        barangJatuh.clear()
        tas.clear()
        chunk.clear()
        synchronized(jejak) { jejak.clear() }
        antrean.clear()
        currentPath.clear()
        Minecraft120Repository.clearProgress()
        statusMessage = "Terputus"
        pushState(force = true)
    }

    private fun startLoops() {
        networkJob = botScope.launch {
            val client = raknet ?: return@launch
            while (isActive && connected) {
                val payloads = client.receivePayloads()
                for (raw in payloads) {
                    handleRakNetPayload(client, raw)
                }
                client.retryUnacked()
                if (client.hasTimedOut()) {
                    logError("Minecraft 1.2.0: koneksi timeout (>60s tanpa respon)")
                    statusMessage = "Koneksi timeout"
                    connected = false
                    loggedIn = false
                    pushState(force = true)
                    break
                }
                if (System.currentTimeMillis() - lastStatePushMs > 400L) {
                    pushState(force = false)
                }
            }
        }

        movementJob = botScope.launch {
            var lastMs = System.currentTimeMillis()
            while (isActive && connected) {
                val now = System.currentTimeMillis()
                val dt = ((now - lastMs) / 1000f).coerceIn(0.01f, 0.2f)
                lastMs = now
                if (loggedIn) {
                    if (modeTiru && !membangun) {
                        runCatching { jalaniTiru(dt) }.onFailure { t ->
                            Log.w(TAG, "OtakTiru loop error: ${t.message}")
                        }
                        if (tiruTujuanLangkah == null && !terbang) fisika(dt)
                        if (now - lastMoveSendMs >= 100L) {
                            lastMoveSendMs = now
                            kirimPosisi()
                        }
                    } else {
                        runCatching { gerak(dt) }
                    }
                    if (mode == "jaga" && now - lastTasMs > 3_000L) mintaTas()
                }
                if (now - lastPingMs > 4_000L) {
                    lastPingMs = now
                    raknet?.sendReliableOrdered(byteArrayOf(0x00) + jamBE(), orderChannel = 0)
                }
                delay(50L)
            }
        }
    }

    private fun handleRakNetPayload(client: Minecraft120RakNet, raw: ByteArray) {
        if (raw.isEmpty()) return
        val id = raw[0]
        when (id) {
            0x00.toByte() -> {          // ConnectedPing -> ConnectedPong
                if (raw.size >= 9) {
                    client.sendReliableOrdered(
                        byteArrayOf(0x03) + raw.copyOfRange(1, 9) + jamBE(), orderChannel = 0
                    )
                }
            }
            Minecraft120RakNet.ID_CONNECTION_REQUEST_ACCEPTED -> {
                val (pingT, pongT) = Minecraft120RakNet.parseConnectionAcceptedPing(raw)
                val nic = Minecraft120RakNet.encodeNewIncomingConnection(
                    currentHost,
                    currentPort,
                    pingT,
                    pongT
                )
                client.sendReliableOrdered(nic, orderChannel = 0)
                if (!loginSent) {
                    loginSent = true
                    sendLoginPacket()
                }
            }
            Minecraft120RakNet.ID_DISCONNECT_NOTIFICATION -> {
                logInfo("Minecraft 1.2.0: server memutus koneksi")
                statusMessage = "Server memutus koneksi"
                connected = false
                loggedIn = false
                pushState(force = true)
            }
            Minecraft120Packet.ID_BATCH.toByte() -> {
                bukaBatch(raw.copyOfRange(1, raw.size))
            }
        }
    }

    private fun jamBE(): ByteArray =
        java.nio.ByteBuffer.allocate(8).putLong(System.currentTimeMillis()).array()

    /** Game 1.2.0 tidak mengirim isi tas sendiri: minta lewat transaksi "mismatch". */
    private fun mintaTas() {
        if (!loggedIn) return
        lastTasMs = System.currentTimeMillis()
        kirim(
            Minecraft120Packet.ID_INVENTORY_TRANSACTION,
            Minecraft120Packet.uv(1) + Minecraft120Packet.uv(0)
        )
    }

    private fun sendLoginPacket() {
        val priv = privKey ?: return
        val (chainJson, clientJwt) = Minecraft120Crypto.buildLoginTokens(
            priv = priv,
            pubB64 = pubKeyB64,
            username = BOT_NAME,
            botUuid = BOT_UUID,
            serverAddress = "$currentHost:$currentPort"
        )
        val loginPayload = Minecraft120Packet.encodeLogin(chainJson, clientJwt)
        logInfo("Minecraft 1.2.0: mengirim Login JWT (protokol ${Minecraft120Packet.PROTOKOL})")
        kirim(Minecraft120Packet.ID_LOGIN, loginPayload)
    }

    @Synchronized
    private fun kirim(pid: Int, isi: ByteArray, encryptIfActive: Boolean = true) {
        val client = raknet ?: return
        val batchPlain = Minecraft120Packet.bungkusBatch(listOf(pid to isi))
        val compressed = Minecraft120Packet.kompresZlib(batchPlain, level = 7)
        val body = if (encryptIfActive) {
            val crypto = sessionCrypto
            if (crypto != null) crypto.encryptPacket(compressed) else compressed
        } else {
            compressed
        }
        val packet = ByteArray(body.size + 1)
        packet[0] = Minecraft120Packet.ID_BATCH.toByte()
        System.arraycopy(body, 0, packet, 1, body.size)
        client.sendReliableOrdered(packet, orderChannel = 0)
    }

    private fun bukaBatch(raw: ByteArray) {
        val crypto = sessionCrypto
        val compressed = if (crypto != null) {
            crypto.decryptPacket(raw) ?: run {
                logError("Minecraft 1.2.0: gagal dekripsi AES-256-CFB8 / checksum mismatch")
                return
            }
        } else {
            raw
        }
        val decompressed = runCatching { Minecraft120Packet.dekompresZlib(compressed) }.getOrNull() ?: return
        val packets = Minecraft120Packet.uraiBatch(decompressed)
        for ((pid, payload) in packets) {
            runCatching { proses(pid, payload) }.onFailure { t ->
                Log.w(TAG, "Gagal proses paket 0x${pid.toString(16)}: ${t.message}")
            }
        }
    }

    private fun proses(pid: Int, payload: ByteArray) {
        val b = Baca(payload)
        when (pid) {
            Minecraft120Packet.ID_SERVER_TO_CLIENT_HANDSHAKE -> {
                val jwtToken = b.teks()
                logInfo("Minecraft 1.2.0: ServerToClientHandshake — ECDH P-384")
                val parsed = Minecraft120Crypto.parseServerHandshakeJwt(jwtToken)
                val priv = privKey
                if (parsed != null && priv != null) {
                    val (serverPubB64, salt) = parsed
                    val aesKey = Minecraft120Crypto.deriveAesKey(priv, serverPubB64, salt)
                    if (aesKey != null) {
                        // aktifkan enkripsi dulu: 0x04 di 1.2.0 HARUS sudah terenkripsi
                        sessionCrypto = Minecraft120Crypto.SessionCrypto120(aesKey)
                        encryptionActive = true
                        kirim(
                            Minecraft120Packet.ID_CLIENT_TO_SERVER_HANDSHAKE,
                            Minecraft120Packet.encodeClientToServerHandshake()
                        )
                        logInfo("Minecraft 1.2.0: enkripsi AES-256-CFB8 aktif")
                        pushState(force = true)
                    } else {
                        logError("Minecraft 1.2.0: gagal menghitung kunci bersama ECDH P-384")
                    }
                } else {
                    logError("Minecraft 1.2.0: JWT ServerToClientHandshake tidak valid")
                }
            }

            Minecraft120Packet.ID_PLAY_STATUS -> {
                val status = if (payload.size >= 4) {
                    ((payload[0].toInt() and 0xFF) shl 24) or
                        ((payload[1].toInt() and 0xFF) shl 16) or
                        ((payload[2].toInt() and 0xFF) shl 8) or
                        (payload[3].toInt() and 0xFF)
                } else -1
                when (status) {
                    0 -> {
                        logInfo("Minecraft 1.2.0: login OK (status 0)")
                        statusMessage = "Login OK — memuat dunia..."
                    }
                    3 -> {
                        loggedIn = true
                        statusMessage = "Masuk dunia (${BOT_NAME})"
                        mintaTas()
                        if (!sudahSapa) {
                            sudahSapa = true
                            sendChat("Halo! Ketik bantuan untuk lihat perintah.")
                        }
                        pushState(force = true)
                    }
                    else -> {
                        logError("Minecraft 1.2.0: PlayStatus gagal (status $status)")
                        statusMessage = "Login status: $status"
                    }
                }
            }

            Minecraft120Packet.ID_DISCONNECT -> {
                val hideScreen = b.bool()
                val reason = if (!hideScreen && b.sisa > 0) b.teks() else "Tanpa pesan"
                logError("Minecraft 1.2.0: terputus — $reason")
                statusMessage = "Terputus: $reason"
                connected = false
                loggedIn = false
                pushState(force = true)
            }

            Minecraft120Packet.ID_RESOURCE_PACKS_INFO -> {
                kirim(
                    Minecraft120Packet.ID_RESOURCE_PACK_CLIENT_RESPONSE,
                    Minecraft120Packet.encodeResourcePackClientResponse(3)
                )
            }

            Minecraft120Packet.ID_RESOURCE_PACK_STACK -> {
                kirim(
                    Minecraft120Packet.ID_RESOURCE_PACK_CLIENT_RESPONSE,
                    Minecraft120Packet.encodeResourcePackClientResponse(4)
                )
            }

            Minecraft120Packet.ID_START_GAME -> {
                val uniqueId = b.zzLong()
                val runtimeEid = b.uvLong()
                b.zz() // gamemode
                val (sx, sy, sz) = b.vec()
                eid = runtimeEid
                idUnik = uniqueId
                unik[uniqueId] = runtimeEid
                posX = sx
                posY = sy - Minecraft120Packet.MATA
                posZ = sz
                loggedIn = true
                statusMessage = "Di dunia @ (${posX.toInt()}, ${posY.toInt()}, ${posZ.toInt()})"
                logInfo(
                    String.format(
                        Locale.US,
                        "Minecraft 1.2.0: masuk dunia, eid=%d @ (%.1f, %.1f, %.1f)",
                        eid, posX, posY, posZ
                    )
                )
                kirim(
                    Minecraft120Packet.ID_REQUEST_CHUNK_RADIUS,
                    Minecraft120Packet.encodeRequestChunkRadius(4)
                )
                pushState(force = true)
            }

            Minecraft120Packet.ID_TEXT -> {
                val type = b.byte()
                b.bool() // needsTranslation
                when (type) {
                    1, 7, 8 -> {
                        val nama = b.teks()
                        val pesan = b.teks()
                        if (nama.isNotBlank() && !nama.equals(BOT_NAME, ignoreCase = true)) {
                            dengar(nama, pesan)
                        }
                    }
                    0, 2, 3, 4, 5, 6 -> {
                        val pesan = b.teks()
                        if (pesan.isNotBlank()) {
                            logInfo("Server: $pesan")
                            // sebagian server mengirim chat pemain sebagai teks "<Nama> pesan"
                            val m = Regex("^<([^>]+)> (.+)$").find(pesan)
                            if (type == 0 && m != null) {
                                val (nama, isi) = m.destructured
                                if (!nama.equals(BOT_NAME, ignoreCase = true)) dengar(nama, isi)
                            }
                        }
                    }
                }
            }

            Minecraft120Packet.ID_ADD_PLAYER -> {
                b.ambil(16) // uuid
                val nama = b.teks()
                val uniqueId = b.zzLong()
                val runtimeEid = b.uvLong()
                val (px, py, pz) = b.vec()
                unik[uniqueId] = runtimeEid
                pemain[runtimeEid] = TrackedPlayer120(runtimeEid, nama, px, py, pz)
                if (bos == null && nama.isNotBlank()) {
                    bos = runtimeEid
                    bosName = nama
                }
                logInfo("Pemain masuk: $nama (eid=$runtimeEid)")
                pushState(force = true)
            }

            Minecraft120Packet.ID_ADD_ENTITY -> {
                val uniqueId = b.zzLong()
                val runtimeEid = b.uvLong()
                val typeId = b.uv() and 0xFF   // 1.2 menambah kode golongan di atas ID
                val (mx, my, mz) = b.vec()
                unik[uniqueId] = runtimeEid
                val label = MONSTER[typeId] ?: return
                mob[runtimeEid] = TrackedMob120(runtimeEid, typeId, label, mx, my, mz)
            }

            Minecraft120Packet.ID_REMOVE_ENTITY -> {
                val uniqueId = b.zzLong()
                val runtimeEid = unik.remove(uniqueId) ?: uniqueId
                pemain.remove(runtimeEid)
                mob.remove(runtimeEid)
                barangJatuh.remove(runtimeEid)
                if (bos == runtimeEid) {
                    bos = pemain.keys.firstOrNull()
                    bosName = bos?.let { pemain[it]?.name }.orEmpty()
                }
            }

            Minecraft120Packet.ID_ADD_ITEM_ENTITY -> {
                val uniqueId = b.zzLong()
                val runtimeEid = b.uvLong()
                val item = b.barang()
                val (ix, iy, iz) = b.vec()
                unik[uniqueId] = runtimeEid
                barangJatuh[runtimeEid] = DroppedItem120(runtimeEid, item.id, ix, iy, iz)
            }

            Minecraft120Packet.ID_TAKE_ITEM_ENTITY -> {
                val itemEid = b.uvLong()
                barangJatuh.remove(itemEid)
            }

            Minecraft120Packet.ID_MOVE_ENTITY -> {
                val runtimeEid = b.uvLong()
                val (mx, my, mz) = b.vec()
                mob[runtimeEid]?.let { existing ->
                    mob[runtimeEid] = existing.copy(x = mx, y = my, z = mz)
                }
            }

            Minecraft120Packet.ID_MOVE_PLAYER -> {
                val runtimeEid = b.uvLong()
                val (px, py, pz) = b.vec()
                val pPitch = b.f()
                val pYaw = b.f()
                if (runtimeEid == eid) {
                    posX = px
                    posY = py - Minecraft120Packet.MATA
                    posZ = pz
                    pitch = pPitch
                    yaw = pYaw
                } else {
                    pemain[runtimeEid]?.let { existing ->
                        pemain[runtimeEid] = existing.copy(x = px, y = py - Minecraft120Packet.MATA, z = pz)
                    }
                }
            }

            Minecraft120Packet.ID_SET_TIME -> {
                val rawTime = b.zz()
                val t = rawTime % 24000
                jamDunia = if (t < 0) t + 24000 else t
            }

            Minecraft120Packet.ID_UPDATE_BLOCK -> {
                val (bx, by, bz) = b.posBlok()
                val blockId = b.uv() and 0xFF
                setBlokDi(bx, by, bz, blockId)
            }

            Minecraft120Packet.ID_INVENTORY_CONTENT -> {
                val windowId = b.uv()
                val count = b.uv().coerceIn(0, 64)
                if (windowId == 0) {
                    tas.clear()
                    for (i in 0 until count) {
                        val item = b.barang()
                        if (item.id != 0) tas[i] = item
                    }
                }
            }

            Minecraft120Packet.ID_ADVENTURE_SETTINGS -> {
                b.uvLong() // flags
                val commandPermission = b.uvLong()
                b.uvLong() // flags2
                val playerPermission = b.uvLong()
                b.uvLong() // customFlags
                if (b.i64LE() != idUnik) return
                operator = (commandPermission >= 1) || (playerPermission >= 2)
                pushState(force = true)
            }

            Minecraft120Packet.ID_LEVEL_CHUNK -> {
                val cx = b.zz()
                val cz = b.zz()
                b.uv() // panjang data potongan
                val subCount = b.byte().coerceIn(0, 16)
                val subArray = Array<ByteArray?>(16) { null }
                for (sy in 0 until subCount) {
                    if (b.sisa < 1) break
                    b.byte() // storage version
                    if (b.sisa < 4096) break
                    subArray[sy] = b.ambil(4096)
                    b.ambil(2048) // meta
                }
                chunk[cx to cz] = subArray
            }

            Minecraft120Packet.ID_COMMAND_OUTPUT -> {
                b.uv() // originType
                b.teks() // uuid
                b.byte() // outputType
                val successCount = b.uv()
                val msgCount = b.uv().coerceIn(0, 16)
                val messages = mutableListOf<String>()
                repeat(msgCount) {
                    b.bool()
                    val msgId = b.teks()
                    val pCount = b.uv().coerceIn(0, 16)
                    val params = List(pCount) { b.teks() }
                    if (msgId.isNotBlank()) {
                        messages.add(if (params.isEmpty()) msgId else "$msgId ${params.joinToString(" ")}")
                    }
                }
                val summary = messages.joinToString("; ").ifBlank { "success=$successCount" }
                // "/fill" yang tidak mengubah apa pun (misalnya mengosongkan udara) bukan penolakan
                if (successCount == 0 && !summary.startsWith("commands.fill.")) {
                    if (lastCommandWasAdmin) {
                        val warn = "Command ditolak ($summary) — pastikan Activate Cheats aktif & jadikan SteveAI Operator di MCPE 1.2.0!"
                        logError(warn)
                    } else {
                        logInfo("CommandOutput: $summary")
                    }
                } else {
                    logInfo("CommandOutput OK ($successCount): $summary")
                }
                lastCommandWasAdmin = false
            }

            Minecraft120Packet.ID_PLAYER_STATUS -> {     // 0x2A = SetHealth
                if (b.zz() <= 0) {
                    logInfo("$BOT_NAME mati, hidup lagi")
                    kirim(
                        Minecraft120Packet.ID_PLAYER_ACTION,
                        Minecraft120Packet.encodePlayerAction(eid, 7, 0, 0, 0, 0)
                    )
                }
            }

            0x2D -> {                                     // Respawn
                val (rx, ry, rz) = b.vec()
                posX = rx
                posY = ry - Minecraft120Packet.MATA
                posZ = rz
                currentPath.clear()
                mintaTas()
            }

            Minecraft120Packet.ID_SET_TIME -> Unit
        }
    }

    private fun dengar(siapa: String, pesan: String) {
        val raw = pesan.trim()
        val low = raw.lowercase(Locale.ROOT)
        logInfo("Chat: $siapa $raw")
        Minecraft120Repository.updateCommand("Chat ($siapa): $raw")

        // Catat pengirim sebagai bos terakhir bila ditemukan
        pemain.values.firstOrNull { it.name.equals(siapa, ignoreCase = true) }?.let {
            bos = it.eid
            bosName = it.name
        }

        when {
            low == "ikuti" || low == "follow" -> follow(siapa)
            low == "diam" || low == "stop" -> stop()
            low == "sini" || low == "come" -> come()
            low == "jaga" || low == "guard" -> guard()
            low == "tebang" || low == "chop" -> chop()
            low == "tas" || low == "inv" -> sendChat(bagSummary())
            low == "pedang" -> equipSword()
            low == "lompat" || low == "jump" -> jump()
            low == "posisi" || low == "pos" -> reportPosition()
            low == "bantuan" || low == "help" -> help()
            low == "jadi presiden" -> jadiPresiden()
            low == "bangun istana" -> bangunIstana()
            low == "bangun rumah" -> bangunRumah()
            low == "pulang" -> pulang()
            low == "pidato" -> pidato()
            low == "hormat" -> hormat()
            low.startsWith("kuasa ") -> kuasa(low.removePrefix("kuasa ").trim())
        }
    }

    private fun gerak(dt: Float) {
        val now = System.currentTimeMillis()
        when (mode) {
            "ikuti" -> {
                val target = resolveBos()
                if (target != null) {
                    val dist = hypot(target.x - posX, target.z - posZ)
                    if (dist > 2.4f) {
                        stepToward(target.x, target.y, target.z, dt)
                    } else {
                        lookAt(target.x, target.y + 1.2f, target.z)
                    }
                }
            }
            "jaga" -> {
                jaga()
                val target = resolveBos()
                val nearestMob = findNearestMonster(maxRange = 12f)
                if (nearestMob != null) {
                    val d = hypot(nearestMob.x - posX, nearestMob.z - posZ)
                    if (d > 2.3f) {
                        stepToward(nearestMob.x, nearestMob.y, nearestMob.z, dt)
                    } else {
                        lookAt(nearestMob.x, nearestMob.y + 1f, nearestMob.z)
                    }
                } else if (target != null && hypot(target.x - posX, target.z - posZ) > 3.5f) {
                    stepToward(target.x, target.y, target.z, dt)
                }
            }
            "tugas" -> {
                val nextWp = currentPath.firstOrNull()
                if (nextWp != null) {
                    val wx = nextWp.x + 0.5f
                    val wy = nextWp.y.toFloat()
                    val wz = nextWp.z + 0.5f
                    val d = hypot(wx - posX, wz - posZ)
                    if (d < 0.6f && (!terbang || abs(wy - posY) < 1.2f)) {
                        currentPath.removeAt(0)
                    } else {
                        stepToward(wx, wy, wz, dt)
                    }
                }
            }
            else -> {
                if (istana != null && !membangun && now - lastIdleLifeMs > 7_000L) {
                    lastIdleLifeMs = now
                    hidup()
                }
            }
        }

        // Gravitasi: kalau tidak terbang, SteveAI selalu menempel ke tanah
        if (!terbang) fisika(dt)

        synchronized(jejak) {
            val pt = Titik3(floor(posX).toInt(), floor(posY).toInt(), floor(posZ).toInt())
            if (jejak.isEmpty() || jejak.last() != pt) {
                jejak.addLast(pt)
                if (jejak.size > 600) jejak.removeFirst()
            }
        }

        if (now - lastMoveSendMs >= 100L) {
            lastMoveSendMs = now
            kirimPosisi()
        }
    }

    private fun stepToward(tx: Float, ty: Float, tz: Float, dt: Float) {
        val dx = tx - posX
        val dy = ty - posY
        val dz = tz - posZ
        val hDist = hypot(dx, dz)
        val speed = if (terbang) FLY_SPEED else WALK_SPEED
        if (hDist > 0.05f) {
            val step = (speed * dt).coerceAtMost(hDist)
            val nx = posX + (dx / hDist) * step
            val nz = posZ + (dz / hDist) * step
            lookAt(tx, ty + 1.0f, tz)
            when {
                terbang || bisaMasuk(nx, nz) -> { posX = nx; posZ = nz; macetSejak = 0L }
                // terhalang dinding: coba geser menyusuri salah satu sumbu
                abs(dx) > 0.3f && bisaMasuk(nx, posZ) -> posX = nx
                abs(dz) > 0.3f && bisaMasuk(posX, nz) -> posZ = nz
            }
            // buntu lebih dari 3 detik: pindah langsung ke tujuan supaya tidak tertinggal
            if (!terbang && !bisaMasuk(nx, nz)) {
                val kini = System.currentTimeMillis()
                if (macetSejak == 0L) macetSejak = kini
                if (kini - macetSejak > 3_000L) {
                    posX = tx; posY = ty; posZ = tz
                    velY = 0f
                    macetSejak = 0L
                }
            }
        }
        if (terbang && abs(dy) > 0.05f) {
            val stepY = (speed * dt).coerceAtMost(abs(dy))
            posY += if (dy > 0f) stepY else -stepY
        } else if (!terbang && hDist > 0.05f && !adaPeta(posX, posZ)) {
            // peta di sini belum diterima: ikuti ketinggian tujuan
            posY += dy.coerceIn(-speed * dt, speed * dt)
        }
    }

    private fun adaPeta(x: Float, z: Float): Boolean =
        chunk.containsKey((floor(x).toInt() shr 4) to (floor(z).toInt() shr 4))

    private fun lega(x: Int, y: Int, z: Int): Boolean = TEMBUS.contains(blokDi(x, y, z))

    /** Blok yang bisa dipijak: benda padat, atau permukaan air (berenang). */
    private fun pijakan(x: Int, y: Int, z: Int): Boolean {
        val id = blokDi(x, y, z)
        return id == 8 || id == 9 || !TEMBUS.contains(id)
    }

    /** Boleh melangkah ke kolom (x,z)? Naik paling tinggi 1 blok, turun bebas. */
    private fun bisaMasuk(x: Float, z: Float): Boolean {
        if (!adaPeta(x, z)) return true
        val bx = floor(x).toInt()
        val bz = floor(z).toInt()
        val y = floor(posY + 0.01f).toInt()
        if (lega(bx, y, bz) && lega(bx, y + 1, bz)) return true
        return lega(bx, y + 1, bz) && lega(bx, y + 2, bz)   // anak tangga 1 blok
    }

    private fun fisika(dt: Float) {
        if (!adaPeta(posX, posZ)) { velY = 0f; onGround = true; return }
        val bx = floor(posX).toInt()
        val bz = floor(posZ).toInt()
        var lantai = floor(posY + 0.01f).toInt()
        if (!lega(bx, lantai, bz)) lantai++                  // ada anak tangga, naik
        while (lantai > 1 && !pijakan(bx, lantai - 1, bz)) lantai--
        val tanah = lantai.toFloat()

        if (velY > 0f || posY > tanah + 0.001f) {             // melompat atau jatuh
            velY = (velY - GRAVITY * dt).coerceAtLeast(-30f)
            posY += velY * dt
            if (velY <= 0f && posY <= tanah) { posY = tanah; velY = 0f }
        } else {                                              // di tanah / naik tangga
            posY = if (posY < tanah) minOf(tanah, posY + 8f * dt) else tanah
            velY = 0f
        }
        onGround = velY == 0f
    }

    private fun lookAt(tx: Float, ty: Float, tz: Float) {
        val dx = tx - posX
        val dy = ty - (posY + Minecraft120Packet.MATA)
        val dz = tz - posZ
        val h = sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
        yaw = Math.toDegrees(atan2(-dx.toDouble(), dz.toDouble())).toFloat()
        pitch = Math.toDegrees(-atan2(dy.toDouble(), h.toDouble())).toFloat()
    }

    private fun kirimPosisi() {
        if (!loggedIn || eid == 0L) return
        kirim(
            Minecraft120Packet.ID_MOVE_PLAYER,
            Minecraft120Packet.encodeMovePlayer(
                eid = eid,
                x = posX,
                yWithEye = posY + Minecraft120Packet.MATA,
                z = posZ,
                pitch = pitch,
                yaw = yaw,
                headYaw = yaw,
                mode = 0,
                onGround = velY <= 0f
            )
        )
    }

    private fun blokDi(x: Int, y: Int, z: Int): Int {
        if (y !in 0..255) return 0
        val cx = x shr 4
        val cz = z shr 4
        val sy = y shr 4
        val sub = chunk[cx to cz]?.getOrNull(sy) ?: return 0
        val lx = x and 15
        val ly = y and 15
        val lz = z and 15
        return sub[(lx shl 8) or (lz shl 4) or ly].toInt() and 0xFF
    }

    private fun setBlokDi(x: Int, y: Int, z: Int, blockId: Int) {
        if (y !in 0..255) return
        val cx = x shr 4
        val cz = z shr 4
        val sy = y shr 4
        val sub = chunk[cx to cz]?.getOrNull(sy) ?: return
        val lx = x and 15
        val ly = y and 15
        val lz = z and 15
        sub[(lx shl 8) or (lz shl 4) or ly] = blockId.toByte()
    }

    private fun bisaBerdiri(x: Int, y: Int, z: Int): Boolean {
        val below = blokDi(x, y - 1, z)
        val feet = blokDi(x, y, z)
        val head = blokDi(x, y + 1, z)
        return !TEMBUS.contains(below) && !BAHAYA.contains(below) &&
            TEMBUS.contains(feet) && TEMBUS.contains(head)
    }

    private fun sekitar(p: Titik3): List<Titik3> {
        val dirs = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        val out = mutableListOf<Titik3>()
        for ((dx, dz) in dirs) {
            val nx = p.x + dx
            val nz = p.z + dz
            for (dy in listOf(0, 1, -1)) {
                val ny = p.y + dy
                if (ny in 1..254 && bisaBerdiri(nx, ny, nz)) {
                    out.add(Titik3(nx, ny, nz))
                    break
                }
            }
        }
        return out
    }

    private fun cariJalan(start: Titik3, goal: Titik3, maxIter: Int = 350): List<Titik3> {
        if (chunk.isEmpty()) return cariJalanBebas(start, goal)
        data class Node(val pos: Titik3, val f: Int)
        val open = PriorityQueue<Node>(compareBy { it.f })
        val gScore = HashMap<Titik3, Int>()
        val parent = HashMap<Titik3, Titik3>()
        gScore[start] = 0
        open.add(Node(start, manhattan(start, goal)))

        var iter = 0
        while (open.isNotEmpty() && iter++ < maxIter) {
            val curr = open.poll()?.pos ?: break
            if (manhattan(curr, goal) <= 1) {
                val path = mutableListOf<Titik3>()
                var cur: Titik3? = curr
                while (cur != null && cur != start) {
                    path.add(cur)
                    cur = parent[cur]
                }
                return path.reversed()
            }
            for (nb in sekitar(curr)) {
                val tentG = (gScore[curr] ?: Int.MAX_VALUE) + 1
                if (tentG < (gScore[nb] ?: Int.MAX_VALUE)) {
                    parent[nb] = curr
                    gScore[nb] = tentG
                    open.add(Node(nb, tentG + manhattan(nb, goal)))
                }
            }
        }
        return cariJalanBebas(start, goal)
    }

    private fun cariJalanBebas(start: Titik3, goal: Titik3): List<Titik3> {
        val steps = maxOf(abs(goal.x - start.x), abs(goal.z - start.z)).coerceIn(1, 32)
        val out = mutableListOf<Titik3>()
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            out.add(
                Titik3(
                    start.x + ((goal.x - start.x) * t).toInt(),
                    start.y + ((goal.y - start.y) * t).toInt(),
                    start.z + ((goal.z - start.z) * t).toInt()
                )
            )
        }
        return out
    }

    private fun manhattan(a: Titik3, b: Titik3): Int =
        abs(a.x - b.x) + abs(a.y - b.y) + abs(a.z - b.z)

    private fun resolveBos(): TrackedPlayer120? {
        val id = bos
        if (id != null) {
            pemain[id]?.let { return it }
        }
        return pemain.values.minByOrNull { hypot(it.x - posX, it.z - posZ) }
    }

    private fun findNearestMonster(maxRange: Float): TrackedMob120? =
        mob.values
            .filter { hypot(it.x - posX, it.z - posZ) <= maxRange }
            .minByOrNull { hypot(it.x - posX, it.z - posZ) }

    private fun jaga() {
        val now = System.currentTimeMillis()
        if (now - lastAttackTimeMs < 650L) return
        val target = findNearestMonster(maxRange = 3.8f) ?: return
        lastAttackTimeMs = now
        ambilPedang()
        pukul(target.eid)
    }

    private fun pukul(targetEid: Long) {
        val held = tas[slot] ?: ItemSlot120()
        kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
        kirim(
            Minecraft120Packet.ID_INVENTORY_TRANSACTION,
            Minecraft120Packet.encodeAttackEntityTransaction(
                targetEid = targetEid,
                hotbarSlot = slot,
                item = held,
                playerX = posX,
                playerY = posY + Minecraft120Packet.MATA,
                playerZ = posZ
            )
        )
        mob[targetEid]?.let { m ->
            logInfo("Serang ${m.name} (eid=$targetEid)")
        }
    }

    private fun ambilPedang(): Boolean {
        val best = tas.entries
            .filter { PEDANG.containsKey(it.value.id) }
            .maxByOrNull { PEDANG[it.value.id] ?: 0 }
            ?: return false
        slot = best.key.coerceIn(0, 8)
        kirim(
            Minecraft120Packet.ID_MOB_EQUIPMENT,
            Minecraft120Packet.encodeMobEquipment(eid, best.value, best.key, slot)
        )
        return true
    }

    private fun pilihKapak() {
        val axe = tas.entries.firstOrNull { KAPAK.contains(it.value.id) } ?: return
        slot = axe.key.coerceIn(0, 8)
        kirim(
            Minecraft120Packet.ID_MOB_EQUIPMENT,
            Minecraft120Packet.encodeMobEquipment(eid, axe.value, axe.key, slot)
        )
    }

    private suspend fun hancurkan(x: Int, y: Int, z: Int) {
        val held = tas[slot] ?: ItemSlot120()
        lookAt(x + 0.5f, y + 0.5f, z + 0.5f)
        kirimPosisi()
        kirim(Minecraft120Packet.ID_PLAYER_ACTION, Minecraft120Packet.encodePlayerAction(eid, 0, x, y, z, 1))
        kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
        delay(350L)
        kirim(Minecraft120Packet.ID_PLAYER_ACTION, Minecraft120Packet.encodePlayerAction(eid, 2, x, y, z, 1))
        kirim(
            Minecraft120Packet.ID_INVENTORY_TRANSACTION,
            Minecraft120Packet.encodeUseItemTransaction(
                x = x, y = y, z = z, face = 1,
                hotbarSlot = slot, item = held,
                playerX = posX, playerY = posY + Minecraft120Packet.MATA, playerZ = posZ,
                actionType = 2
            )
        )
        setBlokDi(x, y, z, 0)
    }

    private fun sendCmd(cmd: String, admin: Boolean = true) {
        lastCommandWasAdmin = admin
        kirim(
            Minecraft120Packet.ID_COMMAND_REQUEST,
            Minecraft120Packet.encodeCommandRequest(cmd, BOT_UUID)
        )
    }

    // ====================== PUBLIC API ======================

    fun follow(playerName: String = "") {
        if (playerName.isNotBlank()) {
            pemain.values.firstOrNull { it.name.equals(playerName, ignoreCase = true) }?.let {
                bos = it.eid
                bosName = it.name
            }
        }
        mode = "ikuti"
        activeCommandLabel = "ikuti"
        val label = bosName.ifBlank { "user" }
        logInfo("$BOT_NAME mengikuti $label")
        Minecraft120Repository.updateResponse("$BOT_NAME mengikuti $label")
        pushState(force = true)
    }

    fun stop() {
        taskJob?.cancel()
        taskJob = null
        currentPath.clear()
        antrean.clear()
        membangun = false
        terbang = false
        mode = "diam"
        activeCommandLabel = "diam"
        Minecraft120Repository.clearProgress()
        logInfo("$BOT_NAME berhenti (diam)")
        Minecraft120Repository.updateResponse("$BOT_NAME diam")
        pushState(force = true)
    }

    fun come() {
        val target = resolveBos() ?: run {
            logInfo("Tidak ada pemain untuk didatangi")
            return
        }
        mode = "tugas"
        activeCommandLabel = "sini"
        val start = Titik3(floor(posX).toInt(), floor(posY).toInt(), floor(posZ).toInt())
        val goal = Titik3(floor(target.x).toInt(), floor(target.y).toInt(), floor(target.z).toInt())
        currentPath.clear()
        currentPath.addAll(cariJalan(start, goal))
        logInfo("$BOT_NAME menuju ${target.name} (${currentPath.size} langkah)")
        Minecraft120Repository.updateResponse("Menuju ${target.name}")
        pushState(force = true)
    }

    fun guard() {
        mode = "jaga"
        activeCommandLabel = "jaga"
        mintaTas()
        ambilPedang()
        logInfo("$BOT_NAME mode Jaga aktif (auto-serang monster)")
        Minecraft120Repository.updateResponse("Mode Jaga aktif")
        pushState(force = true)
    }

    fun chop() {
        if (!loggedIn) return
        taskJob?.cancel()
        taskJob = botScope.launch {
            mode = "tugas"
            activeCommandLabel = "tebang"
            pilihKapak()
            val bx = floor(posX).toInt()
            val by = floor(posY).toInt()
            val bz = floor(posZ).toInt()

            val logs = mutableListOf<Titik3>()
            for (dy in -1..6) {
                for (dx in -14..14) {
                    for (dz in -14..14) {
                        val bId = blokDi(bx + dx, by + dy, bz + dz)
                        if (KAYU.contains(bId)) {
                            logs.add(Titik3(bx + dx, by + dy, bz + dz))
                        }
                    }
                }
            }

            if (logs.isEmpty()) {
                val msg = "Tidak ditemukan batang kayu di chunk sekitar — mendekatlah ke pohon"
                logInfo("Minecraft 1.2.0: $msg")
                Minecraft120Repository.updateResponse(msg)
                mode = "diam"
                activeCommandLabel = "idle"
                pushState(force = true)
                return@launch
            }

            val root = logs.minByOrNull { abs(it.x - bx) + abs(it.z - bz) + abs(it.y - by) }!!
            val treeColumn = logs
                .filter { abs(it.x - root.x) <= 1 && abs(it.z - root.z) <= 1 }
                .sortedBy { it.y }
                .take(12)

            val total = treeColumn.size
            Minecraft120Repository.updateProgress("Tebang Pohon", 0, total, "Menuju pohon...")

            val start = Titik3(bx, by, bz)
            val approach = Titik3(root.x + 1, root.y, root.z)
            currentPath.clear()
            currentPath.addAll(cariJalan(start, approach))
            var waitTicks = 0
            while (currentPath.isNotEmpty() && isActive && waitTicks++ < 80) {
                delay(150L)
            }

            treeColumn.forEachIndexed { idx, logPos ->
                if (!isActive) return@launch
                hancurkan(logPos.x, logPos.y, logPos.z)
                val done = idx + 1
                val msg = "Minecraft 1.2.0: tebang pohon — $done/$total batang"
                logInfo(msg)
                Minecraft120Repository.updateProgress("Tebang Pohon", done, total, "$done/$total batang")
                delay(150L)
            }

            mintaTas()
            Minecraft120Repository.clearProgress()
            mode = "diam"
            activeCommandLabel = "idle"
            Minecraft120Repository.updateResponse("Selesai menebang $total batang")
            pushState(force = true)
        }
    }

    fun equipSword() {
        val ok = ambilPedang()
        val msg = if (ok) "Pedang dipegang (slot $slot)" else "Tidak ada pedang di tas"
        logInfo(msg)
        Minecraft120Repository.updateResponse(msg)
        pushState(force = true)
    }

    fun jump() {
        if (!loggedIn) return
        if (onGround || terbang) {
            terbang = false
            velY = JUMP_SPEED
            onGround = false
            kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
            logInfo("$BOT_NAME melompat")
            Minecraft120Repository.updateResponse("$BOT_NAME melompat")
        }
    }

    fun reportPosition() {
        val msg = String.format(Locale.US, "Posisi %s: (%.1f, %.1f, %.1f)", BOT_NAME, posX, posY, posZ)
        sendChat(msg)
        logInfo(msg)
    }

    fun help() {
        val msg = "Perintah: ikuti, diam, sini, jaga, tebang, tas, pedang, lompat, posisi, jadi presiden, bangun istana, bangun rumah, pulang, kuasa <siang|malam|cerah|hujan|bansos|senjata|usir_monster>, pidato, hormat"
        sendChat(msg)
        logInfo(msg)
    }

    fun bagSummary(): String {
        if (tas.isEmpty()) return "Tas kosong"
        val summary = tas.values
            .groupBy { NOMOR_BLOK[it.id] ?: "ID:${it.id}" }
            .entries
            .take(8)
            .joinToString(", ") { "${it.key} x${it.value.size}" }
        return "Isi tas: $summary"
    }

    fun jadiPresiden() {
        presiden = true
        activeCommandLabel = "presiden"
        val msg = "Saya $BOT_NAME, Presiden baru! Gunakan perintah kuasa/pidato/hormat/bangun istana."
        sendChat(msg)
        logInfo("Minecraft 1.2.0: $BOT_NAME resmi menjadi Presiden")
        Minecraft120Repository.updateResponse("Mode Presiden aktif")
        pushState(force = true)
    }

    fun kuasa(kata: String) {
        val key = kata.trim().lowercase(Locale.ROOT).replace(" ", "_")
        val cmds = KUASA_COMMANDS[key]
        if (cmds == null) {
            val valid = KUASA_COMMANDS.keys.joinToString(", ")
            logError("Kuasa '$kata' tidak dikenal. Pilihan: $valid")
            return
        }
        if (!presiden) presiden = true
        activeCommandLabel = "kuasa:$key"
        logInfo("Minecraft 1.2.0: menjalankan Kuasa '$key' (${cmds.size} perintah)")
        cmds.forEach { cmd -> sendCmd(cmd, admin = true) }
        sendChat("Titah Presiden: kuasa $key dilaksanakan!")
        Minecraft120Repository.updateResponse("Kuasa $key dijalankan")
        pushState(force = true)
    }

    fun pidato() {
        val kalimat = PIDATO[(System.currentTimeMillis() / 1000L).toInt().mod(PIDATO.size)]
        sendChat("[Presiden $BOT_NAME] $kalimat")
        kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
        logInfo("Pidato: $kalimat")
        Minecraft120Repository.updateResponse(kalimat)
    }

    fun hormat() {
        kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
        sendChat("*$BOT_NAME memberi hormat!*")
        logInfo("$BOT_NAME memberi hormat")
        Minecraft120Repository.updateResponse("$BOT_NAME memberi hormat")
    }

    fun bangunIstana() {
        if (!loggedIn || membangun) return
        taskJob?.cancel()
        taskJob = botScope.launch {
            membangun = true
            terbang = true
            mode = "tugas"
            activeCommandLabel = "istana"
            val target = resolveBos()
            val baseX = floor((target?.x ?: posX) + 4f).toInt()
            val baseY = floor(target?.y ?: posY).toInt().coerceIn(4, 120)
            val baseZ = floor((target?.z ?: posZ) + 4f).toInt()

            // Istana 21 (x: 0..20) x 15 (z: 0..14) x 12 (y: 0..11)
            val x1 = baseX
            val x2 = baseX + 20
            val y1 = baseY
            val y2 = baseY + 11
            val z1 = baseZ
            val z2 = baseZ + 14

            val cmds = listOf(
                // 25%: Ratakan ruang, fondasi bata, lantai quartz
                "/fill $x1 ${y1 - 1} $z1 $x2 ${y1 - 1} $z2 brick_block 0",
                "/fill $x1 $y1 $z1 $x2 $y2 $z2 air 0",
                "/fill $x1 $y1 $z1 $x2 $y1 $z2 quartz_block 0",
                // Karpet merah kerajaan & tangga depan
                "/fill ${x1 + 9} $y1 ${z1 + 1} ${x1 + 11} $y1 ${z2 - 2} carpet 14",
                // 50%: Dinding luar Quartz + rangka kosong
                "/fill $x1 ${y1 + 1} $z1 $x2 ${y1 + 6} $z2 quartz_block 0 hollow",
                // Tiang Quartz Pillar di 4 sudut + fasad depan
                "/fill $x1 $y1 $z1 $x1 ${y1 + 8} $z1 quartz_block 2",
                "/fill $x2 $y1 $z1 $x2 ${y1 + 8} $z1 quartz_block 2",
                "/fill $x1 $y1 $z2 $x1 ${y1 + 8} $z2 quartz_block 2",
                "/fill $x2 $y1 $z2 $x2 ${y1 + 8} $z2 quartz_block 2",
                "/fill ${x1 + 6} ${y1 + 1} $z1 ${x1 + 6} ${y1 + 6} $z1 quartz_block 2",
                "/fill ${x1 + 14} ${y1 + 1} $z1 ${x1 + 14} ${y1 + 6} $z1 quartz_block 2",
                // 75%: Jendela kaca lebar, pintu gerbang utama, atap tingkat 2 & menara
                "/fill ${x1 + 2} ${y1 + 2} $z1 ${x1 + 4} ${y1 + 4} $z1 glass 0",
                "/fill ${x1 + 16} ${y1 + 2} $z1 ${x1 + 18} ${y1 + 4} $z1 glass 0",
                "/fill ${x1 + 9} ${y1 + 1} $z1 ${x1 + 11} ${y1 + 4} $z1 air 0",
                "/fill ${x1 + 4} ${y1 + 2} $z2 ${x1 + 16} ${y1 + 4} $z2 glass 0",
                "/fill $x1 ${y1 + 7} $z1 $x2 ${y1 + 7} $z2 brick_block 0",
                // 100%: Kubah / lantai atas + Glowstone + tahta emas
                "/fill ${x1 + 5} ${y1 + 8} ${z1 + 3} ${x2 - 5} ${y1 + 10} ${z2 - 3} quartz_block 0 hollow",
                "/fill ${x1 + 5} $y2 ${z1 + 3} ${x2 - 5} $y2 ${z2 - 3} quartz_block 1",
                "/fill ${x1 + 3} ${y1 + 6} ${z1 + 3} ${x1 + 3} ${y1 + 6} ${z2 - 3} glowstone 0",
                "/fill ${x2 - 3} ${y1 + 6} ${z1 + 3} ${x2 - 3} ${y1 + 6} ${z2 - 3} glowstone 0",
                "/fill ${x1 + 9} ${y1 + 1} ${z2 - 3} ${x1 + 11} ${y1 + 2} ${z2 - 2} gold_block 0"
            )

            // Terbang ke atas istana sambil membangun
            posX = (x1 + 10).toFloat()
            posY = (y1 + 10).toFloat()
            posZ = (z1 - 3).toFloat()
            kirimPosisi()

            val total = cmds.size
            var lastMilestone = 0
            sendChat("Membangun Istana Negara 21x15x12 (Quartz + Brick)...")
            logInfo("Minecraft 1.2.0: mulai membangun Istana Negara ($total perintah /fill)")
            Minecraft120Repository.updateProgress("Istana Negara", 0, total, "Memulai konstruksi...")

            cmds.forEachIndexed { idx, cmd ->
                if (!isActive) return@launch
                sendCmd(cmd, admin = true)
                val done = idx + 1
                val pct = (done * 100) / total
                Minecraft120Repository.updateProgress("Istana Negara", done, total, "$pct% selesai")
                val milestone = when {
                    pct >= 100 -> 100
                    pct >= 75 -> 75
                    pct >= 50 -> 50
                    pct >= 25 -> 25
                    else -> 0
                }
                if (milestone > lastMilestone) {
                    lastMilestone = milestone
                    logInfo("Minecraft 1.2.0: istana $milestone% selesai")
                }
                // Geser posisi terbang agar terlihat membangun dari udara
                posX = (x1 + (idx * 2) % 20).toFloat()
                posY = (y1 + 9 + (idx % 3)).toFloat()
                posZ = (z1 - 2 + (idx % 12)).toFloat()
                kirimPosisi()
                delay(220L)
            }

            istana = intArrayOf(x1, y1, z1, x1 + 10, z1 + 7)
            terbang = false
            membangun = false
            mode = "diam"
            activeCommandLabel = "idle"
            Minecraft120Repository.clearProgress()
            sendChat("Istana Negara 21x15x12 selesai dibangun!")
            Minecraft120Repository.updateResponse("Istana Negara selesai @ ($x1, $y1, $z1)")
            keIstana()
            pushState(force = true)
        }
    }

    // ====================== RUMAH DARI DENAH (AI atau acak) ======================

    /** Blok buatan orang. Kalau ada di area bangun, pembangunan dibatalkan. */
    private val BUATAN = setOf(4, 5, 20, 35, 41, 42, 43, 44, 45, 47, 50, 53, 54, 58, 61, 62, 64,
        85, 89, 98, 102, 155, 156, 171, 236)

    fun bangunRumah(rancangan: Rancangan? = null) {
        if (!loggedIn || membangun) return
        val r = rancangan ?: Minecraft120Rancang.acak()
        val target = resolveBos()
        // depan rumah (z = 0) menghadap pemain
        val x0 = floor(target?.x ?: posX).toInt() - r.lebar / 2
        val y0 = (floor((target?.y ?: posY) + 0.01f).toInt() - 1).coerceIn(2, 110)
        val z0 = floor(target?.z ?: posZ).toInt() + 4
        for (x in x0 until x0 + r.lebar) for (z in z0 until z0 + r.dalam) {
            for (y in y0 until y0 + r.tinggi) {
                if (blokDi(x, y, z) in BUATAN) {
                    sendChat("Di depanmu sudah ada bangunan. Pindah ke tanah kosong dulu ya.")
                    logError("Bangun rumah dibatalkan: ada bangunan di ($x, $y, $z)")
                    return
                }
            }
        }
        taskJob?.cancel()
        membangun = true
        activeCommandLabel = "rumah"
        taskJob = botScope.launch {
            try {
                currentPath.clear()
                mode = "tugas"
                terbang = true
                val x2 = x0 + r.lebar - 1
                val z2 = z0 + r.dalam - 1
                sendChat("Saya mau bangun ${r.nama} (${r.lebar}x${r.dalam}).")
                sendCmd("/fill $x0 ${y0 + 1} $z0 $x2 ${y0 + r.tinggi - 1} $z2 air 0", admin = true)
                val panjang = if (maxOf(r.lebar, r.dalam) > 13) 10 else 4   // rumah besar: potongan lebih panjang
                val potongan = r.bagian.flatMap { Minecraft120Rancang.potong(it, panjang) }
                Minecraft120Repository.updateProgress(r.nama, 0, potongan.size, "Memulai...")
                potongan.forEachIndexed { i, p ->
                    if (!isActive || !loggedIn) return@launch
                    datangi(x0, y0, z0, r, p)
                    lookAt(x0 + (p.x1 + p.x2) / 2f + 0.5f, y0 + p.y1 + 0.5f, z0 + (p.z1 + p.z2) / 2f + 0.5f)
                    kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
                    delay(120L)
                    sendCmd("/fill ${x0 + p.x1} ${y0 + p.y1} ${z0 + p.z1} ${x0 + p.x2} ${y0 + p.y2} ${z0 + p.z2} ${p.blok} ${p.data}", admin = true)
                    delay(180L + (Math.random() * 220).toLong())
                    Minecraft120Repository.updateProgress(r.nama, i + 1, potongan.size, "${(i + 1) * 100 / potongan.size}%")
                }
                terbang = false
                sendChat("${r.nama} sudah jadi!")
                logInfo("Rumah ${r.nama} selesai @ ($x0, $y0, $z0)")
                Minecraft120Repository.updateResponse("Rumah ${r.nama} selesai")
            } finally {
                terbang = false
                membangun = false
                currentPath.clear()
                mode = "diam"
                activeCommandLabel = "diam"
                pushState(force = true)
            }
        }
    }

    /** Terbang ke dekat potongan yang akan dipasang, dari sisi luar rumah. */
    private suspend fun datangi(x0: Int, y0: Int, z0: Int, r: Rancangan, p: Bagian) {
        val cx = (p.x1 + p.x2) / 2
        val cz = (p.z1 + p.z2) / 2
        val jarak = listOf(cx, r.lebar - 1 - cx, cz, r.dalam - 1 - cz)
        var tx = x0 + cx
        var tz = z0 + cz
        var ty = y0 + p.y1
        when (jarak.indices.minByOrNull { jarak[it] }) {
            0 -> tx = x0 + p.x1 - 2
            1 -> tx = x0 + p.x2 + 2
            2 -> tz = z0 + p.z1 - 2
            else -> tz = z0 + p.z2 + 2
        }
        if (jarak.minOf { it } > 1) {             // bagian tengah: kerjakan dari atas
            tx = x0 + cx; tz = z0 + cz; ty = y0 + p.y1 + 2
        }
        val jalur = mutableListOf<Titik3>()
        if (hypot(tx + 0.5f - posX, tz + 0.5f - posZ) > 5f) {
            val atas = y0 + r.tinggi + 1           // lewat atas supaya tidak menembus dinding
            jalur.add(Titik3(floor(posX).toInt(), atas, floor(posZ).toInt()))
            jalur.add(Titik3(tx, atas, tz))
        }
        jalur.add(Titik3(tx, ty.coerceAtLeast(y0 + 1), tz))
        currentPath.clear()
        currentPath.addAll(jalur)
        var tunggu = 0
        while (currentPath.isNotEmpty() && tunggu++ < 80) delay(50L)
        currentPath.clear()
    }

    fun keIstana() {
        val pal = istana ?: return
        posX = pal[3] + 0.5f
        posY = (pal[1] + 1).toFloat()
        posZ = pal[4] + 0.5f
        kirimPosisi()
        logInfo("Minecraft 1.2.0: $BOT_NAME berada di dalam Istana Negara")
        pushState(force = true)
    }

    fun pulang() {
        val pal = istana
        if (pal == null) {
            logInfo("Istana belum dibangun")
            Minecraft120Repository.updateResponse("Istana belum dibangun")
            return
        }
        mode = "tugas"
        activeCommandLabel = "pulang"
        val start = Titik3(floor(posX).toInt(), floor(posY).toInt(), floor(posZ).toInt())
        val goal = Titik3(pal[3], pal[1] + 1, pal[4])
        currentPath.clear()
        currentPath.addAll(cariJalan(start, goal))
        logInfo("$BOT_NAME pulang ke Istana Negara (${currentPath.size} langkah)")
        Minecraft120Repository.updateResponse("Pulang ke Istana Negara")
        pushState(force = true)
    }

    private fun hidup() {
        val pal = istana ?: return
        val rx = pal[0] + 3 + (Math.random() * 14).toInt()
        val rz = pal[2] + 3 + (Math.random() * 8).toInt()
        val start = Titik3(floor(posX).toInt(), floor(posY).toInt(), floor(posZ).toInt())
        val goal = Titik3(rx, pal[1] + 1, rz)
        currentPath.clear()
        currentPath.addAll(cariJalanBebas(start, goal))
        mode = "tugas"
    }

    fun sendChat(message: String) {
        val trimmed = message.trim()
        if (trimmed.isBlank() || !loggedIn) return
        if (trimmed.startsWith("/")) {
            sendCmd(trimmed, admin = true)
            logInfo("CMD: $trimmed")
        } else {
            kirim(Minecraft120Packet.ID_TEXT, Minecraft120Packet.encodeText(BOT_NAME, trimmed))
            logInfo("[$BOT_NAME]: $trimmed")
        }
    }

    fun isBusy(): Boolean = membangun || activeCommandLabel in setOf("tebang", "istana", "rumah")

    fun getState(): BotState120 {
        val playersList = pemain.values.toList()
        val nearestP = playersList.minByOrNull { hypot(it.x - posX, it.z - posZ) }
        val nearestPDist = nearestP?.let { hypot(it.x - posX, it.z - posZ) } ?: -1f

        val mobsList = mob.values.toList()
        val nearestM = mobsList.minByOrNull { hypot(it.x - posX, it.z - posZ) }
        val nearestMDist = nearestM?.let { hypot(it.x - posX, it.z - posZ) } ?: -1f

        val pal = istana
        val palStatus = if (pal != null) "siap @ (${pal[0]}, ${pal[1]}, ${pal[2]})" else "belum ada"

        return BotState120(
            connected = connected,
            loggedIn = loggedIn,
            encryptionActive = encryptionActive,
            host = currentHost,
            port = currentPort,
            botName = BOT_NAME,
            eid = eid,
            raknetVersion = (raknet?.raknetVersion?.toInt() ?: 8) and 0xFF,
            x = posX,
            y = posY,
            z = posZ,
            yaw = yaw,
            pitch = pitch,
            players = playersList,
            nearestPlayer = nearestP?.name ?: "-",
            nearestDistance = nearestPDist,
            mobs = mobsList,
            nearestMob = nearestM?.name ?: "-",
            nearestMobDistance = nearestMDist,
            mode = mode,
            presiden = presiden,
            operator = operator,
            istana = pal != null,
            istanaStatus = palStatus,
            tasSummary = bagSummary(),
            activeCommand = activeCommandLabel,
            queueSize = antrean.size + currentPath.size,
            pendingAckCount = raknet?.pendingAckCount() ?: 0,
            pingMs = pingMs,
            statusMessage = statusMessage,
            modeTiru = modeTiru,
            tujuanTiru = tujuanTiru,
            otakTiruLoaded = otakTiru?.isLoaded() == true,
            otakTiruAccuracy = otakTiru?.metadata?.accuracy ?: 0f,
            lastPrediksiText = lastPrediksiTiru?.let { "${it.aksiNama()} / ${it.belokNama()}" } ?: ""
        )
    }

    // ====================== MODE TIRU API & HELPERS ======================

    fun isModeTiru(): Boolean = modeTiru

    fun getTujuanTiru(): String = tujuanTiru

    private val arahOtak: List<Pair<Int, Int>> = listOf(
        1 to 0, -1 to 0, 0 to 1, 0 to -1
    )

    private fun resetTiruMotion() {
        tiruTujuanLangkah = null
        tiruLanjut = null
        tiruSusul = null
        tiruLaju = 4.0f
        tiruDiamCount = 0
        tiruPitch = 0f
        tiruEatingUntilMs = 0L
        tiruEatingItem = null
    }

    fun setModeTiru(aktif: Boolean) {
        if (aktif && (otakTiru == null || otakTiru?.isLoaded() != true)) {
            val loaded = loadOtakTiru(OtakTiruTrainer.DEFAULT_MODEL_PATH)
            if (!loaded) {
                logError("OtakTiru: model belum dimuat — muat file .ktn terlebih dahulu")
                modeTiru = false
                pushState(force = true)
                return
            }
        }
        modeTiru = aktif
        resetTiruMotion()
        if (aktif) {
            mode = "tiru"
            activeCommandLabel = "tiru:$tujuanTiru"
            otakTiru?.resetContext()
            tiruRumah = istana?.let { Titik3(it[3], floor(posY).toInt(), it[4]) }
                ?: Titik3(floor(posX).toInt(), floor(posY).toInt(), floor(posZ).toInt())
            lastTiruMs = 0L
            val p = testPrediksiTiru()
            val predText = p?.let { "prediksi: ${it.aksiNama()}, belok: ${it.belokNama()}" } ?: "menunggu state"
            logInfo("OtakTiru: mode tiru aktif di 1.2.0 — $predText")
            Minecraft120Repository.updateResponse("Mode Tiru aktif ($tujuanTiru)")
        } else {
            if (mode == "tiru") {
                mode = "diam"
                activeCommandLabel = "diam"
            }
            logInfo("OtakTiru: mode tiru dimatikan")
            Minecraft120Repository.updateResponse("Mode Tiru dimatikan")
        }
        pushState(force = true)
    }

    fun loadOtakTiru(filePath: String): Boolean {
        val engine = otakTiru ?: OtakTiruInference().also { otakTiru = it }
        val ok = engine.loadModel(filePath)
        if (ok) {
            val acc = engine.metadata?.accuracy ?: 0f
            logInfo(String.format(Locale.US, "OtakTiru: model siap digunakan (akurasi %.1f%%)", acc))
        } else {
            logError("OtakTiru: gagal memuat model dari $filePath")
        }
        pushState(force = true)
        return ok
    }

    fun setTujuanTiru(tujuan: String) {
        val clean = tujuan.trim().lowercase()
        if (clean in OtakTiruFitur.TUJUAN) {
            tujuanTiru = clean
            if (modeTiru) activeCommandLabel = "tiru:$tujuanTiru"
            logInfo("OtakTiru: tujuan tiru diatur ke '$tujuanTiru'")
            pushState(force = true)
        }
    }

    /**
     * Array 100 blok (5x4x5) dalam koordinat DUNIA persis `steve12.py`:
     * `for dx in -2..2: for dy in -1..2: for dz in -2..2`.
     * Rotasi mengikuti `yaw` dilakukan sekali di `OtakTiruFitur.fiturTiru`.
     */
    private fun buildBlok5x4x5(): IntArray {
        val out = IntArray(100)
        val bx = floor(posX).toInt()
        val by = floor(posY).toInt()
        val bz = floor(posZ).toInt()
        var idx = 0
        for (dx in -2..2) {
            for (dy in -1..2) {
                for (dz in -2..2) {
                    out[idx++] = blokDi(bx + dx, by + dy, bz + dz)
                }
            }
        }
        return out
    }

    /**
     * Array pandangan luas 11x6x11 (726 byte jenis blok) dalam urutan persis `lihat_luas` di `steve12.py`:
     * `for dx in -5..5: for dy in -2..3: for dz in -5..5`.
     */
    private fun buildLuas11x6x11(): ByteArray? {
        if (!adaPeta(posX, posZ)) return null
        val out = ByteArray(11 * 6 * 11)
        val bx = floor(posX).toInt()
        val by = floor(posY).toInt()
        val bz = floor(posZ).toInt()
        var idx = 0
        for (dx in -5..5) {
            for (dy in -2..3) {
                for (dz in -5..5) {
                    out[idx++] = OtakTiruFitur.jenisBlok(blokDi(bx + dx, by + dy, bz + dz)).toByte()
                }
            }
        }
        return out
    }

    private fun currentTiruRumah(): Pair<Float, Float>? {
        tiruRumah?.let { return Pair(it.x + 0.5f, it.z + 0.5f) }
        return istana?.let { Pair(it[3] + 0.5f, it[4] + 0.5f) }
    }

    fun buildTiruFitur(): FloatArray {
        val engine = otakTiru
        val blok = buildBlok5x4x5()
        val pegang = tas[slot]?.id
        val mobList = mob.values.mapNotNull { m ->
            val dx = m.x - posX
            val dz = m.z - posZ
            if (hypot(dx, dz) < 16f) {
                MobInfo(dx = dx, dy = m.y - posY, dz = dz, jenis = m.typeId)
            } else null
        }
        val inti = OtakTiruFitur.fiturTiru(
            blok = blok,
            pegang = pegang,
            pitch = tiruPitch,
            jam = jamDunia,
            hujan = hujanAktif,
            mob = mobList,
            yaw = yaw,
            aksiLalu = engine?.aksiLalu ?: 0,
            belokLalu = engine?.belokLalu ?: 1
        )
        val tambah = OtakTiruFitur.fiturTambahan(
            tujuan = tujuanTiru,
            pos = Triple(posX, posY, posZ),
            yaw = yaw,
            rumah = currentTiruRumah(),
            luas = buildLuas11x6x11()
        )
        return OtakTiruFitur.gabungFitur(inti, tambah)
    }

    fun testPrediksiTiru(): PrediksiTiru? {
        val engine = otakTiru ?: return null
        if (!engine.isLoaded()) return null
        val fitur = buildTiruFitur()
        val pred = engine.predict(fitur)
        lastPrediksiTiru = pred
        pushState(force = true)
        return pred
    }

    /**
     * Port persis `otak_langkah(x, y, z, a)` dari `steve12.py`.
     */
    private fun otakLangkah(x: Int, y: Int, z: Int, arahIdx: Int): Titik3? {
        val (dx, dz) = arahOtak.getOrNull(arahIdx) ?: return null
        for (dy in intArrayOf(0, 1, -1, -2, -3)) {
            val nx = x + dx
            val ny = y + dy
            val nz = z + dz
            if (ny in 1..254 && bisaBerdiri(nx, ny, nz)) {
                if (dy > 0 && !OtakTiruFitur.TEMBUS.contains(blokDi(x, y + 2, z))) {
                    return null
                }
                if (dy < 0 && !OtakTiruFitur.TEMBUS.contains(blokDi(nx, y + 1, nz))) {
                    return null
                }
                return Titik3(nx, ny, nz)
            }
        }
        return null
    }

    private fun normalizeYaw360(y: Float): Float {
        var r = y % 360f
        if (r < 0f) r += 360f
        return r
    }

    private fun punyaPedangDiHotbar(): Boolean =
        tas.entries.any { it.key in 0..8 && it.value.id in OtakTiruFitur.PEDANG }

    /**
     * Loop pergerakan otomatis Mode Tiru (port langsung `jalani_tiru` di `steve12.py`).
     * Dipanggil setiap tick ~50ms agar jalan petak-per-petak halus dan responsif di Minecraft PE 1.2.0.
     */
    fun jalaniTiru(dt: Float) {
        val engine = otakTiru ?: return
        if (!engine.isLoaded() || !loggedIn) return
        val now = System.currentTimeMillis()

        // 0) Selesaikan proses makan (~1.7 detik seperti steve12.py)
        if (tiruEatingUntilMs > 0L) {
            if (now >= tiruEatingUntilMs) {
                val item = tiruEatingItem
                if (item != null) {
                    kirim(
                        Minecraft120Packet.ID_INVENTORY_TRANSACTION,
                        Minecraft120Packet.encodeReleaseItemTransaction(
                            hotbarSlot = tiruEatingSlot,
                            item = item,
                            playerX = posX,
                            playerY = posY + Minecraft120Packet.MATA,
                            playerZ = posZ,
                            actionType = 1
                        )
                    )
                    mintaTas()
                }
                tiruEatingUntilMs = 0L
                tiruEatingItem = null
            }
            return
        }

        // 1) Jika sedang melangkah ke petak tujuan, gerakkan mulus dengan kecepatan `tiruLaju * dt`
        if (tiruTujuanLangkah != null) {
            var sisa = tiruLaju * dt
            while (tiruTujuanLangkah != null) {
                val c = tiruTujuanLangkah!!
                val tx = c.x + 0.5f
                val ty = c.y.toFloat()
                val tz = c.z + 0.5f
                val dx = tx - posX
                val dy = ty - posY
                val dz = tz - posZ
                val jarak = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
                if (jarak > 3f) {
                    // Posisi dipindah server/game: batalkan langkah saat ini
                    tiruTujuanLangkah = null
                    tiruLanjut = null
                } else if (jarak <= sisa + 1e-4f) {
                    posX = tx
                    posY = ty
                    posZ = tz
                    onGround = true
                    velY = 0f
                    sisa -= jarak
                    tiruTujuanLangkah = null
                    val nextStep = tiruLanjut
                    if (nextStep != null) {
                        val (arahIdx, banyak) = nextStep
                        val stepped = otakLangkah(c.x, c.y, c.z, arahIdx)
                        tiruTujuanLangkah = stepped
                        tiruLanjut = if (banyak > 1 && stepped != null) arahIdx to (banyak - 1) else null
                    }
                } else {
                    val f = sisa / jarak
                    posX += dx * f
                    posY += dy * f
                    posZ += dz * f
                    onGround = true
                    velY = 0f
                    break
                }
            }
            if (tiruTujuanLangkah != null) return
        }

        // 2) Keputusan baru setiap 500ms (sama seperti interval rekaman di steve12.py)
        if (now - lastTiruMs < tiruIntervalMs) return
        lastTiruMs = now

        val fitur = buildTiruFitur()
        val rawPred = engine.predict(fitur)
        var aksi = rawPred.aksi
        var belok = rawPred.belok

        // Anti-bengong: kalau diam > 12x berturut-turut, paksa jalan maju & belok acak
        tiruDiamCount = if (aksi == 0) tiruDiamCount + 1 else 0
        if (tiruDiamCount > 12) {
            aksi = 1 // maju
            belok = if (Math.random() < 0.5) 0 else 2
            tiruDiamCount = 0
        }

        val pred = rawPred.copy(aksi = aksi, belok = belok)
        lastPrediksiTiru = pred
        engine.aksiLalu = aksi
        engine.belokLalu = belok

        val namaAksi = OtakTiruFitur.TIRU_AKSI.getOrElse(aksi) { "diam" }

        // Belok ±35° seperti steve12.py
        val turnDelta = when (belok) {
            0 -> -35f
            2 -> 35f
            else -> 0f
        }
        yaw = normalizeYaw360(yaw + turnDelta)

        // Batas kandang/rumah 30 blok: kalau kejauhan, arahkan kembali ke rumah
        val rumah = currentTiruRumah()
        if (rumah != null && hypot(posX - rumah.first, posZ - rumah.second) > 30f) {
            val angleDeg = Math.toDegrees(
                atan2((posX - rumah.first).toDouble(), (rumah.second - posZ).toDouble())
            ).toFloat()
            yaw = normalizeYaw360(angleDeg)
        }
        pitch = 0f
        tiruPitch = 0f

        // Pertahanan diri otomatis jika ada monster < 4 blok
        val nearMonster = findNearestMonster(maxRange = 4.0f)
        if (nearMonster != null && (aksi == 7 || punyaPedangDiHotbar())) {
            val sword = tas.entries.firstOrNull { it.key in 0..8 && it.value.id in OtakTiruFitur.PEDANG }
            if (sword != null && sword.key != slot) {
                slot = sword.key
                kirim(
                    Minecraft120Packet.ID_MOB_EQUIPMENT,
                    Minecraft120Packet.encodeMobEquipment(eid, sword.value, sword.key, slot)
                )
            }
            lookAt(nearMonster.x, nearMonster.y + 1.0f, nearMonster.z)
            kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
            pukul(nearMonster.eid)
            return
        }

        val (depan, kananVec) = OtakTiruFitur.kuadran(yaw)
        val (fx, fz) = depan
        val (rx, rz) = kananVec
        val x = floor(posX).toInt()
        val y = floor(posY).toInt()
        val z = floor(posZ).toInt()

        // 1 keputusan = 0.5s: lari 3 petak (6.0 bl/s), jalan 2 petak (4.0 bl/s), pelan 1 petak (2.0 bl/s)
        tiruLanjut = null
        tiruLaju = when (namaAksi) {
            "lari" -> 6.0f
            "pelan" -> 2.0f
            else -> 4.0f
        }

        when {
            namaAksi == "lompat" || namaAksi == "lari" || namaAksi == "pelan" -> {
                val arahIdx = arahOtak.indexOf(fx to fz).coerceAtLeast(0)
                val atas = Titik3(x + fx, y + 1, z + fz)
                tiruTujuanLangkah = if (
                    namaAksi == "lompat" &&
                    atas.y in 1..254 &&
                    bisaBerdiri(atas.x, atas.y, atas.z) &&
                    OtakTiruFitur.TEMBUS.contains(blokDi(x, y + 2, z))
                ) {
                    atas
                } else {
                    otakLangkah(x, y, z, arahIdx)
                }
                if (tiruTujuanLangkah == null) {
                    // Fallback jika chunk belum terpetakan atau mentok: putar ±90°
                    if (!adaPeta(posX, posZ)) {
                        tiruMoveForward(tiruLaju, 0.2f)
                    } else {
                        yaw = normalizeYaw360(yaw + if (Math.random() < 0.5) -90f else 90f)
                    }
                } else if (namaAksi != "pelan") {
                    tiruLanjut = arahIdx to if (namaAksi == "lari") 2 else 1
                }
            }
            namaAksi == "ganti" -> {
                tiruSelectCategory(pred.barang)
            }
            namaAksi == "pintu" -> {
                tiruInteractDoor()
            }
            namaAksi == "makan" -> {
                tiruEatFood()
            }
            aksi in 1..4 -> {
                val dirPair = when (aksi) {
                    1 -> fx to fz
                    2 -> -fx to -fz
                    3 -> -rx to -rz
                    else -> rx to rz
                }
                val arahIdx = arahOtak.indexOf(dirPair).coerceAtLeast(0)
                val tujuan = otakLangkah(x, y, z, arahIdx)
                if (tujuan != null) {
                    tiruTujuanLangkah = tujuan
                    tiruLanjut = arahIdx to 1
                } else if (!adaPeta(posX, posZ)) {
                    val speed = if (aksi == 2) -4.0f else 4.0f
                    when (aksi) {
                        3 -> tiruStrafe(-4.0f, 0.2f)
                        4 -> tiruStrafe(4.0f, 0.2f)
                        else -> tiruMoveForward(speed, 0.2f)
                    }
                } else {
                    yaw = normalizeYaw360(yaw + if (Math.random() < 0.5) -90f else 90f)
                }
            }
            aksi == 5 || aksi == 6 -> {
                val dirs = listOf(fx to fz, -fx to -fz, -rx to -rz, rx to rz)
                tiruSusul = if (pred.jalan in 1..4) arahOtak.indexOf(dirs[pred.jalan - 1]).takeIf { it >= 0 } else null
                if (aksi == 5) {
                    tiruBreakFront(pred.tinggi)
                } else {
                    tiruPlaceBlock(pred.bahanItemId(), pred.tinggi)
                }
                // Susul langkah setelah menambang/memasang
                val susulIdx = tiruSusul
                tiruSusul = null
                if (susulIdx != null) {
                    tiruTujuanLangkah = otakLangkah(x, y, z, susulIdx)
                }
            }
            aksi == 7 -> {
                tiruAttackNearest()
            }
            else -> {
                // diam / racik (crafting resep belum diport di protokol 137 Android)
            }
        }

        if (now - lastTiruLogMs > 2_000L) {
            lastTiruLogMs = now
            logInfo(
                "OtakTiru: mode tiru aktif di 1.2.0 — prediksi: ${pred.aksiNama()}, belok: ${pred.belokNama()}"
            )
            pushState(force = false)
        }
    }

    fun loopTiru() {
        jalaniTiru(0.05f)
    }

    fun tiruTurn(deltaYaw: Float) {
        yaw = normalizeYaw360(yaw + deltaYaw)
    }

    fun tiruMoveForward(speed: Float, dtSec: Float) {
        val rad = Math.toRadians(yaw.toDouble())
        val dx = -sin(rad).toFloat() * speed * dtSec
        val dz = cos(rad).toFloat() * speed * dtSec
        val nx = posX + dx
        val nz = posZ + dz
        if (terbang || bisaMasuk(nx, nz)) {
            posX = nx
            posZ = nz
        } else if (abs(dx) > 0.01f && bisaMasuk(nx, posZ)) {
            posX = nx
        } else if (abs(dz) > 0.01f && bisaMasuk(posX, nz)) {
            posZ = nz
        }
    }

    fun tiruStrafe(speed: Float, dtSec: Float) {
        val rad = Math.toRadians((yaw + 90f).toDouble())
        val dx = -sin(rad).toFloat() * speed * dtSec
        val dz = cos(rad).toFloat() * speed * dtSec
        val nx = posX + dx
        val nz = posZ + dz
        if (terbang || bisaMasuk(nx, nz)) {
            posX = nx
            posZ = nz
        }
    }

    fun tiruJump() {
        if (onGround) {
            velY = JUMP_SPEED
            onGround = false
        }
        kirimPosisi()
    }

    private fun pickBestToolForBlock(blockId: Int): Int? {
        val preferred = when {
            blockId in OtakTiruFitur._BATU -> OtakTiruFitur.BELIUNG_IDS
            blockId in OtakTiruFitur.KAYU -> OtakTiruFitur.KAPAK_IDS
            blockId in OtakTiruFitur._TANAH -> OtakTiruFitur.SEKOP_IDS
            else -> return null
        }
        return tas.entries.firstOrNull { it.key in 0..8 && it.value.id in preferred }?.key
    }

    fun tiruBreakFront(tinggi: Int) {
        val (depan, _) = OtakTiruFitur.kuadran(yaw)
        val (fx, fz) = depan
        // persis steve12.py: dy = tinggi - 1 (-1..2 relatif kaki)
        val dy = tinggi.coerceIn(0, 3) - 1
        val tx = floor(posX).toInt() + fx
        val ty = floor(posY).toInt() + dy
        val tz = floor(posZ).toInt() + fz
        val blockId = blokDi(tx, ty, tz)
        if (blockId == 7 || OtakTiruFitur.jenisBlok(blockId) !in 1..6) return
        val bestSlot = pickBestToolForBlock(blockId)
        if (bestSlot != null && bestSlot != slot) {
            slot = bestSlot
            tas[slot]?.let {
                kirim(
                    Minecraft120Packet.ID_MOB_EQUIPMENT,
                    Minecraft120Packet.encodeMobEquipment(eid, it, slot, slot)
                )
            }
        }
        val held = tas[slot] ?: ItemSlot120()
        lookAt(tx + 0.5f, ty + 0.5f, tz + 0.5f)
        tiruPitch = pitch
        kirim(Minecraft120Packet.ID_PLAYER_ACTION, Minecraft120Packet.encodePlayerAction(eid, 0, tx, ty, tz, 1))
        kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
        kirim(Minecraft120Packet.ID_PLAYER_ACTION, Minecraft120Packet.encodePlayerAction(eid, 2, tx, ty, tz, 1))
        kirim(
            Minecraft120Packet.ID_INVENTORY_TRANSACTION,
            Minecraft120Packet.encodeUseItemTransaction(
                x = tx, y = ty, z = tz, face = 1,
                hotbarSlot = slot, item = held,
                playerX = posX, playerY = posY + Minecraft120Packet.MATA, playerZ = posZ,
                actionType = 2
            )
        )
        setBlokDi(tx, ty, tz, 0)
    }

    fun tiruPlaceBlock(itemId: Int, tinggi: Int) {
        val match = tas.entries.firstOrNull { it.key in 0..8 && it.value.id == itemId }
            ?: tas.entries.firstOrNull { it.key in 0..8 && OtakTiruFitur.TIRU_BAHAN.contains(it.value.id) }
            ?: tas.entries.firstOrNull { it.value.id == itemId }
            ?: return
        val targetSlot = match.key.coerceIn(0, 8)
        slot = targetSlot
        kirim(
            Minecraft120Packet.ID_MOB_EQUIPMENT,
            Minecraft120Packet.encodeMobEquipment(eid, match.value, match.key, slot)
        )
        val (depan, _) = OtakTiruFitur.kuadran(yaw)
        val (fx, fz) = depan
        val tx = floor(posX).toInt() + fx
        val ty = floor(posY).toInt() + tinggi.coerceIn(0, 3) - 1
        val tz = floor(posZ).toInt() + fz
        lookAt(tx + 0.5f, ty + 0.5f, tz + 0.5f)
        tiruPitch = pitch
        kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
        kirim(
            Minecraft120Packet.ID_INVENTORY_TRANSACTION,
            Minecraft120Packet.encodeUseItemTransaction(
                x = tx, y = ty, z = tz, face = 1,
                hotbarSlot = slot, item = match.value,
                playerX = posX, playerY = posY + Minecraft120Packet.MATA, playerZ = posZ,
                actionType = 0
            )
        )
    }

    fun tiruAttackNearest() {
        val target = findNearestMonster(maxRange = 4.5f)
            ?: mob.values.minByOrNull { hypot(it.x - posX, it.z - posZ) }
                ?.takeIf { hypot(it.x - posX, it.z - posZ) <= 4.5f }
        kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
        if (target != null) {
            lookAt(target.x, target.y + 1.0f, target.z)
            pukul(target.eid)
        }
    }

    fun tiruSelectCategory(kategori: Int) {
        val targetSlot = if (kategori == 0) {
            (0..8).firstOrNull { i -> tas[i] == null || tas[i]?.id == 0 }
        } else {
            tas.entries
                .sortedBy { it.key }
                .firstOrNull { it.key in 0..8 && it.value.id > 0 && OtakTiruFitur.kategoriBarang(it.value.id) == kategori }
                ?.key
        } ?: return
        if (slot != targetSlot) {
            slot = targetSlot
            val item = tas[slot] ?: ItemSlot120()
            kirim(
                Minecraft120Packet.ID_MOB_EQUIPMENT,
                Minecraft120Packet.encodeMobEquipment(eid, item, slot, slot)
            )
        }
    }

    fun tiruInteractDoor() {
        val (depan, _) = OtakTiruFitur.kuadran(yaw)
        val (fx, fz) = depan
        val bx = floor(posX).toInt()
        val by = floor(posY).toInt()
        val bz = floor(posZ).toInt()
        val held = tas[slot] ?: ItemSlot120()
        for (maju in 1..2) {
            for (dy in 0..1) {
                val tx = bx + maju * fx
                val ty = by + dy
                val tz = bz + maju * fz
                if (OtakTiruFitur.PINTU_IDS.contains(blokDi(tx, ty, tz))) {
                    lookAt(tx + 0.5f, ty + 0.5f, tz + 0.5f)
                    kirim(Minecraft120Packet.ID_ANIMATE, Minecraft120Packet.encodeAnimate(eid, 1))
                    kirim(
                        Minecraft120Packet.ID_INVENTORY_TRANSACTION,
                        Minecraft120Packet.encodeUseItemTransaction(
                            x = tx, y = ty, z = tz, face = 1,
                            hotbarSlot = slot, item = held,
                            playerX = posX, playerY = posY + Minecraft120Packet.MATA, playerZ = posZ,
                            actionType = 0
                        )
                    )
                    return
                }
            }
        }
    }

    fun tiruEatFood() {
        val food = tas.entries.firstOrNull {
            it.key in 0..8 && it.value.id in OtakTiruFitur.MAKANAN_IDS
        } ?: return
        slot = food.key
        kirim(
            Minecraft120Packet.ID_MOB_EQUIPMENT,
            Minecraft120Packet.encodeMobEquipment(eid, food.value, food.key, slot)
        )
        kirim(
            Minecraft120Packet.ID_INVENTORY_TRANSACTION,
            Minecraft120Packet.encodeUseItemTransaction(
                x = 0, y = 0, z = 0, face = -1,
                hotbarSlot = slot, item = food.value,
                playerX = posX, playerY = posY + Minecraft120Packet.MATA, playerZ = posZ,
                actionType = 1
            )
        )
        // Event 57 = EntityEvent.EATING_ITEM seperti steve12.py
        kirim(
            Minecraft120Packet.ID_ENTITY_EVENT,
            Minecraft120Packet.encodeEntityEvent(eid, event = 57, data = food.value.id)
        )
        tiruEatingSlot = slot
        tiruEatingItem = food.value
        tiruEatingUntilMs = System.currentTimeMillis() + 1_700L
    }

    private fun pushState(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastStatePushMs < 350L) return
        lastStatePushMs = now
        Minecraft120Repository.updateState(getState())
    }
}

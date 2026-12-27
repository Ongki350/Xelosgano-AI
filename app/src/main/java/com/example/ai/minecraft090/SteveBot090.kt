package com.example.ai.minecraft090

import com.example.ai.minecraft.CustomBlueprint
import com.example.ai.minecraft.CustomBlueprintParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class Titik090(val x: Float, val z: Float, val tinggi: Float = 0f)
data class Blok090(val x: Int, val y: Int, val z: Int)
data class Langkah090(
    val berdiri: Titik090,
    val blok: Blok090,
    val sandaran: Blok090,
    val sisi: Int,
    val bahan: Int,
    val meta: Int = 0
)

/**
 * Rumah 4x4 untuk MCPE 0.9.0 (port steve_bot09.py):
 * dinding cobblestone tinggi 3, pintu kayu, jendela kaca, obor dalam & luar, atap planks (terbang 4.2f).
 */
class Rumah090(bx: Int, kaki: Int, bz: Int, private val ux: Int, private val uz: Int) {
    // Blok berada di bx-2..bx+1, bz-2..bz+1 sehingga titik tengah geometris adalah (bx, bz)
    private val cx = bx.toFloat()
    private val cz = bz.toFloat()
    private val r = Minecraft090Packet.R
    private val terbang = Minecraft090Packet.TERBANG
    // digeser 0,5 supaya bot lewat tepat di tengah pintu
    val depan: Titik090 = Titik(cx + ux * r + 0.5f * abs(uz), cz + uz * r + 0.5f * abs(ux))

    val langkah: List<Langkah090> = denah(bx, kaki, bz)

    private fun Titik(x: Float, z: Float, tinggi: Float = 0f) = Titik090(x, z, tinggi)

    private fun denah(bx: Int, kaki: Int, bz: Int): List<Langkah090> {
        // Keliling 4x4 (-2..1) searah jarum jam (12 blok)
        val keliling = (-2 until 1).map { it to -2 } +
            (-2 until 1).map { 1 to it } +
            (1 downTo -1).map { it to 1 } +
            (1 downTo -1).map { -2 to it }

        val i0 = when {
            ux > 0 -> 1
            ux < 0 -> -2
            else -> 0
        }
        val k0 = when {
            uz > 0 -> 1
            uz < 0 -> -2
            else -> 0
        }
        val ib = when {
            ux > 0 -> -2
            ux < 0 -> 1
            else -> 0
        }
        val kb = when {
            uz > 0 -> -2
            uz < 0 -> 1
            else -> 0
        }

        val mukaPintu = when {
            uz == -1 -> 2
            uz == 1 -> 3
            ux == -1 -> 4
            else -> 5
        }

        fun berdiri(i: Int, k: Int): Titik090 = when {
            i == 1 -> Titik(cx + r, cz + k + 0.5f)
            i == -2 -> Titik(cx - r, cz + k + 0.5f)
            k == 1 -> Titik(cx + i + 0.5f, cz + r)
            else -> Titik(cx + i + 0.5f, cz - r)
        }

        val hasil = mutableListOf<Langkah090>()

        // Dinding 3 tinggi + kaca di tengah dinding non-pintu
        for (t in 0 until 3) {
            for ((i, k) in keliling) {
                if (i == i0 && k == k0) continue // lubang pintu (t=0,1) dan ambang (t=2)
                val isCorner = (i == -2 || i == 1) && (k == -2 || k == 1)
                val isCenter = (i == 0 || k == 0) && !isCorner
                val isBack = (i == ib && k == kb)
                val bahan = if (t == 1 && isCenter && !isBack) {
                    Minecraft090Packet.KACA
                } else {
                    Minecraft090Packet.BATU
                }
                hasil += Langkah090(
                    berdiri = berdiri(i, k),
                    blok = Blok090(bx + i, kaki + t, bz + k),
                    sandaran = Blok090(bx + i, kaki + t - 1, bz + k),
                    sisi = 1,
                    bahan = bahan
                )
            }
        }

        // Ambang pintu (y = kaki + 2) menempel ke dinding samping
        val sideDx = if (uz != 0) -1 else 0
        val sideDz = if (ux != 0) -1 else 0
        val sideFace = if (uz != 0) 5 else 3
        hasil += Langkah090(
            berdiri = depan,
            blok = Blok090(bx + i0, kaki + 2, bz + k0),
            sandaran = Blok090(bx + i0 + sideDx, kaki + 2, bz + k0 + sideDz),
            sisi = sideFace,
            bahan = Minecraft090Packet.BATU
        )

        // Obor di dinding belakang (dalam)
        val belakang = Blok090(bx + ib, kaki + 2, bz + kb)
        hasil += Langkah090(
            berdiri = Titik(cx, cz),
            blok = Blok090(belakang.x + ux, kaki + 2, belakang.z + uz),
            sandaran = belakang,
            sisi = mukaPintu,
            bahan = Minecraft090Packet.OBOR
        )

        // Atap planks (dipasang sambil terbang TERBANG = 4.2f)
        val tengah = Titik(cx, cz, terbang)
        val atas = kaki + 3
        for ((i, k) in keliling) {
            hasil += Langkah090(
                berdiri = tengah,
                blok = Blok090(bx + i, atas, bz + k),
                sandaran = Blok090(bx + i, atas - 1, bz + k),
                sisi = 1,
                bahan = Minecraft090Packet.PAPAN
            )
        }
        // Bagian dalam 2x2 (-1..0, -1..0)
        val dalam = listOf(
            (-1 to -1) to (Blok090(bx - 1, atas, bz - 2) to 3),
            (0 to -1) to (Blok090(bx, atas, bz - 2) to 3),
            (0 to 0) to (Blok090(bx + 1, atas, bz) to 4),
            (-1 to 0) to (Blok090(bx - 2, atas, bz) to 5)
        )
        for ((coord, attach) in dalam) {
            hasil += Langkah090(
                berdiri = tengah,
                blok = Blok090(bx + coord.first, atas, bz + coord.second),
                sandaran = attach.first,
                sisi = attach.second,
                bahan = Minecraft090Packet.PAPAN
            )
        }

        // Obor luar di samping pintu
        val sampingPintu = Blok090(bx + i0 + abs(uz), kaki + 1, bz + k0 + abs(ux))
        hasil += Langkah090(
            berdiri = depan,
            blok = Blok090(sampingPintu.x + ux, kaki + 1, sampingPintu.z + uz),
            sandaran = sampingPintu,
            sisi = mukaPintu,
            bahan = Minecraft090Packet.OBOR
        )

        // Pintu kayu paling akhir
        hasil += Langkah090(
            berdiri = depan,
            blok = Blok090(bx + i0, kaki, bz + k0),
            sandaran = Blok090(bx + i0, kaki - 1, bz + k0),
            sisi = 1,
            bahan = Minecraft090Packet.PINTU
        )

        return hasil
    }

    /** Jalan di tanah, atau terbang di atas rumah. */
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
        fun diDalam(p: Titik090) = max(abs(p.x - cx), abs(p.z - cz)) < 1.5f
        if (diDalam(dari) && diDalam(ke)) return listOf(ke)
        // masuk/keluar lurus lewat sumbu pintu, baru berbelok di dalam
        val dalam = Titik(cx + 0.5f * abs(uz), cz + 0.5f * abs(ux))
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
        return (listOf(a) + lewat + b).map { Titik(cx + it.first, cz + it.second) } + ke
    }
}

/**
 * Port steve_bot09.py untuk Minecraft PE 0.9.0 build 8 (RakNet UDP protokol 16).
 */
object SteveBot090 {
    const val BOT_NAME = "SteveAI"
    const val MAX_QUEUE_SIZE = 50
    const val FOLLOW_SPEED_BLOCKS_PER_SEC = 4.0f
    const val JUMP_DURATION_SEC = 0.6f
    const val JUMP_HEIGHT_BLOCKS = 1.25f
    const val TICK_MS = 100L
    const val PING_INTERVAL_MS = 3000L
    const val JEDA_MS = 5000L

    sealed class BotCommand(val label: String) {
        data class Follow(val playerName: String = "") : BotCommand(
            if (playerName.isBlank()) "follow (terdekat)" else "follow $playerName"
        )
        object Jump : BotCommand("jump")
        object Tower : BotCommand("tower")
        object Wall : BotCommand("wall")
        object House : BotCommand("house")
        object BuildModernHouse090 : BotCommand("modern_house")
        data class BuildCustom090(val blueprint: CustomBlueprint) : BotCommand("build_custom:${blueprint.name}")
        object Destroy : BotCommand("destroy")
        object Stop : BotCommand("stop")
        data class Chat(val message: String) : BotCommand("chat: $message")
    }

    private sealed class Tugas {
        data class Jalan(val ke: Titik090) : Tugas()
        data class Pasang(val langkah: Langkah090) : Tugas()
        data class Hancur(val blok: Blok090) : Tugas()
    }

    private val running = AtomicBoolean(false)
    private val client = Minecraft090RakNet(logger = { msg, isError ->
        Minecraft090Repository.addLog(msg, isError = isError)
    })
    private val antrean = LinkedBlockingQueue<BotCommand>(MAX_QUEUE_SIZE)
    private val tugas = ConcurrentLinkedDeque<Tugas>()
    private val playersMap = ConcurrentHashMap<Int, TrackedPlayer090>()
    private val placedBlocks = CopyOnWriteArrayList<PlacedBlock090>()

    @Volatile private var host: String = Minecraft090Repository.DEFAULT_HOST
    @Volatile private var port: Int = Minecraft090Repository.DEFAULT_PORT
    @Volatile private var entityId: Int = 0
    @Volatile private var loggedIn: Boolean = false
    @Volatile private var posX: Float = 0f
    @Volatile private var posY: Float = 64f
    @Volatile private var posZ: Float = 0f
    @Volatile private var yaw: Float = 0f
    @Volatile private var pitch: Float = 0f
    @Volatile private var baseGroundY: Float = 64f
    @Volatile private var tanahY: Float = 64f
    @Volatile private var tambahMata: Float = 0f
    @Volatile private var isFollowing: Boolean = false
    @Volatile private var followTargetName: String = ""
    @Volatile private var isJumping: Boolean = false
    @Volatile private var jumpStartMs: Long = 0L
    @Volatile private var activeCommandLabel: String = "idle"
    @Volatile private var lastPingSentMs: Long = 0L
    @Volatile private var lastPingRttMs: Long = -1L
    @Volatile private var statusMessage: String = "Belum terhubung"
    @Volatile private var waktuTugasMs: Long = 0L
    @Volatile private var jumlahPasang: Int = 0
    @Volatile private var totalPasangTarget: Int = 0
    @Volatile private var rumah: Rumah090? = null
    @Volatile private var rumahModern: RumahModern090? = null

    private var receiveThread: Thread? = null
    private var physicsThread: Thread? = null
    private var pingThread: Thread? = null

    suspend fun testConnection(host: String, port: Int): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim().ifBlank { Minecraft090Repository.DEFAULT_HOST }
        val safePort = port.coerceIn(1, 65535)
        Minecraft090Repository.updateCommand("test_connection $cleanHost:$safePort")
        val result = Minecraft090RakNet(logger = { msg, isError ->
            Minecraft090Repository.addLog(msg, isError = isError)
        }).testConnection(cleanHost, safePort)
        Minecraft090Repository.updateResponse(result.second)
        Minecraft090Repository.addLog(result.second, isError = !result.first)
        result
    }

    suspend fun connect(host: String, port: Int): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        disconnect()
        val cleanHost = host.trim().ifBlank { Minecraft090Repository.DEFAULT_HOST }
        val safePort = port.coerceIn(1, 65535)
        this@SteveBot090.host = cleanHost
        this@SteveBot090.port = safePort
        loggedIn = false
        entityId = 0
        playersMap.clear()
        placedBlocks.clear()
        antrean.clear()
        tugas.clear()
        rumah = null
        rumahModern = null
        Minecraft090Repository.updateRumah("belum ada")
        isFollowing = false
        isJumping = false
        activeCommandLabel = "connecting"
        statusMessage = "Handshake RakNet 0.9.0 ke $cleanHost:$safePort..."
        publishState()

        Minecraft090Repository.updateCommand("connect $cleanHost:$safePort")
        val (ok, msg) = client.connectAndHandshake(cleanHost, safePort)
        if (!ok) {
            statusMessage = msg
            activeCommandLabel = "idle"
            Minecraft090Repository.setError(msg)
            Minecraft090Repository.updateResponse(msg)
            Minecraft090Repository.addLog(msg, isError = true)
            publishState()
            return@withContext false to msg
        }

        running.set(true)
        statusMessage = "Terhubung — menunggu 0x10 & Login 0.9.0..."
        Minecraft090Repository.setError(null)
        Minecraft090Repository.addLog(msg)
        publishState()

        startLoops()

        val finalMsg = "SteveAI 0.9.0 aktif terhubung ke $cleanHost:$safePort (Protokol 16)"
        Minecraft090Repository.updateResponse(finalMsg)
        publishState()
        true to finalMsg
    }

    fun disconnect() {
        val wasRunning = running.getAndSet(false)
        isFollowing = false
        isJumping = false
        loggedIn = false
        activeCommandLabel = "idle"
        antrean.clear()
        tugas.clear()

        receiveThread?.interrupt()
        physicsThread?.interrupt()
        pingThread?.interrupt()
        receiveThread = null
        physicsThread = null
        pingThread = null

        client.close()
        statusMessage = "Terputus"
        if (wasRunning) {
            Minecraft090Repository.addLog("SteveAI 0.9.0 terputus dari $host:$port")
            Minecraft090Repository.updateResponse("Disconnected")
        }
        publishState()
    }

    fun follow(playerName: String = ""): Boolean = enqueue(BotCommand.Follow(playerName.trim()))
    fun jump(): Boolean = enqueue(BotCommand.Jump)
    fun tower(): Boolean = enqueue(BotCommand.Tower)
    fun wall(): Boolean = enqueue(BotCommand.Wall)
    fun house(): Boolean = enqueue(BotCommand.House)
    fun buildModernHouse(): Boolean = enqueue(BotCommand.BuildModernHouse090)
    fun buildCustom(blueprint: CustomBlueprint): Boolean = enqueue(BotCommand.BuildCustom090(blueprint))
    fun destroy(): Boolean = enqueue(BotCommand.Destroy)
    fun stop(): Boolean = enqueue(BotCommand.Stop)
    fun sendChat(message: String): Boolean = enqueue(BotCommand.Chat(message.trim()))
    fun isBuilding(): Boolean = tugas.isNotEmpty()
    fun getState(): BotState090 = buildState()

    fun enqueue(command: BotCommand): Boolean {
        if (!running.get() && command !is BotCommand.Stop) {
            val warn = "Bot SteveAI 0.9.0 belum terhubung. Tekan Start Bot terlebih dahulu."
            Minecraft090Repository.updateResponse(warn)
            Minecraft090Repository.addLog(warn, isError = true)
            return false
        }
        if (antrean.remainingCapacity() == 0) antrean.poll()
        val accepted = antrean.offer(command)
        Minecraft090Repository.updateCommand(command.label)
        Minecraft090Repository.addLog("Perintah masuk antrean: ${command.label} (antrean=${antrean.size})")
        publishState()
        return accepted
    }

    private fun startLoops() {
        receiveThread = Thread({
            while (running.get() && !Thread.currentThread().isInterrupted) {
                try {
                    val payloads = client.receivePayloads()
                    for (raw in payloads) handleIncomingPayload(raw)
                    if (client.hasTimedOut()) {
                        statusMessage = "Timeout 60 detik tanpa respon server"
                        Minecraft090Repository.addLog(statusMessage, isError = true)
                        running.set(false)
                        client.close()
                        publishState()
                        break
                    }
                } catch (_: InterruptedException) {
                    break
                } catch (t: Throwable) {
                    Minecraft090Repository.addLog("Receive error: ${t.message}", isError = true)
                }
            }
        }, "SteveBot090-Receive").apply { isDaemon = true; start() }

        physicsThread = Thread({
            while (running.get() && !Thread.currentThread().isInterrupted) {
                try {
                    processQueuedCommands()
                    stepPhysics()
                    client.retryUnacked()
                    publishState()
                    Thread.sleep(TICK_MS)
                } catch (_: InterruptedException) {
                    break
                } catch (t: Throwable) {
                    Minecraft090Repository.addLog("Physics error: ${t.message}", isError = true)
                }
            }
        }, "SteveBot090-Physics").apply { isDaemon = true; start() }

        pingThread = Thread({
            while (running.get() && !Thread.currentThread().isInterrupted) {
                try {
                    if (client.isConnected) {
                        val now = System.currentTimeMillis()
                        lastPingSentMs = now
                        client.sendReliableOrdered(Minecraft090Packet.encodePing(now))
                    }
                    Thread.sleep(PING_INTERVAL_MS)
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                    // Ignore transient errors
                }
            }
        }, "SteveBot090-Ping").apply { isDaemon = true; start() }
    }

    private fun handleIncomingPayload(raw: ByteArray) {
        val packet = Minecraft090Packet.parseFullPacket(raw) ?: return
        when (packet) {
            is Packet090.Ping -> client.sendReliableOrdered(Minecraft090Packet.encodePong(packet.pingId))
            is Packet090.Pong -> {
                if (lastPingSentMs > 0L) {
                    lastPingRttMs = (System.currentTimeMillis() - lastPingSentMs).coerceAtLeast(1L)
                }
            }
            is Packet090.ConnectionAccepted -> {
                client.sendReliableOrdered(
                    Minecraft090Packet.encodeNewIncomingConnection(
                        host = host,
                        port = port,
                        sendPingTime = 0L,
                        sendPongTime = System.currentTimeMillis()
                    )
                )
                val loginPacket = Minecraft090Packet.encodeLogin(
                    username = BOT_NAME,
                    protokol = Minecraft090Packet.PROTOKOL,
                    clientGuid = client.clientGuid
                )
                client.sendReliableOrdered(loginPacket)
                statusMessage = "Mengirim Login 0.9.0 ($BOT_NAME, protokol 16)..."
                Minecraft090Repository.addLog("0x10 accepted -> kirim 0x13 & 0x82 Login 0.9.0 ($BOT_NAME)")
            }
            is Packet090.LoginStatus -> {
                if (packet.isOk) {
                    loggedIn = true
                    statusMessage = "Login 0.9.0 OK sebagai $BOT_NAME"
                    Minecraft090Repository.addLog("0x83 Login Status 0.9.0: OK (0)")
                } else {
                    statusMessage = "Login gagal (status=${packet.status}): versi game bukan 0.9.0 build 8 (protokol 16)"
                    Minecraft090Repository.setError(statusMessage)
                    Minecraft090Repository.addLog(statusMessage, isError = true)
                }
                publishState()
            }
            is Packet090.StartGame -> {
                entityId = packet.entityId
                posX = packet.x
                posY = packet.y
                posZ = packet.z
                baseGroundY = packet.y
                tanahY = packet.y
                loggedIn = true
                client.sendReliableOrdered(Minecraft090Packet.encodeReady(1))
                client.sendReliableOrdered(
                    Minecraft090Packet.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch, yaw)
                )
                activeCommandLabel = "idle"
                statusMessage = "Di dunia 0.9.0 (EID $entityId)"
                Minecraft090Repository.addLog(
                    "0x87 StartGame 0.9.0: EID=$entityId @ (${fmt(posX)}, ${fmt(posY)}, ${fmt(posZ)})"
                )
                publishState()
            }
            is Packet090.SpawnPlayer -> {
                if (packet.entityId != entityId) {
                    playersMap[packet.entityId] = TrackedPlayer090(
                        eid = packet.entityId,
                        name = packet.username.ifBlank { "Player_${packet.entityId}" },
                        x = packet.x,
                        y = packet.y,
                        z = packet.z
                    )
                    Minecraft090Repository.addLog("0x89 SpawnPlayer: ${packet.username} (EID ${packet.entityId})")
                }
            }
            is Packet090.RemovePlayer -> {
                playersMap.remove(packet.entityId)
                Minecraft090Repository.addLog("0x8a RemovePlayer: EID ${packet.entityId}")
            }
            is Packet090.MoveEntity -> {
                playersMap[packet.entityId]?.let { existing ->
                    playersMap[packet.entityId] = existing.copy(x = packet.x, y = packet.y, z = packet.z)
                }
            }
            is Packet090.MovePlayer -> {
                if (packet.entityId == entityId) {
                    posX = packet.x
                    posY = packet.y
                    posZ = packet.z
                    yaw = packet.yaw
                    pitch = packet.pitch
                    if (!isJumping) baseGroundY = packet.y
                } else {
                    val existing = playersMap[packet.entityId]
                    val name = existing?.name ?: "Player_${packet.entityId}"
                    playersMap[packet.entityId] = TrackedPlayer090(
                        eid = packet.entityId,
                        name = name,
                        x = packet.x,
                        y = packet.y,
                        z = packet.z
                    )
                }
            }
            is Packet090.ChatMessage -> Minecraft090Repository.addLog("Chat: ${packet.message}")
            is Packet090.Disconnect -> {
                statusMessage = "Server mengirim Disconnect (0x15)"
                Minecraft090Repository.addLog(statusMessage, isError = true)
                running.set(false)
                client.close()
                publishState()
            }
            else -> Unit
        }
    }

    private fun processQueuedCommands() {
        var cmd = antrean.poll()
        while (cmd != null) {
            val lanjut = cmd is BotCommand.Jump ||
                cmd is BotCommand.Chat ||
                cmd is BotCommand.House ||
                cmd is BotCommand.BuildModernHouse090 ||
                cmd is BotCommand.BuildCustom090
            if (!lanjut) batalkanTugas()
            when (cmd) {
                is BotCommand.Follow -> {
                    followTargetName = cmd.playerName
                    isFollowing = true
                    activeCommandLabel = if (cmd.playerName.isBlank()) "follow (terdekat)" else "follow:${cmd.playerName}"
                    statusMessage = "Mengikuti ${cmd.playerName.ifBlank { "pemain terdekat" }}"
                    Minecraft090Repository.updateResponse("OK: $statusMessage")
                }
                is BotCommand.Jump -> {
                    if (!isJumping && tugas.isEmpty()) {
                        baseGroundY = posY
                        jumpStartMs = System.currentTimeMillis()
                        isJumping = true
                    }
                    activeCommandLabel = "jump"
                    statusMessage = "SteveAI melompat!"
                    client.sendReliableOrdered(Minecraft090Packet.encodeSwingArm(entityId))
                    Minecraft090Repository.updateResponse("OK: Jump (sin curve 0.6s)")
                }
                is BotCommand.Tower -> {
                    activeCommandLabel = "tower"
                    executeTower()
                }
                is BotCommand.Wall -> {
                    activeCommandLabel = "wall"
                    executeWall()
                }
                is BotCommand.House -> mulaiRumah()
                is BotCommand.BuildModernHouse090 -> mulaiRumahModern()
                is BotCommand.BuildCustom090 -> mulaiCustom(cmd.blueprint)
                is BotCommand.Destroy -> {
                    activeCommandLabel = "destroy"
                    executeDestroy()
                }
                is BotCommand.Stop -> {
                    isFollowing = false
                    isJumping = false
                    posY = baseGroundY
                    activeCommandLabel = "stopped"
                    statusMessage = "SteveAI diam (stop)"
                    Minecraft090Repository.updateResponse("OK: Bot berhenti")
                }
                is BotCommand.Chat -> {
                    if (cmd.message.isNotBlank()) {
                        client.sendReliableOrdered(Minecraft090Packet.encodeChatMessage(cmd.message))
                        Minecraft090Repository.updateResponse("Chat dikirim: ${cmd.message}")
                    }
                }
            }
            cmd = antrean.poll()
        }
    }

    private fun stepPhysics() {
        var moved = false
        val dtSec = TICK_MS / 1000f

        if (tugas.isNotEmpty()) {
            jalankanTugas(dtSec)
            return
        }

        if (isFollowing) {
            val target = resolveFollowTarget()
            if (target != null) {
                val dx = target.x - posX
                val dz = target.z - posZ
                val dist = sqrt(dx * dx + dz * dz)
                if (dist > 2.0f) {
                    val step = (FOLLOW_SPEED_BLOCKS_PER_SEC * dtSec).coerceAtMost(dist - 1.5f)
                    posX += (dx / dist) * step
                    posZ += (dz / dist) * step
                    yaw = ((atan2(-dx, dz) * (180.0 / PI)).toFloat()).mod(360f)
                    moved = true
                }
                baseGroundY = target.y
                if (!isJumping) posY = target.y
            }
        }

        if (isJumping) {
            val elapsedSec = (System.currentTimeMillis() - jumpStartMs) / 1000f
            if (elapsedSec >= JUMP_DURATION_SEC) {
                posY = baseGroundY
                isJumping = false
            } else {
                val phase = (elapsedSec / JUMP_DURATION_SEC) * PI
                posY = baseGroundY + (sin(phase) * JUMP_HEIGHT_BLOCKS).toFloat()
            }
            moved = true
        }

        if (moved && client.isConnected) {
            client.sendReliableOrdered(
                Minecraft090Packet.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch, yaw)
            )
        }
    }

    private fun feetY(): Int {
        val frac = baseGroundY - floor(baseGroundY)
        return if (frac > 0.5f && frac < 0.75f) (baseGroundY - 1.62f).roundToInt() else baseGroundY.roundToInt()
    }

    private fun executeTower() {
        val (bx, bz) = behindOffset()
        val baseX = floor(posX).toInt() + bx
        val baseY = feetY()
        val baseZ = floor(posZ).toInt() + bz
        var placed = 0
        for (dy in 0 until 4) {
            if (placeBlock(baseX, baseY + dy, baseZ, baseX, baseY + dy - 1, baseZ, 1, Minecraft090Packet.BATU)) {
                placed++
            }
        }
        statusMessage = "Menara cobblestone dipasang ($placed blok)"
        Minecraft090Repository.updateResponse("OK: Tower 0.9.0 dipasang ($placed blok)")
        Minecraft090Repository.addLog(statusMessage)
    }

    private fun executeWall() {
        val (bx, bz) = behindOffset()
        val rad = yaw * (PI / 180.0)
        val sideX = cos(rad).roundToInt()
        val sideZ = sin(rad).roundToInt()
        val centerX = floor(posX).toInt() + bx
        val baseY = feetY()
        val centerZ = floor(posZ).toInt() + bz
        var placed = 0
        for (dy in 0..2) {
            for (offset in -1..1) {
                val tx = centerX + sideX * offset
                val tz = centerZ + sideZ * offset
                if (placeBlock(tx, baseY + dy, tz, tx, baseY + dy - 1, tz, 1, Minecraft090Packet.BATU)) {
                    placed++
                }
            }
        }
        statusMessage = "Dinding cobblestone 3x3 dipasang ($placed blok)"
        Minecraft090Repository.updateResponse("OK: Wall 0.9.0 dipasang ($placed blok)")
        Minecraft090Repository.addLog(statusMessage)
    }

    private fun mulaiRumah() {
        if (tugas.isNotEmpty()) {
            Minecraft090Repository.updateResponse("Info: masih mengerjakan rumah")
            return
        }
        val pemain = resolveFollowTarget()
        if (pemain == null) {
            statusMessage = "Belum melihat pemain"
            Minecraft090Repository.updateResponse("Info: $statusMessage, gerakkan pemainmu sedikit")
            Minecraft090Repository.addLog(statusMessage, isError = true)
            return
        }
        isFollowing = false
        isJumping = false
        val pecahan = pemain.y - floor(pemain.y)
        val setinggiMata = pecahan > 0.5f && pecahan < 0.75f
        val kaki = if (setinggiMata) (pemain.y - 1.62f).roundToInt() else pemain.y.roundToInt()
        tambahMata = if (setinggiMata) 0f else 1.62f
        tanahY = pemain.y
        posY = tanahY
        baseGroundY = tanahY

        var ux = 0
        var uz = 0
        if (abs(posX - pemain.x) > abs(posZ - pemain.z)) {
            ux = if (posX > pemain.x) 1 else -1
        } else {
            uz = if (posZ > pemain.z) 1 else -1
        }
        val bx = floor(posX).toInt() + 4 * ux
        val bz = floor(posZ).toInt() + 4 * uz
        val r = Rumah090(bx, kaki, bz, -ux, -uz)
        rumah = r
        susun(r, bongkar = false)

        jumlahPasang = 0
        totalPasangTarget = r.langkah.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "house"
        statusMessage = "Rumah 4x4 dibangun dalam ${JEDA_MS / 1000} detik"
        Minecraft090Repository.updateRumah("membangun (0/${r.langkah.size})")
        Minecraft090Repository.updateResponse("OK: $statusMessage")
        Minecraft090Repository.addLog(statusMessage)
    }

    private fun mulaiRumahModern() {
        if (tugas.isNotEmpty()) {
            Minecraft090Repository.updateResponse("Info: masih mengerjakan rumah")
            return
        }
        val pemain = resolveFollowTarget()
        if (pemain == null) {
            statusMessage = "Belum melihat pemain"
            Minecraft090Repository.updateResponse("Info: $statusMessage, gerakkan pemainmu sedikit")
            Minecraft090Repository.addLog(statusMessage, isError = true)
            return
        }
        isFollowing = false
        isJumping = false
        val pecahan = pemain.y - floor(pemain.y)
        val setinggiMata = pecahan > 0.5f && pecahan < 0.75f
        val kaki = if (setinggiMata) (pemain.y - 1.62f).roundToInt() else pemain.y.roundToInt()
        tambahMata = if (setinggiMata) 0f else 1.62f
        tanahY = pemain.y
        posY = tanahY
        baseGroundY = tanahY

        var ux = 0
        var uz = 0
        if (abs(posX - pemain.x) > abs(posZ - pemain.z)) {
            ux = if (posX > pemain.x) 1 else -1
        } else {
            uz = if (posZ > pemain.z) 1 else -1
        }
        val bx = floor(posX).toInt() + 4 * ux
        val bz = floor(posZ).toInt() + 4 * uz
        val rm = RumahModern090(bx, kaki, bz, -ux, -uz)
        rumahModern = rm
        susunLangkah(rm.langkah, rm.keluar, bongkar = false, rute = rm::rute)

        jumlahPasang = 0
        totalPasangTarget = rm.langkah.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "modern_house"
        val logMsg = "Custom build dimulai: rumah_modern_putih — ${rm.langkah.size} blok, item: 155:0/1/2 + 20 + 98 + 50 + 89"
        statusMessage = "${emojiFor(activeCommandLabel)} Rumah modern putih 5x5 dimulai (${rm.langkah.size} blok)"
        Minecraft090Repository.updateRumah("modern (0/${rm.langkah.size})")
        Minecraft090Repository.updateResponse("OK: $statusMessage")
        Minecraft090Repository.addLog(logMsg)
    }

    private fun mulaiCustom(bp: CustomBlueprint) {
        if (tugas.isNotEmpty()) {
            val msg = "Info: masih mengerjakan tugas lain"
            Minecraft090Repository.updateResponse(msg)
            Minecraft090Repository.addLog(msg)
            return
        }
        isFollowing = false
        isJumping = false

        val pemain = resolveFollowTarget()
        val kakiDefault: Int
        if (pemain != null) {
            val pecahan = pemain.y - floor(pemain.y)
            val setinggiMata = pecahan > 0.5f && pecahan < 0.75f
            kakiDefault = if (setinggiMata) (pemain.y - 1.62f).roundToInt() else pemain.y.roundToInt()
            tambahMata = if (setinggiMata) 0f else 1.62f
            tanahY = pemain.y
            posY = tanahY
            baseGroundY = tanahY
        } else {
            kakiDefault = feetY()
            tanahY = posY
            baseGroundY = posY
        }

        val parsedOrigin = CustomBlueprintParser.parseOriginCoords(bp.origin)
        val bx: Int
        val kaki: Int
        val bz: Int
        if (parsedOrigin != null) {
            bx = parsedOrigin.first
            kaki = parsedOrigin.second
            bz = parsedOrigin.third
        } else {
            var ux = 0
            var uz = 0
            if (pemain != null) {
                if (abs(posX - pemain.x) > abs(posZ - pemain.z)) {
                    ux = if (posX > pemain.x) 1 else -1
                } else {
                    uz = if (posZ > pemain.z) 1 else -1
                }
            } else {
                val rad = yaw * (PI / 180.0)
                val fx = -sin(rad)
                val fz = cos(rad)
                if (abs(fx) >= abs(fz)) {
                    ux = if (fx >= 0) -1 else 1
                } else {
                    uz = if (fz >= 0) -1 else 1
                }
            }
            bx = floor(posX).toInt() + 4 * ux
            kaki = kakiDefault
            bz = floor(posZ).toInt() + 4 * uz
        }

        val daftarLangkah = bp.steps.map { step ->
            val blok = Blok090(bx + step.dx, kaki + step.dy, bz + step.dz)
            val tinggi = if (step.dy > 3) Minecraft090Packet.TERBANG else 0f
            Langkah090(
                berdiri = Titik090(blok.x + 2.0f, blok.z + 2.0f, tinggi),
                blok = blok,
                sandaran = Blok090(blok.x, blok.y - 1, blok.z),
                sisi = step.face,
                bahan = step.item,
                meta = step.meta
            )
        }

        var di = Titik090(posX, posZ)
        for (l in daftarLangkah) {
            if (l.berdiri != di) {
                tugas.add(Tugas.Jalan(l.berdiri))
                di = l.berdiri
            }
            tugas.add(Tugas.Pasang(l))
        }

        jumlahPasang = 0
        totalPasangTarget = daftarLangkah.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "build_custom:${bp.name}"
        statusMessage = "Custom build dimulai: ${bp.name} — ${bp.steps.size} blok, origin=${bp.origin}"
        Minecraft090Repository.updateRumah("custom:${bp.name} (0/${daftarLangkah.size})")
        Minecraft090Repository.updateResponse("OK: $statusMessage")
        Minecraft090Repository.addLog(statusMessage)
    }

    private fun executeDestroy() {
        if (placedBlocks.isEmpty()) {
            statusMessage = "Tidak ada blok bangunan untuk dihancurkan"
            Minecraft090Repository.updateResponse("Info: Belum ada blok yang dipasang bot")
            Minecraft090Repository.addLog(statusMessage)
            return
        }
        val r = rumah
        val rm = if (r == null) rumahModern else null
        val blokTarget = (r?.langkah ?: rm?.langkah)?.map { it.blok }?.filter { b ->
            placedBlocks.any { it.x == b.x && it.y == b.y && it.z == b.z }
        }.orEmpty()
        val blokSet = blokTarget.toSet()
        val toDestroy = placedBlocks.toList().asReversed().filter { Blok090(it.x, it.y, it.z) !in blokSet }
        placedBlocks.removeAll(toDestroy.toSet())
        for (coord in toDestroy) {
            client.sendReliableOrdered(Minecraft090Packet.encodeSwingArm(entityId))
            client.sendReliableOrdered(Minecraft090Packet.encodeDestroyBlock(entityId, coord.x, coord.y, coord.z))
        }
        if (r != null && blokTarget.isNotEmpty()) {
            susun(r, bongkar = true)
            jumlahPasang = 0
            waktuTugasMs = System.currentTimeMillis() + JEDA_MS
            Minecraft090Repository.updateRumah("membongkar (${blokTarget.size} blok)")
        } else if (rm != null && blokTarget.isNotEmpty()) {
            susunLangkah(rm.langkah, rm.keluar, bongkar = true, rute = rm::rute)
            jumlahPasang = 0
            waktuTugasMs = System.currentTimeMillis() + JEDA_MS
            Minecraft090Repository.updateRumah("membongkar (${blokTarget.size} blok)")
        }
        statusMessage = "Menghancurkan ${toDestroy.size + blokTarget.size} blok bangunan"
        Minecraft090Repository.updateResponse("OK: $statusMessage")
        Minecraft090Repository.addLog(statusMessage)
    }

    /** Susun antrean tugas rumah: bongkar=false (bangun) atau bongkar=true (susun(True) terbalik). */
    private fun susun(r: Rumah090, bongkar: Boolean) {
        susunLangkah(r.langkah, r.depan, bongkar = bongkar, rute = r::rute)
    }

    private fun susunLangkah(
        langkah: List<Langkah090>,
        akhir: Titik090,
        bongkar: Boolean,
        rute: (Titik090, Titik090) -> List<Titik090>
    ) {
        var di = Titik090(posX, posZ)
        // saat membongkar, hanya blok yang benar-benar sudah dipasang (penting kalau di-Stop di tengah)
        val daftar = if (bongkar) {
            langkah.asReversed().filter { l ->
                placedBlocks.any { it.x == l.blok.x && it.y == l.blok.y && it.z == l.blok.z }
            }
        } else {
            langkah
        }
        for (l in daftar) {
            if (l.berdiri != di) {
                rute(di, l.berdiri).forEach { tugas.add(Tugas.Jalan(it)) }
                di = l.berdiri
            }
            if (bongkar) {
                tugas.add(Tugas.Hancur(l.blok))
            } else {
                tugas.add(Tugas.Pasang(l))
            }
        }
        rute(di, akhir).forEach { tugas.add(Tugas.Jalan(it)) }
    }

    private fun batalkanTugas() {
        if (tugas.isEmpty()) return
        tugas.clear()
        totalPasangTarget = 0
        posY = tanahY
        baseGroundY = tanahY
        client.sendReliableOrdered(
            Minecraft090Packet.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch, yaw)
        )
        Minecraft090Repository.addLog("Pekerjaan rumah 0.9.0 dihentikan")
    }

    private fun jalankanTugas(dt: Float) {
        if (System.currentTimeMillis() >= waktuTugasMs) {
            when (val t = tugas.peekFirst()) {
                is Tugas.Jalan -> melangkah(t.ke, dt)
                is Tugas.Pasang -> {
                    tugas.pollFirst()
                    pasang(t.langkah)
                    waktuTugasMs = System.currentTimeMillis() + 450L
                }
                is Tugas.Hancur -> {
                    tugas.pollFirst()
                    hancurkan(t.blok)
                    waktuTugasMs = System.currentTimeMillis() + 450L
                }
                null -> Unit
            }
            if (tugas.isEmpty()) {
                val finished = activeCommandLabel
                activeCommandLabel = "idle"
                if (finished == "house") {
                    Minecraft090Repository.updateRumah("selesai (${rumah?.langkah?.size ?: 0} blok)")
                    statusMessage = "Pekerjaan rumah selesai"
                } else if (finished == "modern_house") {
                    val total = if (totalPasangTarget > 0) totalPasangTarget else (rumahModern?.langkah?.size ?: jumlahPasang)
                    Minecraft090Repository.updateRumah("modern selesai ($total blok)")
                    statusMessage = "${emojiFor(finished)} Rumah modern 0.9.0 selesai ($total blok)"
                    totalPasangTarget = 0
                } else if (finished.startsWith("build_custom:")) {
                    val customName = finished.removePrefix("build_custom:")
                    val total = if (totalPasangTarget > 0) totalPasangTarget else jumlahPasang
                    Minecraft090Repository.updateRumah("custom:$customName ($jumlahPasang/$total)")
                    statusMessage = "Custom build $customName selesai ($jumlahPasang/$total blok)"
                    totalPasangTarget = 0
                } else if (finished == "destroy") {
                    Minecraft090Repository.updateRumah("belum ada")
                    rumah = null
                    rumahModern = null
                    totalPasangTarget = 0
                    statusMessage = "Pekerjaan rumah selesai"
                } else {
                    statusMessage = "Pekerjaan rumah selesai"
                }
                Minecraft090Repository.addLog(statusMessage)
            }
        }
        client.sendReliableOrdered(
            Minecraft090Packet.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch, yaw)
        )
    }

    private fun melangkah(ke: Titik090, dt: Float) {
        val dx = ke.x - posX
        val dy = tanahY + ke.tinggi - posY
        val dz = ke.z - posZ
        val jarak = sqrt(dx * dx + dy * dy + dz * dz)
        val step = 3.5f * dt
        if (jarak <= step) {
            posX = ke.x
            posY = tanahY + ke.tinggi
            posZ = ke.z
            tugas.pollFirst()
        } else {
            if (sqrt(dx * dx + dz * dz) > 0.1f) hadap(ke.x, posY + tambahMata, ke.z)
            posX += dx / jarak * step
            posY += dy / jarak * step
            posZ += dz / jarak * step
        }
    }

    private fun hadap(x: Float, y: Float, z: Float) {
        val dx = x - posX
        val dy = y - (posY + tambahMata)
        val dz = z - posZ
        yaw = ((atan2(-dx, dz) * (180.0 / PI)).toFloat()).mod(360f)
        pitch = -(atan2(dy, sqrt(dx * dx + dz * dz)) * (180.0 / PI)).toFloat()
    }

    private fun ayunKe(blok: Blok090) {
        hadap(blok.x + 0.5f, blok.y + 0.5f, blok.z + 0.5f)
        client.sendReliableOrdered(
            Minecraft090Packet.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch, yaw)
        )
        client.sendReliableOrdered(Minecraft090Packet.encodeSwingArm(entityId))
    }

    private fun pasang(l: Langkah090) {
        if (l.blok.y !in 1..127) return
        ayunKe(l.blok)
        placeBlock(
            tx = l.blok.x, ty = l.blok.y, tz = l.blok.z,
            sx = l.sandaran.x, sy = l.sandaran.y, sz = l.sandaran.z,
            face = l.sisi, item = l.bahan, meta = l.meta
        )
        jumlahPasang++
        if (activeCommandLabel == "modern_house") {
            val total = if (totalPasangTarget > 0) totalPasangTarget else (rumahModern?.langkah?.size ?: jumlahPasang)
            statusMessage = "Membangun rumah modern 0.9.0 (Quartz) $jumlahPasang/$total"
            Minecraft090Repository.updateRumah("modern ($jumlahPasang/$total)")
            Minecraft090Repository.addLog(statusMessage)
        } else if (activeCommandLabel.startsWith("build_custom:")) {
            val customName = activeCommandLabel.removePrefix("build_custom:")
            val total = if (totalPasangTarget > 0) totalPasangTarget else jumlahPasang
            statusMessage = "Membangun custom $customName $jumlahPasang/$total"
            Minecraft090Repository.updateRumah("custom:$customName ($jumlahPasang/$total)")
            Minecraft090Repository.addLog(statusMessage)
        } else {
            val total = rumah?.langkah?.size ?: 0
            statusMessage = "Membangun rumah 0.9.0 $jumlahPasang/$total"
            Minecraft090Repository.updateRumah("membangun ($jumlahPasang/$total)")
        }
    }

    private fun hancurkan(blok: Blok090) {
        ayunKe(blok)
        client.sendReliableOrdered(Minecraft090Packet.encodeDestroyBlock(entityId, blok.x, blok.y, blok.z))
        placedBlocks.removeAll { it.x == blok.x && it.y == blok.y && it.z == blok.z }
        jumlahPasang++
        statusMessage = "Membongkar rumah 0.9.0 ($jumlahPasang blok)"
        Minecraft090Repository.updateRumah("membongkar ($jumlahPasang blok)")
    }

    private fun placeBlock(
        tx: Int, ty: Int, tz: Int,
        sx: Int, sy: Int, sz: Int,
        face: Int, item: Int, meta: Int = 0
    ): Boolean {
        val clampedY = ty.coerceIn(1, 127)
        val safeMeta = meta.coerceIn(0, 15)
        client.sendReliableOrdered(Minecraft090Packet.encodeSwingArm(entityId))
        client.sendReliableOrdered(
            Minecraft090Packet.encodeUseItem(entityId, item, safeMeta, Minecraft090Packet.SLOT)
        )
        val sent = client.sendReliableOrdered(
            Minecraft090Packet.encodePlaceBlock(
                x = sx, y = sy, z = sz,
                face = face, item = item, meta = safeMeta,
                entityId = entityId,
                hitX = 0.5f, hitY = 0.5f, hitZ = 0.5f,
                botX = posX, botY = posY, botZ = posZ
            )
        )
        placedBlocks.add(PlacedBlock090(tx, clampedY, tz, item, safeMeta))
        return sent
    }

    private fun behindOffset(): Pair<Int, Int> {
        val rad = yaw * (PI / 180.0)
        val fx = -sin(rad)
        val fz = cos(rad)
        val bx = (-fx * 2.0).roundToInt()
        val bz = (-fz * 2.0).roundToInt()
        return if (bx == 0 && bz == 0) 0 to -2 else bx to bz
    }

    private fun resolveFollowTarget(): TrackedPlayer090? {
        val players = playersMap.values.toList()
        if (players.isEmpty()) return null
        if (followTargetName.isNotBlank()) {
            players.firstOrNull {
                it.name.equals(followTargetName, ignoreCase = true) ||
                    it.name.contains(followTargetName, ignoreCase = true)
            }?.let { return it }
        }
        return players.minByOrNull { distanceTo(it) }
    }

    private fun distanceTo(player: TrackedPlayer090): Float {
        val dx = player.x - posX
        val dy = player.y - posY
        val dz = player.z - posZ
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private fun buildState(): BotState090 {
        val players = playersMap.values.toList().sortedBy { it.name.lowercase() }
        val nearest = players.minByOrNull { distanceTo(it) }
        return BotState090(
            connected = running.get() && client.isConnected,
            loggedIn = loggedIn,
            host = host,
            port = port,
            botName = BOT_NAME,
            eid = entityId,
            raknetVersion = client.raknetVersion.toInt() and 0xFF,
            x = posX,
            y = posY,
            z = posZ,
            yaw = yaw,
            pitch = pitch,
            players = players,
            nearestPlayer = nearest?.name ?: "-",
            nearestDistance = nearest?.let { distanceTo(it) } ?: -1f,
            targetPlayer = followTargetName,
            placedBlocks = placedBlocks.toList(),
            rumahStatus = Minecraft090Repository.rumah,
            activeCommand = activeCommandLabel,
            queueSize = antrean.size,
            pendingAckCount = client.pendingAckCount(),
            pingMs = lastPingRttMs,
            statusMessage = statusMessage
        )
    }

    private fun publishState() {
        Minecraft090Repository.updateState(buildState())
    }

    private fun emojiFor(label: String): String = when {
        label == "modern_house" -> "🏡"
        label == "house" -> "🏠"
        label.startsWith("build_custom:") -> "🏗️"
        label == "destroy" -> "💥"
        else -> "🤖"
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.1f", v)
}

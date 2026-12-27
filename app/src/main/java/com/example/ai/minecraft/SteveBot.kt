package com.example.ai.minecraft

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Port of steve_bot.py Bot class for Minecraft PE 0.6.1 (RakNet UDP Protocol 9).
 * Manages connection handshake, login, command queue (max 50), receive/physics/ping threads,
 * player following (4 blocks/s), sin-curve jump (0.6s), cobblestone tower/wall building, and block destroy.
 */
object SteveBot {
    const val BOT_NAME = "SteveAI"
    const val MAX_QUEUE_SIZE = 50
    const val FOLLOW_SPEED_BLOCKS_PER_SEC = 4.0f
    const val JUMP_DURATION_SEC = 0.6f
    const val JUMP_HEIGHT_BLOCKS = 1.25f
    const val TICK_MS = 100L
    const val PING_INTERVAL_MS = 3000L
    const val JEDA_MS = 5000L // waktu untuk kembali ke game sebelum membangun
    const val BATU = MinecraftPEPacket.BLOCK_COBBLESTONE // 4

    sealed class BotCommand(val label: String) {
        data class Follow(val playerName: String = "") : BotCommand(
            if (playerName.isBlank()) "follow (terdekat)" else "follow $playerName"
        )
        object Jump : BotCommand("jump")
        object BuildTower : BotCommand("tower")
        object BuildWall : BotCommand("wall")
        object BuildHouse : BotCommand("house")
        data class BuildModernHouse(val variant: String = "modern") : BotCommand("modern_house")
        data class BuildCustom(val blueprint: CustomBlueprint) : BotCommand("build_custom:${blueprint.name}")
        data class BuildBridge(val panjang: Int = 10, val lebar: Int = 2) : BotCommand("bridge ${panjang}x${lebar}")
        data class BuildFarm(val ukuran: Int = 5) : BotCommand("farm ${ukuran}x${ukuran}")
        data class Mine(val radius: Int = 3) : BotCommand("mine r=$radius")
        data class Goto(val x: Float, val y: Float, val z: Float) : BotCommand("goto (${x.toInt()},${y.toInt()},${z.toInt()})")
        data class ClearArea(val radius: Int = 2) : BotCommand("clear r=$radius")
        object CancelAll : BotCommand("cancel_all")
        object Destroy : BotCommand("destroy")
        object Stop : BotCommand("stop")
        data class Chat(val message: String) : BotCommand("chat: $message")
    }

    data class PrioritizedCommand(
        val cmd: BotCommand,
        val priority: Int,
        val timestamp: Long = System.currentTimeMillis()
    ) : Comparable<PrioritizedCommand> {
        override fun compareTo(other: PrioritizedCommand): Int {
            val p = other.priority.compareTo(this.priority)
            return if (p != 0) p else this.timestamp.compareTo(other.timestamp)
        }
    }

    private val running = AtomicBoolean(false)
    private val client = RakNetClient(logger = { msg, isError ->
        MinecraftBridgeRepository.addLog(msg, isError = isError)
    })

    /** Antrean perintah berprioritas (maksimal 50). */
    private val antrean = PriorityBlockingQueue<PrioritizedCommand>(MAX_QUEUE_SIZE)

    private val playersMap = ConcurrentHashMap<Int, TrackedPlayer>()
    private val placedBlocks = CopyOnWriteArrayList<PlacedBlockCoord>()

    @Volatile
    private var host: String = MinecraftBridgeRepository.DEFAULT_HOST

    @Volatile
    private var port: Int = MinecraftBridgeRepository.DEFAULT_PORT

    @Volatile
    private var entityId: Int = 0

    @Volatile
    private var loggedIn: Boolean = false

    @Volatile
    private var posX: Float = 0f

    @Volatile
    private var posY: Float = 64f

    @Volatile
    private var posZ: Float = 0f

    @Volatile
    private var yaw: Float = 0f

    @Volatile
    private var pitch: Float = 0f

    @Volatile
    private var baseGroundY: Float = 64f

    @Volatile
    private var isFollowing: Boolean = false

    @Volatile
    private var followTargetName: String = ""

    @Volatile
    private var jumpStartMs: Long = 0L

    @Volatile
    private var isJumping: Boolean = false

    @Volatile
    private var activeCommandLabel: String = "idle"

    @Volatile
    private var lastPingSentMs: Long = 0L

    @Volatile
    private var lastPingRttMs: Long = -1L

    @Volatile
    private var statusMessage: String = "Belum terhubung"

    /** Pekerjaan bertahap (rumah), dijalankan sedikit demi sedikit oleh thread fisika. */
    private sealed class Tugas {
        data class Jalan(val ke: Titik) : Tugas()
        data class Pasang(val langkah: Langkah) : Tugas()
        data class Hancur(val blok: Blok) : Tugas()
    }

    private val tugas = java.util.concurrent.ConcurrentLinkedDeque<Tugas>()
    private var rumah: Rumah? = null
    private var rumahModern: RumahModern? = null
    private var tanahY: Float = 64f
    private var tambahMata: Float = 0f
    private var waktuTugasMs: Long = 0L
    private var jumlahPasang: Int = 0

    @Volatile
    private var totalPasangTarget: Int = 0

    private var receiveThread: Thread? = null
    private var physicsThread: Thread? = null
    private var pingThread: Thread? = null

    suspend fun testConnection(host: String, port: Int): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim().ifBlank { MinecraftBridgeRepository.DEFAULT_HOST }
        val safePort = port.coerceIn(1, 65535)
        MinecraftBridgeRepository.updateCommand("test_connection $cleanHost:$safePort")
        val result = RakNetClient(logger = { msg, isError ->
            MinecraftBridgeRepository.addLog(msg, isError = isError)
        }).testConnection(cleanHost, safePort)
        MinecraftBridgeRepository.updateResponse(result.second)
        MinecraftBridgeRepository.addLog(result.second, isError = !result.first)
        result
    }

    suspend fun connect(host: String, port: Int): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        disconnect()
        val cleanHost = host.trim().ifBlank { MinecraftBridgeRepository.DEFAULT_HOST }
        val safePort = port.coerceIn(1, 65535)
        this@SteveBot.host = cleanHost
        this@SteveBot.port = safePort
        loggedIn = false
        entityId = 0
        playersMap.clear()
        placedBlocks.clear()
        antrean.clear()
        tugas.clear()
        rumah = null
        rumahModern = null
        isFollowing = false
        isJumping = false
        activeCommandLabel = "connecting"
        statusMessage = "Handshake RakNet ke $cleanHost:$safePort..."
        publishState()

        MinecraftBridgeRepository.updateCommand("connect $cleanHost:$safePort")
        val (ok, msg) = client.connectAndHandshake(cleanHost, safePort)
        if (!ok) {
            statusMessage = msg
            activeCommandLabel = "idle"
            MinecraftBridgeRepository.setError(msg)
            MinecraftBridgeRepository.updateResponse(msg)
            MinecraftBridgeRepository.addLog(msg, isError = true)
            publishState()
            return@withContext false to msg
        }

        running.set(true)
        statusMessage = "Terhubung — menunggu 0x10 & Login..."
        MinecraftBridgeRepository.setError(null)
        MinecraftBridgeRepository.addLog(msg)
        publishState()

        startLoops()

        val finalMsg = "SteveAI aktif terhubung ke $cleanHost:$safePort (UDP RakNet Protokol 9)"
        MinecraftBridgeRepository.updateResponse(finalMsg)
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
        MinecraftBridgeRepository.clearProgress()
        statusMessage = "Terputus"
        if (wasRunning) {
            MinecraftBridgeRepository.addLog("SteveAI terputus dari $host:$port")
            MinecraftBridgeRepository.updateResponse("Disconnected")
        }
        publishState()
    }

    fun follow(playerName: String = ""): Boolean {
        return enqueueCommand(BotCommand.Follow(playerName.trim()))
    }

    fun jump(): Boolean {
        return enqueueCommand(BotCommand.Jump)
    }

    fun buildTower(): Boolean {
        return enqueueCommand(BotCommand.BuildTower)
    }

    fun buildWall(): Boolean {
        return enqueueCommand(BotCommand.BuildWall)
    }

    fun buildHouse(): Boolean {
        return enqueueCommand(BotCommand.BuildHouse)
    }

    fun buildModernHouse(): Boolean {
        return enqueueCommand(BotCommand.BuildModernHouse())
    }

    fun buildCustom(blueprint: CustomBlueprint): Boolean {
        return enqueueCommand(BotCommand.BuildCustom(blueprint))
    }

    fun buildBridge(panjang: Int = 10, lebar: Int = 2): Boolean {
        return enqueueCommand(BotCommand.BuildBridge(panjang.coerceAtLeast(1), lebar.coerceAtLeast(1)))
    }

    fun buildFarm(ukuran: Int = 5): Boolean {
        return enqueueCommand(BotCommand.BuildFarm(ukuran.coerceAtLeast(1)))
    }

    fun mine(radius: Int = 3): Boolean {
        return enqueueCommand(BotCommand.Mine(radius.coerceAtLeast(1)))
    }

    fun goto(x: Float, y: Float, z: Float): Boolean {
        return enqueueCommand(BotCommand.Goto(x, y, z))
    }

    fun clearArea(radius: Int = 2): Boolean {
        return enqueueCommand(BotCommand.ClearArea(radius.coerceAtLeast(1)))
    }

    fun cancelAll(): Boolean {
        antrean.clear()
        batalkanTugas()
        isFollowing = false
        isJumping = false
        activeCommandLabel = "idle"
        totalPasangTarget = 0
        jumlahPasang = 0
        MinecraftBridgeRepository.clearProgress()
        statusMessage = "Semua antrean dibatalkan"
        MinecraftBridgeRepository.updateCommand("cancel_all")
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog("Semua antrean dibatalkan")
        publishState()
        return true
    }

    /** true selama tugas bertahap (rumah, jembatan, kebun, tambang, clear, goto) sedang berjalan. */
    fun isBuilding(): Boolean = tugas.isNotEmpty()

    fun destroy(): Boolean {
        return enqueueCommand(BotCommand.Destroy)
    }

    fun stop(): Boolean {
        return enqueueCommand(BotCommand.Stop)
    }

    fun sendChat(message: String): Boolean {
        return enqueueCommand(BotCommand.Chat(message.trim()))
    }

    private fun priorityFor(cmd: BotCommand): Int = when (cmd) {
        is BotCommand.Stop, is BotCommand.CancelAll -> 100
        is BotCommand.Follow, is BotCommand.Goto -> 80
        is BotCommand.BuildHouse, is BotCommand.BuildModernHouse, is BotCommand.BuildCustom, is BotCommand.BuildTower,
        is BotCommand.BuildWall, is BotCommand.BuildBridge, is BotCommand.BuildFarm -> 50
        is BotCommand.Mine, is BotCommand.ClearArea, is BotCommand.Destroy, is BotCommand.Jump -> 20
        is BotCommand.Chat -> 10
    }

    fun enqueueCommand(command: BotCommand): Boolean {
        if (!running.get() && command !is BotCommand.Stop && command !is BotCommand.CancelAll) {
            val warn = "Bot SteveAI belum terhubung. Tekan Start Bot terlebih dahulu."
            MinecraftBridgeRepository.updateResponse(warn)
            MinecraftBridgeRepository.addLog(warn, isError = true)
            return false
        }
        val prio = priorityFor(command)
        if (antrean.size >= MAX_QUEUE_SIZE) {
            // Buang perintah dengan prioritas terendah agar Stop/CancelAll tetap aman
            antrean.maxOrNull()?.let { antrean.remove(it) }
        }
        val accepted = antrean.offer(PrioritizedCommand(command, prio))
        MinecraftBridgeRepository.updateCommand(command.label)
        MinecraftBridgeRepository.addLog(
            "Perintah masuk antrean: ${command.label} (antrean=${antrean.size}, prio=$prio)"
        )
        publishState()
        return accepted
    }

    fun getState(): BotState {
        return buildCurrentState()
    }

    private fun startLoops() {
        receiveThread = Thread({
            while (running.get() && !Thread.currentThread().isInterrupted) {
                try {
                    val payloads = client.receivePayloads()
                    for (raw in payloads) {
                        handleIncomingPayload(raw)
                    }
                    if (client.hasTimedOut()) {
                        statusMessage = "Timeout 60 detik tanpa respon server"
                        MinecraftBridgeRepository.addLog(statusMessage, isError = true)
                        running.set(false)
                        client.close()
                        publishState()
                        break
                    }
                } catch (_: InterruptedException) {
                    break
                } catch (t: Throwable) {
                    MinecraftBridgeRepository.addLog("Receive error: ${t.message}", isError = true)
                }
            }
        }, "SteveBot-Receive").apply {
            isDaemon = true
            start()
        }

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
                    MinecraftBridgeRepository.addLog("Physics error: ${t.message}", isError = true)
                }
            }
        }, "SteveBot-Physics").apply {
            isDaemon = true
            start()
        }

        pingThread = Thread({
            while (running.get() && !Thread.currentThread().isInterrupted) {
                try {
                    if (client.isConnected) {
                        val now = System.currentTimeMillis()
                        lastPingSentMs = now
                        client.sendReliableOrdered(MinecraftPEPacket.encodePing(now))
                    }
                    Thread.sleep(PING_INTERVAL_MS)
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                    // Ignore transient errors while disconnecting
                }
            }
        }, "SteveBot-Ping").apply {
            isDaemon = true
            start()
        }
    }

    private fun handleIncomingPayload(raw: ByteArray) {
        val packet = MinecraftPEPacket.parseFullPacket(raw) ?: return
        when (packet) {
            is Packet.Ping -> {
                client.sendReliableOrdered(MinecraftPEPacket.encodePong(packet.pingId))
            }
            is Packet.Pong -> {
                if (lastPingSentMs > 0L) {
                    lastPingRttMs = (System.currentTimeMillis() - lastPingSentMs).coerceAtLeast(1L)
                }
            }
            is Packet.ConnectionAccepted -> {
                val incoming = MinecraftPEPacket.encodeNewIncomingConnection(
                    host = host,
                    port = port,
                    sendPingTime = 0L,
                    sendPongTime = System.currentTimeMillis()
                )
                client.sendReliableOrdered(incoming)
                sendLoginSequence()
                MinecraftBridgeRepository.addLog("0x10 accepted -> kirim 0x13 & 0x82 Login ($BOT_NAME)")
            }
            is Packet.LoginStatus -> {
                if (packet.isOk) {
                    loggedIn = true
                    statusMessage = "Login OK sebagai $BOT_NAME"
                    MinecraftBridgeRepository.addLog("0x83 Login Status: OK (0)")
                } else {
                    statusMessage = "Login gagal (status=${packet.status})"
                    MinecraftBridgeRepository.addLog(statusMessage, isError = true)
                }
                publishState()
            }
            is Packet.StartGame -> {
                entityId = packet.entityId
                posX = packet.x
                posY = packet.y
                posZ = packet.z
                baseGroundY = packet.y
                loggedIn = true
                // WAJIB: tanpa Ready, game tidak memunculkan bot
                client.sendReliableOrdered(MinecraftPEPacket.encodeReady(1))
                client.sendReliableOrdered(
                    MinecraftPEPacket.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch)
                )
                activeCommandLabel = "idle"
                statusMessage = "Di dunia (EID $entityId)"
                MinecraftBridgeRepository.addLog(
                    "0x87 StartGame: EID=$entityId @ (${fmt(posX)}, ${fmt(posY)}, ${fmt(posZ)})"
                )
                publishState()
            }
            is Packet.SpawnPlayer -> {
                if (packet.entityId != entityId) {
                    playersMap[packet.entityId] = TrackedPlayer(
                        eid = packet.entityId,
                        name = packet.username.ifBlank { "Player_${packet.entityId}" },
                        x = packet.x,
                        y = packet.y,
                        z = packet.z
                    )
                    MinecraftBridgeRepository.addLog("0x89 SpawnPlayer: ${packet.username} (EID ${packet.entityId})")
                }
            }
            is Packet.MoveEntity -> {
                val existing = playersMap[packet.entityId]
                if (existing != null) {
                    playersMap[packet.entityId] = existing.copy(x = packet.x, y = packet.y, z = packet.z)
                }
            }
            is Packet.MovePlayer -> {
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
                    playersMap[packet.entityId] = TrackedPlayer(
                        eid = packet.entityId,
                        name = name,
                        x = packet.x,
                        y = packet.y,
                        z = packet.z
                    )
                }
            }
            is Packet.ChatMessage -> {
                MinecraftBridgeRepository.addLog("Chat: ${packet.message}")
            }
            is Packet.Disconnect -> {
                statusMessage = "Server mengirim Disconnect (0x15)"
                MinecraftBridgeRepository.addLog(statusMessage, isError = true)
                running.set(false)
                client.close()
                publishState()
            }
            else -> Unit
        }
    }

    private fun sendLoginSequence() {
        val loginPacket = MinecraftPEPacket.encodeLogin(username = BOT_NAME, protocol1 = 9, protocol2 = 9)
        client.sendReliableOrdered(loginPacket)
        statusMessage = "Mengirim Login ($BOT_NAME)..."
    }

    private fun processQueuedCommands() {
        var entry = antrean.poll()
        while (entry != null) {
            val cmd = entry.cmd
            // perintah yang TIDAK membatalkan tugas bertahap
            val lanjut = cmd is BotCommand.Jump || cmd is BotCommand.Chat ||
                cmd is BotCommand.BuildHouse || cmd is BotCommand.BuildModernHouse ||
                cmd is BotCommand.BuildCustom || cmd is BotCommand.BuildBridge ||
                cmd is BotCommand.BuildFarm || cmd is BotCommand.Mine ||
                cmd is BotCommand.Goto || cmd is BotCommand.ClearArea
            if (!lanjut) batalkanTugas()
            when (cmd) {
                is BotCommand.BuildHouse -> mulaiRumah()
                is BotCommand.BuildModernHouse -> mulaiRumahModern()
                is BotCommand.BuildCustom -> mulaiCustom(cmd.blueprint)
                is BotCommand.BuildBridge -> mulaiJembatan(cmd.panjang, cmd.lebar)
                is BotCommand.BuildFarm -> mulaiPetak(cmd.ukuran)
                is BotCommand.Mine -> mulaiTambang(cmd.radius)
                is BotCommand.Goto -> mulaiGoto(cmd.x, cmd.y, cmd.z)
                is BotCommand.ClearArea -> mulaiClear(cmd.radius)
                is BotCommand.CancelAll -> {
                    antrean.clear()
                    batalkanTugas()
                    isFollowing = false
                    isJumping = false
                    activeCommandLabel = "idle"
                    totalPasangTarget = 0
                    jumlahPasang = 0
                    MinecraftBridgeRepository.clearProgress()
                    statusMessage = "Semua antrean dibatalkan"
                    MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
                    MinecraftBridgeRepository.addLog("Semua antrean dibatalkan")
                }
                is BotCommand.Follow -> {
                    followTargetName = cmd.playerName
                    isFollowing = true
                    activeCommandLabel = if (cmd.playerName.isBlank()) "follow (terdekat)" else "follow:${cmd.playerName}"
                    statusMessage = "Mengikuti ${cmd.playerName.ifBlank { "pemain terdekat" }}"
                    MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
                }
                is BotCommand.Jump -> {
                    if (!isJumping && tugas.isEmpty()) {
                        baseGroundY = posY
                        jumpStartMs = System.currentTimeMillis()
                        isJumping = true
                    }
                    activeCommandLabel = "jump"
                    statusMessage = "SteveAI melompat!"
                    client.sendReliableOrdered(MinecraftPEPacket.encodeSwingArm(entityId))
                    MinecraftBridgeRepository.updateResponse("OK: Jump (sin curve 0.6s)")
                }
                is BotCommand.BuildTower -> {
                    activeCommandLabel = "tower"
                    executeBuildTower()
                }
                is BotCommand.BuildWall -> {
                    activeCommandLabel = "wall"
                    executeBuildWall()
                }
                is BotCommand.Destroy -> {
                    activeCommandLabel = "destroy"
                    executeDestroyPlacedBlocks()
                }
                is BotCommand.Stop -> {
                    isFollowing = false
                    isJumping = false
                    posY = baseGroundY
                    activeCommandLabel = "stopped"
                    statusMessage = "SteveAI diam (stop)"
                    MinecraftBridgeRepository.updateResponse("OK: Bot berhenti")
                }
                is BotCommand.Chat -> {
                    if (cmd.message.isNotBlank()) {
                        client.sendReliableOrdered(MinecraftPEPacket.encodeChatMessage(cmd.message))
                        MinecraftBridgeRepository.updateResponse("Chat dikirim: ${cmd.message}")
                    }
                }
            }
            entry = antrean.poll()
        }
    }

    private fun stepPhysics() {
        var moved = false
        val dtSec = TICK_MS / 1000f

        if (tugas.isNotEmpty()) {
            jalankanTugas(dtSec)
            return
        }

        // Follow player at 4 blocks/second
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
                    yaw = (atan2(-dx, dz) * (180.0 / PI)).toFloat()
                    moved = true
                }
                baseGroundY = target.y
                if (!isJumping) {
                    posY = target.y
                }
            }
        }

        // Sin-curve jump (0.6s)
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
                MinecraftPEPacket.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch)
            )
        }
    }

    /** y dari game bisa setinggi mata (kaki + 1,62) atau setinggi kaki. */
    private fun feetY(): Int {
        val frac = baseGroundY - floor(baseGroundY)
        return if (frac > 0.5f && frac < 0.75f) (baseGroundY - 1.62f).roundToInt() else baseGroundY.roundToInt()
    }

    private fun executeBuildTower() {
        val (bx, bz) = behindBlockOffset()
        val baseX = floor(posX).toInt() + bx
        val baseY = feetY()
        val baseZ = floor(posZ).toInt() + bz
        val height = 4
        var placed = 0
        for (dy in 0 until height) {
            val ty = baseY + dy
            if (placeCobblestone(baseX, ty, baseZ)) {
                placed++
            }
        }
        statusMessage = "Menara cobblestone dipasang ($placed blok)"
        MinecraftBridgeRepository.updateResponse("OK: Tower dipasang di ($baseX, $baseY..${baseY + height - 1}, $baseZ)")
        MinecraftBridgeRepository.addLog(statusMessage)
    }

    private fun executeBuildWall() {
        val (bx, bz) = behindBlockOffset()
        val rad = yaw * (PI / 180.0)
        // Perpendicular vector for wall width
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
                if (placeCobblestone(tx, baseY + dy, tz)) {
                    placed++
                }
            }
        }
        statusMessage = "Dinding cobblestone 3x3 dipasang ($placed blok)"
        MinecraftBridgeRepository.updateResponse("OK: Wall 3x3 dipasang ($placed blok)")
        MinecraftBridgeRepository.addLog(statusMessage)
    }

    private fun executeDestroyPlacedBlocks() {
        if (placedBlocks.isEmpty()) {
            statusMessage = "Tidak ada blok bangunan untuk dihancurkan"
            MinecraftBridgeRepository.updateResponse("Info: Belum ada blok yang dipasang bot")
            MinecraftBridgeRepository.addLog(statusMessage)
            return
        }
        // rumah klasik / modern dibongkar sambil berjalan; blok lain (menara/dinding) langsung
        val r = rumah
        val rm = rumahModern
        val blokRumah = r?.langkah?.map { it.blok }?.filter { b ->
            placedBlocks.any { it.x == b.x && it.y == b.y && it.z == b.z }
        }.orEmpty()
        val blokModern = rm?.langkah?.map { it.blok }?.filter { b ->
            placedBlocks.any { it.x == b.x && it.y == b.y && it.z == b.z }
        }.orEmpty()
        val semuaTerjadwal = (blokRumah + blokModern).toSet()
        val toDestroy = placedBlocks.toList().asReversed().filter { Blok(it.x, it.y, it.z) !in semuaTerjadwal }
        placedBlocks.removeAll(toDestroy.toSet())
        for (coord in toDestroy) {
            client.sendReliableOrdered(MinecraftPEPacket.encodeSwingArm(entityId))
            client.sendReliableOrdered(
                MinecraftPEPacket.encodeDestroyBlock(entityId, coord.x, coord.y, coord.z)
            )
        }
        statusMessage = "Menghancurkan ${toDestroy.size + semuaTerjadwal.size} blok bangunan"
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog(statusMessage)

        if (rm != null && blokModern.isNotEmpty()) {
            var di = Titik(posX, posZ)
            val berdiri = rm.langkah.associate { it.blok to it.berdiri }
            for (blok in blokModern.asReversed()) {
                val tujuan = berdiri.getValue(blok)
                if (tujuan != di) {
                    rm.rute(di, tujuan).forEach { tugas.add(Tugas.Jalan(it)) }
                    di = tujuan
                }
                tugas.add(Tugas.Hancur(blok))
            }
            rm.rute(di, rm.keluar).forEach { tugas.add(Tugas.Jalan(it)) }
            jumlahPasang = 0
            totalPasangTarget = blokModern.size
            activeCommandLabel = "destroy"
            waktuTugasMs = System.currentTimeMillis() + JEDA_MS
            MinecraftBridgeRepository.updateProgress(
                task = activeCommandLabel,
                current = 0,
                total = totalPasangTarget.coerceAtLeast(1),
                message = "${emojiFor(activeCommandLabel)} destroy 0/$totalPasangTarget"
            )
        } else if (r != null && blokRumah.isNotEmpty()) {
            var di = Titik(posX, posZ)
            val berdiri = r.langkah.associate { it.blok to it.berdiri }
            for (blok in blokRumah.asReversed()) {
                val tujuan = berdiri.getValue(blok)
                if (tujuan != di) {
                    r.rute(di, tujuan).forEach { tugas.add(Tugas.Jalan(it)) }
                    di = tujuan
                }
                tugas.add(Tugas.Hancur(blok))
            }
            r.rute(di, r.keluar).forEach { tugas.add(Tugas.Jalan(it)) }
            jumlahPasang = 0
            totalPasangTarget = blokRumah.size
            activeCommandLabel = "destroy"
            waktuTugasMs = System.currentTimeMillis() + JEDA_MS
            MinecraftBridgeRepository.updateProgress(
                task = activeCommandLabel,
                current = 0,
                total = totalPasangTarget.coerceAtLeast(1),
                message = "${emojiFor(activeCommandLabel)} destroy 0/$totalPasangTarget"
            )
        }
    }

    private fun mulaiRumah() {
        if (tugas.isNotEmpty()) {
            MinecraftBridgeRepository.updateResponse("Info: masih mengerjakan rumah")
            return
        }
        val pemain = resolveFollowTarget()
        if (pemain == null) {
            statusMessage = "Belum melihat pemain"
            MinecraftBridgeRepository.updateResponse("Info: $statusMessage, gerakkan pemainmu sedikit")
            MinecraftBridgeRepository.addLog(statusMessage, isError = true)
            return
        }
        isFollowing = false
        isJumping = false
        // y pemain bisa setinggi mata (kaki + 1,62) atau setinggi kaki
        val pecahan = pemain.y - floor(pemain.y)
        val setinggiMata = pecahan > 0.5f && pecahan < 0.75f
        val kaki = if (setinggiMata) (pemain.y - 1.62f).roundToInt() else pemain.y.roundToInt()
        tambahMata = if (setinggiMata) 0f else 1.62f
        tanahY = pemain.y
        posY = tanahY
        baseGroundY = tanahY

        // bangun di belakang bot, menjauhi pemain; pintu menghadap pemain
        var ux = 0
        var uz = 0
        if (kotlin.math.abs(posX - pemain.x) > kotlin.math.abs(posZ - pemain.z)) {
            ux = if (posX > pemain.x) 1 else -1
        } else {
            uz = if (posZ > pemain.z) 1 else -1
        }
        val bx = floor(posX).toInt() + 4 * ux
        val bz = floor(posZ).toInt() + 4 * uz
        val r = Rumah(bx, kaki, bz, -ux, -uz)
        rumah = r

        var di = Titik(posX, posZ)
        for (langkah in r.langkah) {
            if (langkah.berdiri != di) {
                r.rute(di, langkah.berdiri).forEach { tugas.add(Tugas.Jalan(it)) }
                di = langkah.berdiri
            }
            tugas.add(Tugas.Pasang(langkah))
        }
        r.rute(di, r.keluar).forEach { tugas.add(Tugas.Jalan(it)) }

        jumlahPasang = 0
        totalPasangTarget = r.langkah.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "house"
        statusMessage = "Rumah dibangun dalam ${JEDA_MS / 1000} detik"
        MinecraftBridgeRepository.updateProgress(
            task = "house",
            current = 0,
            total = totalPasangTarget.coerceAtLeast(1),
            message = "${emojiFor("house")} house 0/$totalPasangTarget"
        )
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog(statusMessage)
    }

    private fun mulaiRumahModern() {
        if (tugas.isNotEmpty()) {
            MinecraftBridgeRepository.updateResponse("Info: masih mengerjakan tugas $activeCommandLabel")
            return
        }
        val pemain = resolveFollowTarget()
        if (pemain == null) {
            statusMessage = "Belum melihat pemain"
            MinecraftBridgeRepository.updateResponse("Info: $statusMessage, gerakkan pemainmu sedikit")
            MinecraftBridgeRepository.addLog(statusMessage, isError = true)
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

        // bangun di belakang bot, menjauhi pemain; pintu menghadap pemain (offset 5 blok untuk 7x7)
        var ux = 0
        var uz = 0
        if (abs(posX - pemain.x) > abs(posZ - pemain.z)) {
            ux = if (posX > pemain.x) 1 else -1
        } else {
            uz = if (posZ > pemain.z) 1 else -1
        }
        val bx = floor(posX).toInt() + 5 * ux
        val bz = floor(posZ).toInt() + 5 * uz
        val r = RumahModern(bx, kaki, bz, -ux, -uz)
        rumahModern = r

        var di = Titik(posX, posZ)
        for (langkah in r.langkah) {
            if (langkah.berdiri != di) {
                r.rute(di, langkah.berdiri).forEach { tugas.add(Tugas.Jalan(it)) }
                di = langkah.berdiri
            }
            tugas.add(Tugas.Pasang(langkah))
        }
        r.rute(di, r.keluar).forEach { tugas.add(Tugas.Jalan(it)) }

        jumlahPasang = 0
        totalPasangTarget = r.langkah.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "modern_house"
        statusMessage = "Membangun rumah modern 2 lantai..."
        MinecraftBridgeRepository.updateProgress(
            task = "modern_house",
            current = 0,
            total = totalPasangTarget.coerceAtLeast(1),
            message = "${emojiFor("modern_house")} modern_house 0/$totalPasangTarget"
        )
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog(statusMessage)
    }

    private fun mulaiCustom(bp: CustomBlueprint) {
        if (tugas.isNotEmpty()) {
            MinecraftBridgeRepository.addLog("Info: masih mengerjakan tugas lain ($activeCommandLabel)")
            MinecraftBridgeRepository.updateResponse("Info: masih mengerjakan tugas lain")
            return
        }
        isFollowing = false
        isJumping = false
        val refKaki = syncGroundAndEyeFromReference()
        val parsedOrigin = CustomBlueprintParser.parseOriginCoords(bp.origin)
        val bx: Int
        val kaki: Int
        val bz: Int
        if (parsedOrigin != null) {
            bx = parsedOrigin.first
            kaki = parsedOrigin.second
            bz = parsedOrigin.third
        } else {
            val (ax, az) = arahMenujuPemainAtauYaw()
            // Di belakang bot, menghadap pemain (pola mulaiRumah)
            val ux = -ax
            val uz = -az
            bx = floor(posX).toInt() + 4 * ux
            bz = floor(posZ).toInt() + 4 * uz
            kaki = refKaki
        }

        val daftarLangkah = bp.steps.map { step ->
            val blok = Blok(bx + step.dx, kaki + step.dy, bz + step.dz)
            val sandaran = Blok(blok.x, blok.y - 1, blok.z)
            val berdiri = Titik(blok.x + 2.0f, blok.z + 2.0f)
            Langkah(
                berdiri = berdiri,
                blok = blok,
                sandaran = sandaran,
                sisi = step.face,
                bahan = step.item
            )
        }

        var di = Titik(posX, posZ)
        for (l in daftarLangkah) {
            if (l.berdiri != di) {
                tugas.add(Tugas.Jalan(l.berdiri))
                di = l.berdiri
            }
            tugas.add(Tugas.Pasang(l))
        }

        jumlahPasang = 0
        totalPasangTarget = bp.steps.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "build_custom:${bp.name}"
        statusMessage = "Membangun custom ${bp.name} (${bp.steps.size} blok)"
        MinecraftBridgeRepository.updateProgress(
            task = "custom:${bp.name}",
            current = 0,
            total = bp.steps.size,
            message = "🏗️ ${bp.name} 0/${bp.steps.size}"
        )
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog("Custom build dimulai: ${bp.name} — ${bp.steps.size} blok, origin=${bp.origin}")
    }

    private fun arahMenujuPemainAtauYaw(): Pair<Int, Int> {
        val pemain = resolveFollowTarget()
        if (pemain != null) {
            return if (abs(pemain.x - posX) >= abs(pemain.z - posZ)) {
                (if (pemain.x >= posX) 1 else -1) to 0
            } else {
                0 to (if (pemain.z >= posZ) 1 else -1)
            }
        }
        val rad = yaw * (PI / 180.0)
        val fx = -sin(rad)
        val fz = cos(rad)
        return if (abs(fx) >= abs(fz)) {
            (if (fx >= 0) 1 else -1) to 0
        } else {
            0 to (if (fz >= 0) 1 else -1)
        }
    }

    private fun syncGroundAndEyeFromReference(): Int {
        val pemain = resolveFollowTarget()
        val refY = pemain?.y ?: posY
        val pecahan = refY - floor(refY)
        val setinggiMata = pecahan > 0.5f && pecahan < 0.75f
        val kaki = if (setinggiMata) (refY - 1.62f).roundToInt() else refY.roundToInt()
        tambahMata = if (setinggiMata) 0f else 1.62f
        tanahY = refY
        posY = tanahY
        baseGroundY = tanahY
        return kaki
    }

    private fun mulaiJembatan(panjang: Int, lebar: Int) {
        if (tugas.isNotEmpty()) {
            MinecraftBridgeRepository.updateResponse("Info: masih mengerjakan tugas $activeCommandLabel")
            return
        }
        isFollowing = false
        isJumping = false
        val kaki = syncGroundAndEyeFromReference()
        val (ax, az) = arahMenujuPemainAtauYaw()
        val bx = floor(posX).toInt() + ax * 2
        val bz = floor(posZ).toInt() + az * 2
        val jembatan = Jembatan(bx, kaki, bz, ax, az, panjang, lebar)

        var di = Titik(posX, posZ)
        for (l in jembatan.langkah) {
            if (l.berdiri != di) {
                jembatan.rute(di, l.berdiri).forEach { tugas.add(Tugas.Jalan(it)) }
                di = l.berdiri
            }
            tugas.add(Tugas.Pasang(l))
        }
        jembatan.rute(di, jembatan.keluar).forEach { tugas.add(Tugas.Jalan(it)) }

        jumlahPasang = 0
        totalPasangTarget = jembatan.langkah.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "bridge"
        statusMessage = "Membangun jembatan ${panjang}×${lebar}"
        MinecraftBridgeRepository.updateProgress(
            task = "bridge",
            current = 0,
            total = totalPasangTarget.coerceAtLeast(1),
            message = "${emojiFor("bridge")} bridge 0/$totalPasangTarget"
        )
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog(statusMessage)
    }

    private fun mulaiPetak(ukuran: Int) {
        if (tugas.isNotEmpty()) {
            MinecraftBridgeRepository.updateResponse("Info: masih mengerjakan tugas $activeCommandLabel")
            return
        }
        isFollowing = false
        isJumping = false
        val kaki = syncGroundAndEyeFromReference()
        val (ax, az) = arahMenujuPemainAtauYaw()
        val offset = (ukuran / 2) + 2
        val bx = floor(posX).toInt() + ax * offset
        val bz = floor(posZ).toInt() + az * offset
        val petak = Petak(bx, kaki, bz, ukuran)

        var di = Titik(posX, posZ)
        for (l in petak.langkah) {
            if (l.berdiri != di) {
                petak.rute(di, l.berdiri).forEach { tugas.add(Tugas.Jalan(it)) }
                di = l.berdiri
            }
            tugas.add(Tugas.Pasang(l))
        }
        petak.rute(di, petak.keluar).forEach { tugas.add(Tugas.Jalan(it)) }

        jumlahPasang = 0
        totalPasangTarget = petak.langkah.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "farm"
        statusMessage = "Membuat petak kebun ${ukuran}×${ukuran}"
        MinecraftBridgeRepository.updateProgress(
            task = "farm",
            current = 0,
            total = totalPasangTarget.coerceAtLeast(1),
            message = "${emojiFor("farm")} farm 0/$totalPasangTarget"
        )
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog(statusMessage)
    }

    private fun mulaiTambang(radius: Int) {
        if (tugas.isNotEmpty()) {
            MinecraftBridgeRepository.updateResponse("Info: masih mengerjakan tugas $activeCommandLabel")
            return
        }
        isFollowing = false
        isJumping = false
        val kaki = syncGroundAndEyeFromReference()
        val (ax, az) = arahMenujuPemainAtauYaw()
        val bx = floor(posX).toInt() + ax * (radius + 2)
        val bz = floor(posZ).toInt() + az * (radius + 2)
        val tambang = Tambang(bx, kaki, bz, radius)

        var di = Titik(posX, posZ)
        for (l in tambang.langkah) {
            if (l.berdiri != di) {
                tambang.rute(di, l.berdiri).forEach { tugas.add(Tugas.Jalan(it)) }
                di = l.berdiri
            }
            tugas.add(Tugas.Hancur(l.blok))
        }
        tambang.rute(di, tambang.keluar).forEach { tugas.add(Tugas.Jalan(it)) }

        jumlahPasang = 0
        totalPasangTarget = tambang.langkah.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "mine"
        statusMessage = "Menambang radius $radius"
        MinecraftBridgeRepository.updateProgress(
            task = "mine",
            current = 0,
            total = totalPasangTarget.coerceAtLeast(1),
            message = "${emojiFor("mine")} mine 0/$totalPasangTarget"
        )
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog(statusMessage)
    }

    private fun mulaiClear(radius: Int) {
        if (tugas.isNotEmpty()) {
            MinecraftBridgeRepository.updateResponse("Info: masih mengerjakan tugas $activeCommandLabel")
            return
        }
        isFollowing = false
        isJumping = false
        val kaki = syncGroundAndEyeFromReference()
        val (ax, az) = arahMenujuPemainAtauYaw()
        val bx = floor(posX).toInt() + ax * (radius + 2)
        val bz = floor(posZ).toInt() + az * (radius + 2)
        val area = ClearArea(bx, kaki, bz, radius)

        var di = Titik(posX, posZ)
        for (l in area.langkah) {
            if (l.berdiri != di) {
                area.rute(di, l.berdiri).forEach { tugas.add(Tugas.Jalan(it)) }
                di = l.berdiri
            }
            tugas.add(Tugas.Hancur(l.blok))
        }
        area.rute(di, area.keluar).forEach { tugas.add(Tugas.Jalan(it)) }

        jumlahPasang = 0
        totalPasangTarget = area.langkah.size
        waktuTugasMs = System.currentTimeMillis() + JEDA_MS
        activeCommandLabel = "clear"
        statusMessage = "Membersihkan area radius $radius"
        MinecraftBridgeRepository.updateProgress(
            task = "clear",
            current = 0,
            total = totalPasangTarget.coerceAtLeast(1),
            message = "${emojiFor("clear")} clear 0/$totalPasangTarget"
        )
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog(statusMessage)
    }

    private fun mulaiGoto(tx: Float, ty: Float, tz: Float) {
        if (tugas.isNotEmpty()) {
            MinecraftBridgeRepository.updateResponse("Info: masih mengerjakan tugas $activeCommandLabel")
            return
        }
        isFollowing = false
        isJumping = false
        tanahY = posY
        baseGroundY = posY
        val dari = Titik(posX, posZ, 0f)
        val waypoints = GotoRoute(tx, ty, tz).rute(dari, refGroundY = tanahY)
        waypoints.forEach { tugas.add(Tugas.Jalan(it)) }

        jumlahPasang = 0
        totalPasangTarget = waypoints.size
        waktuTugasMs = System.currentTimeMillis()
        activeCommandLabel = "goto"
        statusMessage = "Berjalan ke (${fmt(tx)}, ${fmt(ty)}, ${fmt(tz)})"
        MinecraftBridgeRepository.updateProgress(
            task = "goto",
            current = 0,
            total = totalPasangTarget.coerceAtLeast(1),
            message = "${emojiFor("goto")} goto 0/$totalPasangTarget"
        )
        MinecraftBridgeRepository.updateResponse("OK: $statusMessage")
        MinecraftBridgeRepository.addLog(statusMessage)
    }

    private fun batalkanTugas() {
        if (tugas.isEmpty()) return
        tugas.clear()
        posY = tanahY // kalau sedang terbang, turun dulu
        baseGroundY = tanahY
        MinecraftBridgeRepository.clearProgress()
        client.sendReliableOrdered(
            MinecraftPEPacket.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch)
        )
        MinecraftBridgeRepository.addLog("Pekerjaan $activeCommandLabel dihentikan")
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
                val finishedLabel = activeCommandLabel
                activeCommandLabel = "idle"
                totalPasangTarget = 0
                statusMessage = when {
                    finishedLabel == "modern_house" -> "Rumah modern selesai"
                    finishedLabel.startsWith("build_custom:") -> "Custom build ${finishedLabel.removePrefix("build_custom:")} selesai"
                    else -> "Pekerjaan $finishedLabel selesai"
                }
                MinecraftBridgeRepository.clearProgress()
                MinecraftBridgeRepository.addLog(statusMessage)
            }
        }
        client.sendReliableOrdered(
            MinecraftPEPacket.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch)
        )
    }

    private fun melangkah(ke: Titik, dt: Float) {
        val dx = ke.x - posX
        val dy = tanahY + ke.tinggi - posY
        val dz = ke.z - posZ
        val jarak = sqrt(dx * dx + dy * dy + dz * dz)
        val langkah = 3.5f * dt
        if (jarak <= langkah) {
            posX = ke.x
            posY = tanahY + ke.tinggi
            posZ = ke.z
            tugas.pollFirst()
            if (activeCommandLabel == "goto") {
                jumlahPasang++
                val total = totalPasangTarget.coerceAtLeast(1)
                MinecraftBridgeRepository.updateProgress(
                    task = "goto",
                    current = jumlahPasang.coerceAtMost(total),
                    total = total,
                    message = "${emojiFor("goto")} goto ${jumlahPasang.coerceAtMost(total)}/$total"
                )
            }
        } else {
            if (sqrt(dx * dx + dz * dz) > 0.1f) hadap(ke.x, posY + tambahMata, ke.z)
            posX += dx / jarak * langkah
            posY += dy / jarak * langkah
            posZ += dz / jarak * langkah
        }
    }

    private fun hadap(x: Float, y: Float, z: Float) {
        val dx = x - posX
        val dy = y - (posY + tambahMata)
        val dz = z - posZ
        yaw = ((atan2(-dx, dz) * (180.0 / PI)).toFloat()).mod(360f)
        pitch = -(atan2(dy, sqrt(dx * dx + dz * dz)) * (180.0 / PI)).toFloat()
    }

    private fun ayunKe(blok: Blok) {
        hadap(blok.x + 0.5f, blok.y + 0.5f, blok.z + 0.5f)
        client.sendReliableOrdered(
            MinecraftPEPacket.encodeMovePlayer(entityId, posX, posY, posZ, yaw, pitch)
        )
        client.sendReliableOrdered(MinecraftPEPacket.encodeSwingArm(entityId))
    }

    private fun pasang(l: Langkah) {
        if (l.blok.y !in 1..127) return
        ayunKe(l.blok)
        client.sendReliableOrdered(MinecraftPEPacket.encodeEquipment(entityId, l.bahan))
        client.sendReliableOrdered(
            MinecraftPEPacket.encodeUseItem(
                entityId = entityId,
                x = l.sandaran.x,
                y = l.sandaran.y,
                z = l.sandaran.z,
                face = l.sisi,
                blockOrItem = l.bahan
            )
        )
        placedBlocks.add(PlacedBlockCoord(l.blok.x, l.blok.y, l.blok.z, l.bahan))
        jumlahPasang++
        val total = totalPasangTarget.coerceAtLeast(1)
        val label = activeCommandLabel
        statusMessage = when {
            label == "bridge" -> "Membangun jembatan $jumlahPasang/$total"
            label == "farm" -> "Membuat petak kebun $jumlahPasang/$total"
            label == "house" -> "Membangun rumah $jumlahPasang/$total"
            label == "modern_house" -> "Membangun modern_house $jumlahPasang/$total"
            label.startsWith("build_custom:") -> "Membangun custom ${label.removePrefix("build_custom:")} $jumlahPasang/$total"
            else -> "$label $jumlahPasang/$total"
        }
        val progressMsg = if (label.startsWith("build_custom:")) {
            val bpName = label.removePrefix("build_custom:")
            "${emojiFor(label)} $bpName $jumlahPasang/$total"
        } else {
            "${emojiFor(label)} $label $jumlahPasang/$total"
        }
        MinecraftBridgeRepository.addLog(statusMessage)
        MinecraftBridgeRepository.updateProgress(
            task = if (label.startsWith("build_custom:")) "custom:${label.removePrefix("build_custom:")}" else label,
            current = jumlahPasang,
            total = total,
            message = progressMsg
        )
    }

    private fun hancurkan(blok: Blok) {
        ayunKe(blok)
        client.sendReliableOrdered(
            MinecraftPEPacket.encodeDestroyBlock(entityId, blok.x, blok.y, blok.z)
        )
        placedBlocks.removeAll { it.x == blok.x && it.y == blok.y && it.z == blok.z }
        jumlahPasang++
        val total = totalPasangTarget.coerceAtLeast(1)
        val label = activeCommandLabel
        statusMessage = when (label) {
            "mine" -> "Menambang $jumlahPasang/$total"
            "clear" -> "Membersihkan area $jumlahPasang/$total"
            "destroy" -> "Membongkar rumah $jumlahPasang/$total"
            else -> "$label $jumlahPasang/$total"
        }
        MinecraftBridgeRepository.addLog(statusMessage)
        MinecraftBridgeRepository.updateProgress(
            task = label,
            current = jumlahPasang,
            total = total,
            message = "${emojiFor(label)} $label $jumlahPasang/$total"
        )
    }

    private fun emojiFor(task: String): String {
        val lower = task.lowercase()
        if (lower.startsWith("build_custom") || lower.startsWith("custom:")) return "🏗️"
        return when (lower) {
            "bridge" -> "🌉"
            "farm" -> "🌾"
            "mine" -> "⛏️"
            "goto" -> "🚶"
            "clear" -> "🧹"
            "house" -> "🏠"
            "modern_house" -> "🏠"
            "tower" -> "🗼"
            "wall" -> "🧱"
            else -> "🔨"
        }
    }

    private fun placeCobblestone(x: Int, y: Int, z: Int): Boolean {
        val clampedY = y.coerceIn(1, 127)
        client.sendReliableOrdered(MinecraftPEPacket.encodeSwingArm(entityId))
        client.sendReliableOrdered(MinecraftPEPacket.encodeEquipment(entityId, BATU))
        // yang diklik adalah sisi atas (face 1) blok di bawahnya
        val sent = client.sendReliableOrdered(
            MinecraftPEPacket.encodeUseItem(
                entityId = entityId,
                x = x,
                y = clampedY - 1,
                z = z,
                face = 1,
                blockOrItem = BATU
            )
        )
        placedBlocks.add(PlacedBlockCoord(x, clampedY, z, BATU))
        return sent
    }

    private fun behindBlockOffset(): Pair<Int, Int> {
        val rad = yaw * (PI / 180.0)
        val forwardX = -sin(rad)
        val forwardZ = cos(rad)
        val bx = (-forwardX * 2.0).roundToInt()
        val bz = (-forwardZ * 2.0).roundToInt()
        return if (bx == 0 && bz == 0) 0 to -2 else bx to bz
    }

    private fun resolveFollowTarget(): TrackedPlayer? {
        val players = playersMap.values.toList()
        if (players.isEmpty()) return null
        if (followTargetName.isNotBlank()) {
            val match = players.firstOrNull {
                it.name.equals(followTargetName, ignoreCase = true) ||
                    it.name.contains(followTargetName, ignoreCase = true)
            }
            if (match != null) return match
        }
        return players.minByOrNull { distanceTo(it) }
    }

    private fun distanceTo(player: TrackedPlayer): Float {
        val dx = player.x - posX
        val dy = player.y - posY
        val dz = player.z - posZ
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    private fun buildCurrentState(): BotState {
        val players = playersMap.values.toList().sortedBy { it.name.lowercase() }
        val nearest = players.minByOrNull { distanceTo(it) }
        val nearestDist = nearest?.let { distanceTo(it) } ?: -1f
        return BotState(
            connected = running.get() && client.isConnected,
            loggedIn = loggedIn,
            host = host,
            port = port,
            botName = BOT_NAME,
            eid = entityId,
            x = posX,
            y = posY,
            z = posZ,
            yaw = yaw,
            pitch = pitch,
            players = players,
            nearestPlayer = nearest?.name ?: "-",
            nearestDistance = nearestDist,
            targetPlayer = followTargetName,
            placedBlocks = placedBlocks.toList(),
            activeCommand = activeCommandLabel,
            queueSize = antrean.size,
            pendingAckCount = client.pendingAckCount(),
            pingMs = lastPingRttMs,
            statusMessage = statusMessage
        )
    }

    private fun publishState() {
        MinecraftBridgeRepository.updateBotState(buildCurrentState())
    }

    private fun fmt(value: Float): String = String.format(java.util.Locale.US, "%.1f", value)
}

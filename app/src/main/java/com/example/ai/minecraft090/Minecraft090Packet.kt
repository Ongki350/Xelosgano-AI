package com.example.ai.minecraft090

import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Packet definitions, encoder helpers, and decoder for Minecraft PE 0.9.0 build 8 (protocol 16).
 */
sealed class Packet090(val id: Int) {
    data class Ping(val pingId: Long) : Packet090(Minecraft090Packet.ID_PING)
    data class Pong(val pingId: Long) : Packet090(Minecraft090Packet.ID_PONG)

    data class ConnectionAccepted(
        val clientAddress: String,
        val systemIndex: Int,
        val sendPingTime: Long,
        val sendPongTime: Long
    ) : Packet090(Minecraft090Packet.ID_CONNECTION_ACCEPTED)

    object NewIncomingConnection : Packet090(Minecraft090Packet.ID_NEW_INCOMING_CONNECTION)
    object Disconnect : Packet090(Minecraft090Packet.ID_DISCONNECT)

    data class LoginStatus(val status: Int) : Packet090(Minecraft090Packet.ID_LOGIN_STATUS) {
        val isOk: Boolean get() = status == 0
    }

    data class ChatMessage(val message: String) : Packet090(Minecraft090Packet.ID_CHAT_MESSAGE)

    data class StartGame(
        val seed: Int,
        val generator: Int,
        val gamemode: Int,
        val entityId: Int,
        val spawnX: Int,
        val spawnY: Int,
        val spawnZ: Int,
        val x: Float,
        val y: Float,
        val z: Float
    ) : Packet090(Minecraft090Packet.ID_START_GAME)

    data class SpawnPlayer(
        val entityId: Int,
        val username: String,
        val x: Float,
        val y: Float,
        val z: Float,
        val yaw: Byte,
        val pitch: Byte
    ) : Packet090(Minecraft090Packet.ID_SPAWN_PLAYER)

    data class RemovePlayer(val entityId: Int) : Packet090(Minecraft090Packet.ID_REMOVE_PLAYER)

    data class MoveEntity(
        val entityId: Int,
        val x: Float,
        val y: Float,
        val z: Float,
        val yaw: Byte,
        val pitch: Byte
    ) : Packet090(Minecraft090Packet.ID_MOVE_ENTITY)

    data class MovePlayer(
        val entityId: Int,
        val x: Float,
        val y: Float,
        val z: Float,
        val yaw: Float,
        val pitch: Float,
        val bodyYaw: Float
    ) : Packet090(Minecraft090Packet.ID_MOVE_PLAYER)
}

object Minecraft090Packet {
    const val PROTOKOL: Int = 16
    const val BATU: Int = 4
    const val PAPAN: Int = 5
    const val KACA: Int = 20
    const val OBOR: Int = 50
    const val PINTU: Int = 324
    const val SLOT: Int = 9
    const val TERBANG: Float = 4.2f
    const val R: Float = 3.5f

    // Daftar blok MCPE 0.9.0 build 8
    const val ID_STONE = 1
    const val ID_GRASS = 2
    const val ID_DIRT = 3
    const val ID_COBBLESTONE = 4
    const val ID_PLANKS = 5
    const val ID_SAND = 12
    const val ID_GRAVEL = 13
    const val ID_GOLD_ORE = 14
    const val ID_IRON_ORE = 15
    const val ID_COAL_ORE = 16
    const val ID_LOG = 17
    const val ID_LEAVES = 18
    const val ID_GLASS = 20
    const val ID_LAPIS_ORE = 21
    const val ID_SANDSTONE = 24
    const val ID_WOOL = 35
    const val ID_QUARTZ_SLAB = 44
    const val ID_BRICK = 45
    const val ID_OBSIDIAN = 49
    const val ID_TORCH = 50
    const val ID_DIAMOND_ORE = 56
    const val ID_REDSTONE_ORE = 73
    const val ID_BRICK_FENCE = 85
    const val ID_NETHERRACK = 87
    const val ID_SOUL_SAND = 88
    const val ID_GLOWSTONE = 89
    const val ID_STONE_BRICK = 98
    const val ID_EMERALD_ORE = 129
    const val ID_QUARTZ_ORE = 153
    const val ID_QUARTZ = 155
    const val ID_QUARTZ_STAIRS = 156
    const val ID_DOOR_WOOD = 324

    const val META_QUARTZ_DEFAULT = 0
    const val META_QUARTZ_CHISELED = 1
    const val META_QUARTZ_PILLAR = 2
    const val META_WOOL_WHITE = 0
    const val META_PLANKS_OAK = 0
    const val META_PLANKS_SPRUCE = 1
    const val META_PLANKS_BIRCH = 2
    const val META_PLANKS_JUNGLE = 3

    const val ID_PING: Int = 0x00
    const val ID_PONG: Int = 0x03
    const val ID_CONNECTION_ACCEPTED: Int = 0x10
    const val ID_NEW_INCOMING_CONNECTION: Int = 0x13
    const val ID_DISCONNECT: Int = 0x15
    const val ID_LOGIN: Int = 0x82
    const val ID_LOGIN_STATUS: Int = 0x83
    const val ID_READY: Int = 0x84
    const val ID_CHAT_MESSAGE: Int = 0x85
    const val ID_START_GAME: Int = 0x87
    const val ID_SPAWN_PLAYER: Int = 0x89
    const val ID_REMOVE_PLAYER: Int = 0x8a
    const val ID_MOVE_ENTITY: Int = 0x94
    const val ID_MOVE_PLAYER: Int = 0x95
    const val ID_DESTROY_BLOCK: Int = 0x97
    const val ID_USE_ITEM: Int = 0xa0
    const val ID_PLACE_BLOCK: Int = 0xa3
    const val ID_SWING_ARM: Int = 0xac

    fun parse(packetId: Int, payload: ByteArray): Packet090? {
        return try {
            val buf = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
            when (packetId and 0xFF) {
                ID_PING -> {
                    val pingId = if (buf.remaining() >= 8) buf.long else 0L
                    Packet090.Ping(pingId)
                }
                ID_PONG -> {
                    val pingId = if (buf.remaining() >= 8) buf.long else 0L
                    Packet090.Pong(pingId)
                }
                ID_CONNECTION_ACCEPTED -> {
                    var clientAddr = "0.0.0.0:0"
                    var sysIdx = 0
                    var pingTime = 0L
                    var pongTime = 0L
                    if (buf.remaining() >= 7) {
                        val addrVer = buf.get().toInt() and 0xFF
                        if (addrVer == 4) {
                            val b1 = (buf.get().toInt() xor 0xFF) and 0xFF
                            val b2 = (buf.get().toInt() xor 0xFF) and 0xFF
                            val b3 = (buf.get().toInt() xor 0xFF) and 0xFF
                            val b4 = (buf.get().toInt() xor 0xFF) and 0xFF
                            val p = buf.short.toInt() and 0xFFFF
                            clientAddr = "$b1.$b2.$b3.$b4:$p"
                        }
                    }
                    if (buf.remaining() >= 2) {
                        sysIdx = buf.short.toInt() and 0xFFFF
                    }
                    if (buf.remaining() >= 70 + 16) {
                        buf.position(buf.position() + 70)
                        pingTime = buf.long
                        pongTime = buf.long
                    } else if (buf.remaining() >= 16) {
                        pingTime = buf.long
                        pongTime = buf.long
                    }
                    Packet090.ConnectionAccepted(clientAddr, sysIdx, pingTime, pongTime)
                }
                ID_NEW_INCOMING_CONNECTION -> Packet090.NewIncomingConnection
                ID_DISCONNECT -> Packet090.Disconnect
                ID_LOGIN_STATUS -> {
                    val status = when {
                        buf.remaining() >= 4 -> buf.int
                        buf.remaining() >= 1 -> buf.get().toInt() and 0xFF
                        else -> -1
                    }
                    Packet090.LoginStatus(status)
                }
                ID_CHAT_MESSAGE -> {
                    val sumber = readRakString(buf)
                    val isi = readRakString(buf)
                    Packet090.ChatMessage(if (sumber.isBlank()) isi else "$sumber: $isi")
                }
                ID_START_GAME -> {
                    // 0.9.0: 40 bytes -> >iiiiiiifff (7 int + 3 float)
                    if (buf.remaining() < 40) return null
                    Packet090.StartGame(
                        seed = buf.int,
                        generator = buf.int,
                        gamemode = buf.int,
                        entityId = buf.int,
                        spawnX = buf.int,
                        spawnY = buf.int,
                        spawnZ = buf.int,
                        x = buf.float,
                        y = buf.float,
                        z = buf.float
                    )
                }
                ID_SPAWN_PLAYER -> {
                    if (buf.remaining() < 10) return null
                    buf.long // clientID
                    val name = readRakString(buf)
                    if (buf.remaining() < 16) return null
                    val eid = buf.int
                    val x = buf.float
                    val y = buf.float
                    val z = buf.float
                    val yaw = if (buf.hasRemaining()) buf.get() else 0
                    val pitch = if (buf.hasRemaining()) buf.get() else 0
                    Packet090.SpawnPlayer(eid, name, x, y, z, yaw, pitch)
                }
                ID_REMOVE_PLAYER -> {
                    if (buf.remaining() < 4) return null
                    Packet090.RemovePlayer(buf.int)
                }
                ID_MOVE_ENTITY -> {
                    if (buf.remaining() < 16) return null
                    val eid = buf.int
                    val x = buf.float
                    val y = buf.float
                    val z = buf.float
                    val yaw = if (buf.hasRemaining()) buf.get() else 0
                    val pitch = if (buf.hasRemaining()) buf.get() else 0
                    Packet090.MoveEntity(eid, x, y, z, yaw, pitch)
                }
                ID_MOVE_PLAYER -> {
                    // 0.9.0: >iffffff (eid, x, y, z, yaw, pitch, bodyYaw)
                    if (buf.remaining() < 16) return null
                    val eid = buf.int
                    val x = buf.float
                    val y = buf.float
                    val z = buf.float
                    val yaw = if (buf.remaining() >= 4) buf.float else 0f
                    val pitch = if (buf.remaining() >= 4) buf.float else 0f
                    val bodyYaw = if (buf.remaining() >= 4) buf.float else yaw
                    Packet090.MovePlayer(eid, x, y, z, yaw, pitch, bodyYaw)
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun parseFullPacket(raw: ByteArray): Packet090? {
        if (raw.isEmpty()) return null
        val id = raw[0].toInt() and 0xFF
        val payload = if (raw.size > 1) raw.copyOfRange(1, raw.size) else ByteArray(0)
        return parse(id, payload)
    }

    fun encodePing(pingId: Long = System.currentTimeMillis()): ByteArray =
        ByteBuffer.allocate(9).order(ByteOrder.BIG_ENDIAN)
            .put(ID_PING.toByte())
            .putLong(pingId)
            .array()

    fun encodePong(pingId: Long): ByteArray =
        ByteBuffer.allocate(9).order(ByteOrder.BIG_ENDIAN)
            .put(ID_PONG.toByte())
            .putLong(pingId)
            .array()

    fun encodeNewIncomingConnection(
        host: String,
        port: Int,
        sendPingTime: Long,
        sendPongTime: Long
    ): ByteArray {
        val out = ByteArrayOutputStream(96)
        out.write(ID_NEW_INCOMING_CONNECTION)
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
        val encoded = if (addr != null) encodeRakNetAddress090(addr, port) else byteArrayOf(4, 0, 0, 0, 0, 0, 0)
        out.write(encoded)
        val localPlaceholder = byteArrayOf(4, 0x80.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFE.toByte(), 0x00, 0x00)
        repeat(10) { out.write(localPlaceholder) }
        out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(sendPingTime).array())
        out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(sendPongTime).array())
        return out.toByteArray()
    }

    /**
     * Format Login 0.9.0: 0x82 + rakString(nama) + >iii(protokol, protokol, guid & 0x7fffffff) + >H(0)
     */
    fun encodeLogin(
        username: String = "SteveAI",
        protokol: Int = PROTOKOL,
        clientGuid: Long = 0L
    ): ByteArray {
        val out = ByteArrayOutputStream(64)
        out.write(ID_LOGIN)
        writeRakString(out, username)
        val shortGuid = (clientGuid and 0x7fffffffL).toInt()
        out.write(
            ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
                .putInt(protokol)
                .putInt(protokol)
                .putInt(shortGuid)
                .putShort(0)
                .array()
        )
        return out.toByteArray()
    }

    fun encodeReady(status: Int = 1): ByteArray = byteArrayOf(ID_READY.toByte(), status.toByte())

    fun encodeChatMessage(message: String): ByteArray {
        val out = ByteArrayOutputStream(message.length + 8)
        out.write(ID_CHAT_MESSAGE)
        writeRakString(out, message)
        return out.toByteArray()
    }

    /** 0x95 move player: >iffffff (eid, x, y, z, yaw, pitch, yaw). */
    fun encodeMovePlayer(
        entityId: Int,
        x: Float,
        y: Float,
        z: Float,
        yaw: Float,
        pitch: Float,
        bodyYaw: Float = yaw
    ): ByteArray =
        ByteBuffer.allocate(29).order(ByteOrder.BIG_ENDIAN)
            .put(ID_MOVE_PLAYER.toByte())
            .putInt(entityId)
            .putFloat(x)
            .putFloat(y)
            .putFloat(z)
            .putFloat(yaw)
            .putFloat(pitch)
            .putFloat(bodyYaw)
            .array()

    /** 0xa0 use item / equipment: >ihhb (eid, item, meta, slot). */
    fun encodeUseItem(
        entityId: Int,
        item: Int,
        meta: Int = 0,
        slot: Int = SLOT
    ): ByteArray =
        ByteBuffer.allocate(10).order(ByteOrder.BIG_ENDIAN)
            .put(ID_USE_ITEM.toByte())
            .putInt(entityId)
            .putShort(item.toShort())
            .putShort(meta.toShort())
            .put(slot.toByte())
            .array()

    /** 0xa3 place block: >iiiihHiffffff (x, y, z, sisi, item, meta, eid, hx, hy, hz, botX, botY, botZ). */
    fun encodePlaceBlock(
        x: Int,
        y: Int,
        z: Int,
        face: Int,
        item: Int,
        meta: Int = 0,
        entityId: Int,
        hitX: Float = 0.5f,
        hitY: Float = 0.5f,
        hitZ: Float = 0.5f,
        botX: Float = 0f,
        botY: Float = 0f,
        botZ: Float = 0f
    ): ByteArray =
        ByteBuffer.allocate(49).order(ByteOrder.BIG_ENDIAN)
            .put(ID_PLACE_BLOCK.toByte())
            .putInt(x)
            .putInt(y)
            .putInt(z)
            .putInt(face)
            .putShort(item.toShort())
            .putShort((meta and 0xFFFF).toShort())
            .putInt(entityId)
            .putFloat(hitX)
            .putFloat(hitY)
            .putFloat(hitZ)
            .putFloat(botX)
            .putFloat(botY)
            .putFloat(botZ)
            .array()

    /** 0x97 destroy block: >iiiB (eid, x, z, y). */
    fun encodeDestroyBlock(entityId: Int, x: Int, y: Int, z: Int): ByteArray =
        ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
            .put(ID_DESTROY_BLOCK.toByte())
            .putInt(entityId)
            .putInt(x)
            .putInt(z)
            .put(y.toByte())
            .array()

    /** 0xac swing arm: >bi (1, eid). */
    fun encodeSwingArm(entityId: Int, swing: Int = 1): ByteArray =
        ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
            .put(ID_SWING_ARM.toByte())
            .put(swing.toByte())
            .putInt(entityId)
            .array()

    fun encodeDisconnect(): ByteArray = byteArrayOf(ID_DISCONNECT.toByte())

    private fun readRakString(buf: ByteBuffer): String {
        if (buf.remaining() < 2) return ""
        val len = buf.short.toInt() and 0xFFFF
        if (len <= 0 || buf.remaining() < len) return ""
        val bytes = ByteArray(len)
        buf.get(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun writeRakString(out: ByteArrayOutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val len = bytes.size.coerceAtMost(0xFFFF)
        out.write((len ushr 8) and 0xFF)
        out.write(len and 0xFF)
        out.write(bytes, 0, len)
    }
}

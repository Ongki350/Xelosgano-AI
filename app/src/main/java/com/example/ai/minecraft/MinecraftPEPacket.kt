package com.example.ai.minecraft

import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Packet definitions, encoder helpers, and decoder for Minecraft PE 0.6.1 (RakNet protocol 9).
 */
sealed class Packet(val id: Int) {
    data class Ping(val pingId: Long) : Packet(MinecraftPEPacket.ID_PING)
    data class Pong(val pingId: Long) : Packet(MinecraftPEPacket.ID_PONG)

    data class ConnectionAccepted(
        val clientAddress: String,
        val systemIndex: Int,
        val sendPingTime: Long,
        val sendPongTime: Long
    ) : Packet(MinecraftPEPacket.ID_CONNECTION_ACCEPTED)

    object NewIncomingConnection : Packet(MinecraftPEPacket.ID_NEW_INCOMING_CONNECTION)
    object Disconnect : Packet(MinecraftPEPacket.ID_DISCONNECT)

    data class Login(
        val username: String,
        val protocol1: Int = 9,
        val protocol2: Int = 9
    ) : Packet(MinecraftPEPacket.ID_LOGIN)

    data class LoginStatus(val status: Int) : Packet(MinecraftPEPacket.ID_LOGIN_STATUS) {
        val isOk: Boolean get() = status == 0
    }

    data class ChatMessage(val message: String) : Packet(MinecraftPEPacket.ID_CHAT_MESSAGE)

    data class StartGame(
        val seed: Int,
        val generator: Int,
        val gamemode: Int,
        val entityId: Int,
        val x: Float,
        val y: Float,
        val z: Float
    ) : Packet(MinecraftPEPacket.ID_START_GAME)

    data class SpawnPlayer(
        val entityId: Int,
        val username: String,
        val x: Float,
        val y: Float,
        val z: Float,
        val yaw: Byte,
        val pitch: Byte
    ) : Packet(MinecraftPEPacket.ID_SPAWN_PLAYER)

    data class MoveEntity(
        val entityId: Int,
        val x: Float,
        val y: Float,
        val z: Float,
        val yaw: Byte,
        val pitch: Byte
    ) : Packet(MinecraftPEPacket.ID_MOVE_ENTITY)

    data class MovePlayer(
        val entityId: Int,
        val x: Float,
        val y: Float,
        val z: Float,
        val yaw: Float,
        val pitch: Float
    ) : Packet(MinecraftPEPacket.ID_MOVE_PLAYER)

    data class DestroyBlock(
        val entityId: Int,
        val x: Int,
        val y: Int,
        val z: Int
    ) : Packet(MinecraftPEPacket.ID_DESTROY_BLOCK)

    data class UseItem(
        val x: Int,
        val y: Int,
        val z: Int,
        val face: Int,
        val blockOrItem: Int,
        val meta: Int,
        val entityId: Int,
        val fx: Float,
        val fy: Float,
        val fz: Float
    ) : Packet(MinecraftPEPacket.ID_USE_ITEM)

    data class PlaceBlock(
        val entityId: Int,
        val x: Int,
        val y: Int,
        val z: Int,
        val block: Int,
        val meta: Int,
        val face: Int
    ) : Packet(MinecraftPEPacket.ID_PLACE_BLOCK)

    data class SwingArm(
        val entityId: Int,
        val swing: Int
    ) : Packet(MinecraftPEPacket.ID_SWING_ARM)
}

object MinecraftPEPacket {
    const val ID_PING: Int = 0x00
    const val ID_PONG: Int = 0x03
    const val ID_CONNECTION_ACCEPTED: Int = 0x10
    const val ID_NEW_INCOMING_CONNECTION: Int = 0x13
    const val ID_DISCONNECT: Int = 0x15
    const val ID_LOGIN: Int = 0x82
    const val ID_LOGIN_STATUS: Int = 0x83
    const val ID_CHAT_MESSAGE: Int = 0x85
    const val ID_START_GAME: Int = 0x87
    const val ID_SPAWN_PLAYER: Int = 0x89
    const val ID_MOVE_ENTITY: Int = 0x93
    const val ID_MOVE_PLAYER: Int = 0x94
    const val ID_DESTROY_BLOCK: Int = 0x96
    const val ID_READY: Int = 0x84
    const val ID_PLACE_BLOCK: Int = 0x95
    const val ID_EQUIPMENT: Int = 0x9f
    const val ID_USE_ITEM: Int = 0xa2
    const val ID_SWING_ARM: Int = 0xaa

    const val BLOCK_COBBLESTONE: Int = 4 // BATU = 4

    /**
     * Decode packet ID + payload bytes into a typed [Packet], or null if unsupported/truncated.
     */
    fun parse(packetId: Int, payload: ByteArray): Packet? {
        return try {
            val buf = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
            when (packetId and 0xFF) {
                ID_PING -> {
                    val pingId = if (buf.remaining() >= 8) buf.long else 0L
                    Packet.Ping(pingId)
                }
                ID_PONG -> {
                    val pingId = if (buf.remaining() >= 8) buf.long else 0L
                    Packet.Pong(pingId)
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
                    // Skip 10 internal RakNet addresses (7 bytes each) if present
                    if (buf.remaining() >= 70 + 16) {
                        buf.position(buf.position() + 70)
                        pingTime = buf.long
                        pongTime = buf.long
                    } else if (buf.remaining() >= 16) {
                        pingTime = buf.long
                        pongTime = buf.long
                    }
                    Packet.ConnectionAccepted(clientAddr, sysIdx, pingTime, pongTime)
                }
                ID_NEW_INCOMING_CONNECTION -> Packet.NewIncomingConnection
                ID_DISCONNECT -> Packet.Disconnect
                ID_LOGIN -> {
                    val username = readRakString(buf)
                    val p1 = if (buf.remaining() >= 4) buf.int else 9
                    val p2 = if (buf.remaining() >= 4) buf.int else p1
                    Packet.Login(username, p1, p2)
                }
                ID_LOGIN_STATUS -> {
                    val status = when {
                        buf.remaining() >= 4 -> buf.int
                        buf.remaining() >= 1 -> buf.get().toInt() and 0xFF
                        else -> -1
                    }
                    Packet.LoginStatus(status)
                }
                ID_CHAT_MESSAGE -> {
                    val msg = readRakString(buf)
                    Packet.ChatMessage(msg)
                }
                ID_START_GAME -> {
                    if (buf.remaining() < 28) return null
                    Packet.StartGame(
                        seed = buf.int,
                        generator = buf.int,
                        gamemode = buf.int,
                        entityId = buf.int,
                        x = buf.float,
                        y = buf.float,
                        z = buf.float
                    )
                }
                ID_SPAWN_PLAYER -> {
                    // steve_bot.py order: name (short len + UTF-8 bytes), eid (int), x, y, z (float), optional yaw/pitch (byte)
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
                    Packet.SpawnPlayer(eid, name, x, y, z, yaw, pitch)
                }
                ID_MOVE_ENTITY -> {
                    if (buf.remaining() < 16) return null
                    val eid = buf.int
                    val x = buf.float
                    val y = buf.float
                    val z = buf.float
                    val yaw = if (buf.hasRemaining()) buf.get() else 0
                    val pitch = if (buf.hasRemaining()) buf.get() else 0
                    Packet.MoveEntity(eid, x, y, z, yaw, pitch)
                }
                ID_MOVE_PLAYER -> {
                    // steve_bot.py: eid, x, y, z = struct.unpack(">ifff", p[:16])
                    if (buf.remaining() < 16) return null
                    Packet.MovePlayer(
                        entityId = buf.int,
                        x = buf.float,
                        y = buf.float,
                        z = buf.float,
                        yaw = if (buf.remaining() >= 4) buf.float else 0f,
                        pitch = if (buf.remaining() >= 4) buf.float else 0f
                    )
                }
                ID_DESTROY_BLOCK -> {
                    if (buf.remaining() < 13) return null
                    val eid = buf.int
                    val x = buf.int
                    val z = buf.int
                    Packet.DestroyBlock(eid, x, buf.get().toInt() and 0xFF, z)
                }
                ID_USE_ITEM -> {
                    if (buf.remaining() < 23) return null
                    val x = buf.int
                    val y = buf.int
                    val z = buf.int
                    val face = buf.int
                    val item = buf.short.toInt() and 0xFFFF
                    val meta = buf.get().toInt() and 0xFF
                    val eid = buf.int
                    val fx = if (buf.remaining() >= 4) buf.float else 0f
                    val fy = if (buf.remaining() >= 4) buf.float else 0f
                    val fz = if (buf.remaining() >= 4) buf.float else 0f
                    Packet.UseItem(x, y, z, face, item, meta, eid, fx, fy, fz)
                }
                ID_PLACE_BLOCK -> {
                    if (buf.remaining() < 16) return null
                    val eid = buf.int
                    val x = buf.int
                    val y = buf.get().toInt() and 0xFF
                    val z = buf.int
                    val block = buf.get().toInt() and 0xFF
                    val meta = buf.get().toInt() and 0xFF
                    val face = buf.get().toInt() and 0xFF
                    Packet.PlaceBlock(eid, x, y, z, block, meta, face)
                }
                ID_SWING_ARM -> {
                    if (buf.remaining() < 5) return null
                    val swing = buf.get().toInt() and 0xFF
                    Packet.SwingArm(entityId = buf.int, swing = swing)
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Convenience wrapper that extracts packetId from byte 0.
     */
    fun parseFullPacket(raw: ByteArray): Packet? {
        if (raw.isEmpty()) return null
        val id = raw[0].toInt() and 0xFF
        val payload = if (raw.size > 1) raw.copyOfRange(1, raw.size) else ByteArray(0)
        return parse(id, payload)
    }

    fun encodePing(pingId: Long = System.currentTimeMillis()): ByteArray {
        return ByteBuffer.allocate(9).order(ByteOrder.BIG_ENDIAN)
            .put(ID_PING.toByte())
            .putLong(pingId)
            .array()
    }

    fun encodePong(pingId: Long): ByteArray {
        return ByteBuffer.allocate(9).order(ByteOrder.BIG_ENDIAN)
            .put(ID_PONG.toByte())
            .putLong(pingId)
            .array()
    }

    fun encodeNewIncomingConnection(
        host: String,
        port: Int,
        sendPingTime: Long,
        sendPongTime: Long
    ): ByteArray {
        val out = ByteArrayOutputStream(96)
        out.write(ID_NEW_INCOMING_CONNECTION)
        val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
        val encoded = if (addr != null) encodeRakNetAddress(addr, port) else byteArrayOf(4, 0, 0, 0, 0, 0, 0)
        out.write(encoded)
        val localPlaceholder = byteArrayOf(4, 0x80.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFE.toByte(), 0x00, 0x00)
        repeat(10) {
            out.write(localPlaceholder)
        }
        out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(sendPingTime).array())
        out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(sendPongTime).array())
        return out.toByteArray()
    }

    fun encodeLogin(username: String = "SteveAI", protocol1: Int = 9, protocol2: Int = 9): ByteArray {
        val out = ByteArrayOutputStream(64)
        out.write(ID_LOGIN)
        writeRakString(out, username)
        out.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(protocol1).array())
        out.write(ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(protocol2).array())
        return out.toByteArray()
    }

    fun encodeChatMessage(message: String): ByteArray {
        val out = ByteArrayOutputStream(message.length + 8)
        out.write(ID_CHAT_MESSAGE)
        writeRakString(out, message)
        return out.toByteArray()
    }

    fun encodeMovePlayer(entityId: Int, x: Float, y: Float, z: Float, yaw: Float, pitch: Float): ByteArray {
        return ByteBuffer.allocate(25).order(ByteOrder.BIG_ENDIAN)
            .put(ID_MOVE_PLAYER.toByte())
            .putInt(entityId)
            .putFloat(x)
            .putFloat(y)
            .putFloat(z)
            .putFloat(yaw)
            .putFloat(pitch)
            .array()
    }

    fun encodeSwingArm(entityId: Int, swing: Int = 1): ByteArray {
        return ByteBuffer.allocate(6).order(ByteOrder.BIG_ENDIAN)
            .put(ID_SWING_ARM.toByte())
            .put(swing.toByte())
            .putInt(entityId)
            .array()
    }

    fun encodePlaceBlock(
        entityId: Int,
        x: Int,
        y: Int,
        z: Int,
        block: Int = BLOCK_COBBLESTONE,
        meta: Int = 0,
        face: Int = 1
    ): ByteArray {
        return ByteBuffer.allocate(17).order(ByteOrder.BIG_ENDIAN)
            .put(ID_PLACE_BLOCK.toByte())
            .putInt(entityId)
            .putInt(x)
            .put(y.toByte())
            .putInt(z)
            .put(block.toByte())
            .put(meta.toByte())
            .put(face.toByte())
            .array()
    }

    fun encodeUseItem(
        entityId: Int,
        x: Int,
        y: Int,
        z: Int,
        face: Int = 1,
        blockOrItem: Int = BLOCK_COBBLESTONE,
        meta: Int = 0,
        fx: Float = 0.5f,
        fy: Float = 0.5f,
        fz: Float = 0.5f
    ): ByteArray {
        return ByteBuffer.allocate(36).order(ByteOrder.BIG_ENDIAN)
            .put(ID_USE_ITEM.toByte())
            .putInt(x)
            .putInt(y)
            .putInt(z)
            .putInt(face)
            .putShort(blockOrItem.toShort())
            .put(meta.toByte())
            .putInt(entityId)
            .putFloat(fx)
            .putFloat(fy)
            .putFloat(fz)
            .array()
    }

    fun encodeDestroyBlock(entityId: Int, x: Int, y: Int, z: Int): ByteArray {
        return ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
            .put(ID_DESTROY_BLOCK.toByte())
            .putInt(entityId)
            .putInt(x)
            .putInt(z)
            .put(y.toByte())
            .array()
    }

    fun encodeReady(status: Int = 1): ByteArray = byteArrayOf(ID_READY.toByte(), status.toByte())

    fun encodeEquipment(entityId: Int, item: Int, meta: Int = 0): ByteArray {
        return ByteBuffer.allocate(9).order(ByteOrder.BIG_ENDIAN)
            .put(ID_EQUIPMENT.toByte())
            .putInt(entityId)
            .putShort(item.toShort())
            .putShort(meta.toShort())
            .array()
    }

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

package com.example.ai.minecraft120

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Item slot sederhana untuk inventori/equipment Minecraft PE 1.2.0.
 */
data class ItemSlot120(
    val id: Int = 0,
    val aux: Int = 0,
    val rawBytes: ByteArray = byteArrayOf(0)
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ItemSlot120) return false
        return id == other.id && aux == other.aux && rawBytes.contentEquals(other.rawBytes)
    }

    override fun hashCode(): Int {
        var result = id
        result = 31 * result + aux
        result = 31 * result + rawBytes.contentHashCode()
        return result
    }
}

/**
 * Pembaca biner sequential untuk paket Bedrock / MCPE 1.2.0 (protokol 137).
 */
class Baca(private val data: ByteArray, var pos: Int = 0) {
    val sisa: Int get() = (data.size - pos).coerceAtLeast(0)

    fun ambil(n: Int): ByteArray {
        if (n <= 0) return ByteArray(0)
        val safeN = n.coerceAtMost(sisa)
        val out = data.copyOfRange(pos, pos + safeN)
        pos += safeN
        return out
    }

    fun byte(): Int = if (sisa > 0) data[pos++].toInt() and 0xFF else 0

    fun bool(): Boolean = byte() != 0

    fun u16LE(): Int {
        if (sisa < 2) {
            pos = data.size
            return 0
        }
        val b0 = data[pos].toInt() and 0xFF
        val b1 = data[pos + 1].toInt() and 0xFF
        pos += 2
        return b0 or (b1 shl 8)
    }

    fun i32LE(): Int {
        if (sisa < 4) {
            pos = data.size
            return 0
        }
        val v = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.LITTLE_ENDIAN).int
        pos += 4
        return v
    }

    fun i64LE(): Long {
        if (sisa < 8) {
            pos = data.size
            return 0L
        }
        val v = ByteBuffer.wrap(data, pos, 8).order(ByteOrder.LITTLE_ENDIAN).long
        pos += 8
        return v
    }

    fun f(): Float {
        if (sisa < 4) {
            pos = data.size
            return 0f
        }
        val v = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.LITTLE_ENDIAN).float
        pos += 4
        return v
    }

    fun uv(): Int {
        var hasil = 0
        var geser = 0
        while (sisa > 0 && geser < 35) {
            val b = data[pos++].toInt() and 0xFF
            hasil = hasil or ((b and 0x7F) shl geser)
            if ((b and 0x80) == 0) break
            geser += 7
        }
        return hasil
    }

    fun uvLong(): Long {
        var hasil = 0L
        var geser = 0
        while (sisa > 0 && geser < 70) {
            val b = (data[pos++].toInt() and 0xFF).toLong()
            hasil = hasil or ((b and 0x7FL) shl geser)
            if ((b and 0x80L) == 0L) break
            geser += 7
        }
        return hasil
    }

    fun zz(): Int {
        val n = uv()
        return (n ushr 1) xor -(n and 1)
    }

    fun zzLong(): Long {
        val n = uvLong()
        return (n ushr 1) xor -(n and 1L)
    }

    fun teks(): String {
        val len = uv()
        if (len <= 0 || len > sisa) {
            if (len > sisa) pos = data.size
            return ""
        }
        return String(ambil(len), Charsets.UTF_8)
    }

    fun vec(): Triple<Float, Float, Float> = Triple(f(), f(), f())

    fun posBlok(): Triple<Int, Int, Int> = Triple(zz(), uv(), zz())

    fun barang(): ItemSlot120 {
        val start = pos
        val id = zz()
        if (id == 0) {
            return ItemSlot120(id = 0, aux = 0, rawBytes = data.copyOfRange(start, pos))
        }
        val aux = zz()
        val nbtLen = u16LE()
        if (nbtLen > 0 && nbtLen != 0xFFFF && nbtLen <= sisa) {
            ambil(nbtLen)
        }
        val canPlace = zz()
        if (canPlace in 1..64) {
            repeat(canPlace) { teks() }
        }
        val canDestroy = zz()
        if (canDestroy in 1..64) {
            repeat(canDestroy) { teks() }
        }
        return ItemSlot120(id = id, aux = aux, rawBytes = data.copyOfRange(start, pos))
    }
}

/**
 * Definisi packet ID, helper serialisasi, kompresi zlib, dan batching
 * untuk Minecraft PE 1.2.0 (protokol 137).
 */
object Minecraft120Packet {
    const val PROTOKOL = 137
    const val MTU = 1400
    const val MATA = 1.62f

    // Packet ID 1.2.0 (protokol 137)
    const val ID_LOGIN = 0x01
    const val ID_PLAY_STATUS = 0x02
    const val ID_SERVER_TO_CLIENT_HANDSHAKE = 0x03
    const val ID_CLIENT_TO_SERVER_HANDSHAKE = 0x04
    const val ID_DISCONNECT = 0x05
    const val ID_RESOURCE_PACKS_INFO = 0x06
    const val ID_RESOURCE_PACK_STACK = 0x07
    const val ID_RESOURCE_PACK_CLIENT_RESPONSE = 0x08
    const val ID_TEXT = 0x09
    const val ID_SET_TIME = 0x0A
    const val ID_START_GAME = 0x0B
    const val ID_ADD_PLAYER = 0x0C
    const val ID_ADD_ENTITY = 0x0D
    const val ID_REMOVE_ENTITY = 0x0E
    const val ID_ADD_ITEM_ENTITY = 0x0F
    const val ID_TAKE_ITEM_ENTITY = 0x11
    const val ID_MOVE_ENTITY = 0x12
    const val ID_MOVE_PLAYER = 0x13
    const val ID_UPDATE_BLOCK = 0x15
    const val ID_ENTITY_EVENT = 0x1B
    const val ID_MOB_EFFECT = 0x1D
    const val ID_INVENTORY_TRANSACTION = 0x1E
    const val ID_MOB_EQUIPMENT = 0x1F
    const val ID_PLAYER_ACTION = 0x24
    const val ID_PLAYER_STATUS = 0x2A
    const val ID_ANIMATE = 0x2C
    const val ID_SET_ENTITY_DATA = 0x2D
    const val ID_PLAYER_HOTBAR = 0x30
    const val ID_INVENTORY_CONTENT = 0x31
    const val ID_MOB_ARMOR_EQUIPMENT = 0x32
    const val ID_ADVENTURE_SETTINGS = 0x37
    const val ID_LEVEL_CHUNK = 0x3A
    const val ID_REQUEST_CHUNK_RADIUS = 0x45
    const val ID_COMMAND_REQUEST = 0x4D
    const val ID_COMMAND_OUTPUT = 0x4F
    const val ID_BATCH = 0xFE

    fun uv(value: Int): ByteArray {
        var v = value
        val out = ByteArrayOutputStream(5)
        while (true) {
            val b = v and 0x7F
            v = v ushr 7
            if (v != 0) {
                out.write(b or 0x80)
            } else {
                out.write(b)
                break
            }
        }
        return out.toByteArray()
    }

    fun uvLong(value: Long): ByteArray {
        var v = value
        val out = ByteArrayOutputStream(10)
        while (true) {
            val b = (v and 0x7FL).toInt()
            v = v ushr 7
            if (v != 0L) {
                out.write(b or 0x80)
            } else {
                out.write(b)
                break
            }
        }
        return out.toByteArray()
    }

    fun zz(value: Int): ByteArray = uv((value shl 1) xor (value shr 31))

    fun zzLong(value: Long): ByteArray = uvLong((value shl 1) xor (value shr 63))

    fun teks(s: String): ByteArray {
        val bytes = s.toByteArray(Charsets.UTF_8)
        return uv(bytes.size) + bytes
    }

    fun f(value: Float): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(value).array()

    fun vec(x: Float, y: Float, z: Float): ByteArray =
        ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(x).putFloat(y).putFloat(z).array()

    fun intBE(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(value).array()

    fun intLE(value: Int): ByteArray =
        ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()

    fun shortLE(value: Int): ByteArray =
        ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array()

    fun longLE(value: Long): ByteArray =
        ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array()

    fun uuidBytes(uuid: UUID): ByteArray {
        val buf = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
        buf.putLong(uuid.mostSignificantBits)
        buf.putLong(uuid.leastSignificantBits)
        return buf.array()
    }

    fun kompresZlib(data: ByteArray, level: Int = 7): ByteArray {
        val deflater = Deflater(level)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream(data.size.coerceAtLeast(32))
        val buf = ByteArray(4096)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            if (n > 0) out.write(buf, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }

    fun dekompresZlib(data: ByteArray): ByteArray {
        val inflater = Inflater()
        inflater.setInput(data)
        val out = ByteArrayOutputStream(data.size * 2)
        val buf = ByteArray(4096)
        return try {
            while (!inflater.finished() && !inflater.needsInput()) {
                val n = inflater.inflate(buf)
                if (n > 0) out.write(buf, 0, n) else break
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    /**
     * Bungkus satu atau lebih sub-paket ke payload batch (tanpa prefix 0xFE dan tanpa kompresi).
     * Tiap sub-paket: uv(len) + uv(pid) + 0x00 + 0x00 + payload.
     */
    fun bungkusBatch(packets: List<Pair<Int, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream(128)
        for ((pid, payload) in packets) {
            val sub = ByteArrayOutputStream(payload.size + 6)
            sub.write(uv(pid))
            sub.write(0x00) // sender subclient id
            sub.write(0x00) // target subclient id
            sub.write(payload)
            val subBytes = sub.toByteArray()
            out.write(uv(subBytes.size))
            out.write(subBytes)
        }
        return out.toByteArray()
    }

    /**
     * Urai isi batch yang sudah didekompresi menjadi daftar (packetId, payload).
     */
    fun uraiBatch(decompressed: ByteArray): List<Pair<Int, ByteArray>> {
        val hasil = mutableListOf<Pair<Int, ByteArray>>()
        val b = Baca(decompressed)
        while (b.sisa > 0) {
            val len = b.uv()
            if (len <= 0 || len > b.sisa) break
            val sub = b.ambil(len)
            val sb = Baca(sub)
            val pid = sb.uv()
            if (sb.sisa >= 2) {
                sb.byte() // sender subclient id
                sb.byte() // target subclient id
            }
            hasil.add(pid to sb.ambil(sb.sisa))
        }
        return hasil
    }

    fun encodeLogin(chainJson: String, clientJwt: String, protokol: Int = PROTOKOL): ByteArray {
        val chainBytes = chainJson.toByteArray(Charsets.UTF_8)
        val jwtBytes = clientJwt.toByteArray(Charsets.UTF_8)
        val body = ByteArrayOutputStream(chainBytes.size + jwtBytes.size + 16)
        body.write(intLE(chainBytes.size))
        body.write(chainBytes)
        body.write(intLE(jwtBytes.size))
        body.write(jwtBytes)
        val bodyBytes = body.toByteArray()

        val out = ByteArrayOutputStream(bodyBytes.size + 16)
        out.write(intBE(protokol))
        out.write(uv(bodyBytes.size))
        out.write(bodyBytes)
        return out.toByteArray()
    }

    fun encodeClientToServerHandshake(): ByteArray = ByteArray(0)

    fun encodeResourcePackClientResponse(status: Int = 4): ByteArray =
        byteArrayOf(status.toByte(), 0x00, 0x00)

    fun encodeRequestChunkRadius(radius: Int = 4): ByteArray = zz(radius)

    fun encodeText(nama: String, pesan: String): ByteArray {
        val out = ByteArrayOutputStream(nama.length + pesan.length + 16)
        out.write(1) // CHAT
        out.write(0) // needsTranslation = false
        out.write(teks(nama))
        out.write(teks(pesan))
        out.write(teks("")) // xuid
        return out.toByteArray()
    }

    fun encodeMovePlayer(
        eid: Long,
        x: Float,
        yWithEye: Float,
        z: Float,
        pitch: Float,
        yaw: Float,
        headYaw: Float = yaw,
        mode: Int = 0,
        onGround: Boolean = true,
        ridingEid: Long = 0L
    ): ByteArray {
        val out = ByteArrayOutputStream(48)
        out.write(uvLong(eid))
        out.write(vec(x, yWithEye, z))
        out.write(f(pitch))
        out.write(f(yaw))
        out.write(f(headYaw))
        out.write(mode and 0xFF)
        out.write(if (onGround) 1 else 0)
        out.write(uvLong(ridingEid))
        return out.toByteArray()
    }

    fun encodeAnimate(eid: Long, action: Int = 1): ByteArray {
        val out = ByteArrayOutputStream(16)
        out.write(zz(action))
        out.write(uvLong(eid))
        return out.toByteArray()
    }

    fun encodePlayerAction(
        eid: Long,
        action: Int,
        x: Int,
        y: Int,
        z: Int,
        face: Int = 1
    ): ByteArray {
        val out = ByteArrayOutputStream(32)
        out.write(uvLong(eid))
        out.write(zz(action))
        out.write(zz(x))
        out.write(uv(y.coerceAtLeast(0)))
        out.write(zz(z))
        out.write(zz(face))
        return out.toByteArray()
    }

    fun encodeMobEquipment(
        eid: Long,
        item: ItemSlot120,
        inventorySlot: Int,
        hotbarSlot: Int,
        windowId: Int = 0
    ): ByteArray {
        val out = ByteArrayOutputStream(item.rawBytes.size + 24)
        out.write(uvLong(eid))
        out.write(item.rawBytes)
        out.write(inventorySlot and 0xFF)
        out.write(hotbarSlot and 0xFF)
        out.write(windowId and 0xFF)
        return out.toByteArray()
    }

    /**
     * 0x1E InventoryTransaction — UseItem (actionType: 0=click block, 1=click air, 2=break block).
     */
    fun encodeUseItemTransaction(
        x: Int,
        y: Int,
        z: Int,
        face: Int,
        hotbarSlot: Int,
        item: ItemSlot120,
        playerX: Float,
        playerY: Float,
        playerZ: Float,
        actionType: Int = 2
    ): ByteArray {
        val out = ByteArrayOutputStream(item.rawBytes.size + 64)
        out.write(uv(2)) // TYPE_USE_ITEM
        out.write(uv(0)) // action count = 0
        out.write(uv(actionType))
        out.write(zz(x))
        out.write(uv(y.coerceAtLeast(0)))
        out.write(zz(z))
        out.write(zz(face))
        out.write(zz(hotbarSlot))
        out.write(item.rawBytes)
        out.write(vec(playerX, playerY, playerZ))
        out.write(vec(0.5f, 0.5f, 0.5f))
        return out.toByteArray()
    }

    /**
     * 0x1E InventoryTransaction — UseItemOnEntity (actionType: 1=attack).
     */
    fun encodeAttackEntityTransaction(
        targetEid: Long,
        hotbarSlot: Int,
        item: ItemSlot120,
        playerX: Float,
        playerY: Float,
        playerZ: Float
    ): ByteArray {
        val out = ByteArrayOutputStream(item.rawBytes.size + 48)
        out.write(uv(3)) // TYPE_USE_ITEM_ON_ENTITY
        out.write(uv(0)) // action count = 0
        out.write(uvLong(targetEid))
        out.write(uv(1)) // attack
        out.write(zz(hotbarSlot))
        out.write(item.rawBytes)
        out.write(vec(playerX, playerY, playerZ))
        out.write(vec(0f, 0f, 0f))
        return out.toByteArray()
    }

    /**
     * 0x1B EntityEvent — misalnya event 57 (EATING_ITEM) saat bot sedang makan.
     */
    fun encodeEntityEvent(eid: Long, event: Int, data: Int = 0): ByteArray {
        val out = ByteArrayOutputStream(16)
        out.write(uvLong(eid))
        out.write(event and 0xFF)
        out.write(zz(data))
        return out.toByteArray()
    }

    /**
     * 0x1E InventoryTransaction — ReleaseItem (actionType: 1=consume/eat).
     */
    fun encodeReleaseItemTransaction(
        hotbarSlot: Int,
        item: ItemSlot120,
        playerX: Float,
        playerY: Float,
        playerZ: Float,
        actionType: Int = 1
    ): ByteArray {
        val out = ByteArrayOutputStream(item.rawBytes.size + 40)
        out.write(uv(4)) // TYPE_RELEASE_ITEM
        out.write(uv(0)) // action count = 0
        out.write(uv(actionType))
        out.write(zz(hotbarSlot))
        out.write(item.rawBytes)
        out.write(vec(playerX, playerY, playerZ))
        return out.toByteArray()
    }

    /**
     * 0x4D CommandRequest — kirim perintah /fill, /time, /weather, /give, dll.
     */
    fun encodeCommandRequest(command: String, originUuid: UUID): ByteArray {
        val normalized = if (command.startsWith("/")) command else "/$command"
        val out = ByteArrayOutputStream(normalized.length + 48)
        out.write(teks(normalized))
        out.write(uv(0)) // CommandOriginData.type = PLAYER (0)
        out.write(teks("")) // uuid asal, berbentuk teks (boleh kosong)
        out.write(0) // internal = false
        return out.toByteArray()
    }
}

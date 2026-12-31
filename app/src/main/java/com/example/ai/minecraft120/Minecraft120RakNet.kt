package com.example.ai.minecraft120

import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/**
 * Klien RakNet UDP khusus Minecraft PE 1.2.0 (protokol 137):
 * - RakNet default v8 (dinamis lewat 0x19/0x1a)
 * - MTU 1400, fragmentasi payload > MTU - 60
 * - Receive buffer 2 MB (1 shl 21) untuk LevelChunk besar
 * - Per-channel ordered delivery (giliran/tertahan per channel)
 * - ACK/NACK & retry 1 detik
 */
class Minecraft120RakNet(
    private val socketTimeoutMs: Int = SOCKET_TIMEOUT_MS,
    private val retryIntervalMs: Long = RETRY_INTERVAL_MS,
    private val disconnectTimeoutMs: Long = DISCONNECT_TIMEOUT_MS,
    private val logger: ((String, Boolean) -> Unit)? = null
) {
    companion object {
        private const val TAG = "Minecraft120RakNet"
        const val DEFAULT_MTU: Int = Minecraft120Packet.MTU // 1400
        const val SOCKET_TIMEOUT_MS: Int = 100
        const val RETRY_INTERVAL_MS: Long = 1000L
        const val DISCONNECT_TIMEOUT_MS: Long = 60_000L
        const val DEFAULT_HANDSHAKE_TIMEOUT_MS: Long = 30_000L
        const val SOCKET_RECEIVE_BUFFER_BYTES: Int = 1 shl 21 // 2 MB

        const val ID_UNCONNECTED_PING: Byte = 0x01
        const val ID_UNCONNECTED_PONG: Byte = 0x1c
        const val ID_OPEN_CONNECTION_REQUEST_1: Byte = 0x05
        const val ID_OPEN_CONNECTION_REPLY_1: Byte = 0x06
        const val ID_OPEN_CONNECTION_REQUEST_2: Byte = 0x07
        const val ID_OPEN_CONNECTION_REPLY_2: Byte = 0x08
        const val ID_CONNECTION_REQUEST: Byte = 0x09
        const val ID_CONNECTION_REQUEST_ACCEPTED: Byte = 0x10
        const val ID_NEW_INCOMING_CONNECTION: Byte = 0x13
        const val ID_DISCONNECT_NOTIFICATION: Byte = 0x15
        const val ID_INCOMPATIBLE_PROTOCOL_19: Byte = 0x19
        const val ID_INCOMPATIBLE_PROTOCOL_1A: Byte = 0x1a

        const val FLAG_DATA_PACKET_RELIABLE_ORDERED: Byte = 0x84.toByte()
        const val FLAG_NACK: Byte = 0xa0.toByte()
        const val FLAG_ACK: Byte = 0xc0.toByte()

        private const val RELIABILITY_RELIABLE_ORDERED: Int = 0x60
        private const val SPLIT_FLAG: Int = 0x10

        val MAGIC: ByteArray = byteArrayOf(
            0x00, 0xff.toByte(), 0xff.toByte(), 0x00,
            0xfe.toByte(), 0xfe.toByte(), 0xfe.toByte(), 0xfe.toByte(),
            0xfd.toByte(), 0xfd.toByte(), 0xfd.toByte(), 0xfd.toByte(),
            0x12, 0x34, 0x56, 0x78
        )

        fun writeUInt24LE(out: ByteArrayOutputStream, value: Int) {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write((value ushr 16) and 0xFF)
        }

        fun readUInt24LE(data: ByteArray, offset: Int): Int =
            (data[offset].toInt() and 0xFF) or
                ((data[offset + 1].toInt() and 0xFF) shl 8) or
                ((data[offset + 2].toInt() and 0xFF) shl 16)

        fun encodeAddress(address: InetAddress, port: Int): ByteArray {
            val ipBytes = address.address
            val out = ByteArrayOutputStream(7)
            out.write(4)
            if (ipBytes.size == 4) {
                for (b in ipBytes) out.write((b.toInt() xor 0xFF) and 0xFF)
            } else {
                out.write(byteArrayOf(0x80.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFE.toByte()))
            }
            out.write((port ushr 8) and 0xFF)
            out.write(port and 0xFF)
            return out.toByteArray()
        }

        fun encodeNewIncomingConnection(
            host: String,
            port: Int,
            sendPingTime: Long,
            sendPongTime: Long
        ): ByteArray {
            val out = ByteArrayOutputStream(192)
            out.write(ID_NEW_INCOMING_CONNECTION.toInt())
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
            out.write(if (addr != null) encodeAddress(addr, port) else byteArrayOf(4, 0, 0, 0, 0, 0, 0))
            val localPlaceholder = byteArrayOf(4, 0x80.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFE.toByte(), 0x00, 0x00)
            repeat(20) { out.write(localPlaceholder) } // RakNet v8 uses up to 20 system addresses
            out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(sendPingTime).array())
            out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(sendPongTime).array())
            return out.toByteArray()
        }

        fun parseConnectionAcceptedPing(payload: ByteArray): Pair<Long, Long> {
            return if (payload.size >= 17) {
                val buf = ByteBuffer.wrap(payload, payload.size - 16, 16).order(ByteOrder.BIG_ENDIAN)
                buf.long to buf.long
            } else {
                0L to System.currentTimeMillis()
            }
        }
    }

    data class PendingDatagram(
        val sequenceNumber: Int,
        val payload: ByteArray,
        var sentAtMs: Long,
        var retryCount: Int = 0
    )

    private class FragmentBucket(
        val splitCount: Int,
        val createdAtMs: Long = System.currentTimeMillis()
    ) {
        val parts = ConcurrentHashMap<Int, ByteArray>()

        fun putAndReassemble(index: Int, data: ByteArray): ByteArray? {
            parts[index] = data
            if (parts.size < splitCount) return null
            val out = ByteArrayOutputStream()
            for (i in 0 until splitCount) {
                val chunk = parts[i] ?: return null
                out.write(chunk)
            }
            return out.toByteArray()
        }
    }

    private var socket: DatagramSocket? = null
    private var serverAddress: InetAddress? = null
    private var serverPort: Int = 19132

    @Volatile
    var raknetVersion: Byte = 8

    @Volatile
    var mtuSize: Int = DEFAULT_MTU
        private set

    @Volatile
    var serverGuid: Long = 0L
        private set

    val clientGuid: Long = Random.nextLong()

    @Volatile
    var isConnected: Boolean = false
        private set

    @Volatile
    var lastReceiveTimeMs: Long = 0L
        private set

    private val seqCounter = AtomicInteger(0)
    private val msgIndexCounter = AtomicInteger(0)
    private val splitIdCounter = AtomicInteger(0)
    private val handshakeCancelled = AtomicBoolean(false)

    // Per-channel ordering (giliran/tertahan per channel)
    private val sendOrderByChannel = ConcurrentHashMap<Int, AtomicInteger>()
    private val recvNextOrderByChannel = HashMap<Int, Int>()
    private val recvHoldBackByChannel = HashMap<Int, MutableMap<Int, ByteArray>>()

    val belumAck = ConcurrentHashMap<Int, PendingDatagram>()
    private val sudah = HashSet<Int>()
    private val pecahan = ConcurrentHashMap<Int, FragmentBucket>()

    fun testConnection(host: String, port: Int, timeoutMs: Int = 2500): Pair<Boolean, String> {
        var probeSocket: DatagramSocket? = null
        return try {
            val address = InetAddress.getByName(host.trim())
            probeSocket = DatagramSocket().apply {
                receiveBufferSize = SOCKET_RECEIVE_BUFFER_BYTES
                soTimeout = socketTimeoutMs
                connect(InetSocketAddress(address, port))
            }
            val startMs = System.currentTimeMillis()
            val pingPayload = ByteArrayOutputStream().apply {
                write(ID_UNCONNECTED_PING.toInt())
                write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(startMs).array())
                write(MAGIC)
                write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(clientGuid).array())
            }.toByteArray()
            probeSocket.send(DatagramPacket(pingPayload, pingPayload.size))

            var req1 = buildOpenConnectionRequest1(DEFAULT_MTU, raknetVersion)
            probeSocket.send(DatagramPacket(req1, req1.size))

            val buffer = ByteArray(2048)
            val deadline = startMs + timeoutMs
            var retries = 0
            while (System.currentTimeMillis() < deadline) {
                try {
                    val dp = DatagramPacket(buffer, buffer.size)
                    probeSocket.receive(dp)
                    if (dp.length <= 0) continue
                    val raw = buffer.copyOf(dp.length)
                    val rtt = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    when (raw[0]) {
                        ID_INCOMPATIBLE_PROTOCOL_19, ID_INCOMPATIBLE_PROTOCOL_1A -> {
                            if (raw.size >= 2 && retries < 3) {
                                raknetVersion = raw[1]
                                retries++
                                req1 = buildOpenConnectionRequest1(DEFAULT_MTU, raknetVersion)
                                probeSocket.send(DatagramPacket(req1, req1.size))
                            }
                        }
                        ID_UNCONNECTED_PONG -> {
                            val motd = parsePongMotd(raw, raw.size)
                            val detail = if (motd.isNotBlank()) " — $motd" else ""
                            return true to "Pong 1.2.0 diterima dari $host:$port (${rtt}ms)$detail"
                        }
                        ID_OPEN_CONNECTION_REPLY_1 -> {
                            val negotiatedMtu = if (raw.size >= 28) {
                                ByteBuffer.wrap(raw, 26, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
                            } else {
                                DEFAULT_MTU
                            }
                            return true to "RakNet v${raknetVersion.toInt() and 0xFF} Reply 1 diterima (${rtt}ms, MTU $negotiatedMtu)"
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // Continue polling
                }
            }
            false to "Timeout: Tidak ada respon UDP RakNet 1.2.0 dari $host:$port"
        } catch (t: Throwable) {
            false to "Gagal Test Connection 1.2.0: ${t.message ?: t.javaClass.simpleName}"
        } finally {
            runCatching { probeSocket?.close() }
        }
    }

    fun connectAndHandshake(
        host: String,
        port: Int,
        handshakeTimeoutMs: Long = DEFAULT_HANDSHAKE_TIMEOUT_MS
    ): Pair<Boolean, String> {
        close()
        handshakeCancelled.set(false)
        return try {
            val address = InetAddress.getByName(host.trim())
            serverAddress = address
            serverPort = port
            mtuSize = DEFAULT_MTU
            seqCounter.set(0)
            msgIndexCounter.set(0)
            splitIdCounter.set(0)
            sendOrderByChannel.clear()
            synchronized(recvNextOrderByChannel) {
                recvNextOrderByChannel.clear()
                recvHoldBackByChannel.clear()
            }
            belumAck.clear()
            pecahan.clear()
            sudah.clear()

            val sock = DatagramSocket().apply {
                receiveBufferSize = SOCKET_RECEIVE_BUFFER_BYTES
                soTimeout = socketTimeoutMs
                connect(InetSocketAddress(address, port))
            }
            socket = sock
            lastReceiveTimeMs = System.currentTimeMillis()
            logUi("Minecraft 1.2.0: handshake RakNet v${raknetVersion.toInt() and 0xFF}...")

            // Stage 1: Open Connection Request 1 (0x05) dengan negosiasi versi dinamis (0x19/0x1a)
            var reply1: ByteArray? = null
            var versionRetries = 0
            while (!handshakeCancelled.get() && versionRetries <= 3) {
                val req1 = buildOpenConnectionRequest1(DEFAULT_MTU, raknetVersion)
                val resp = sendAndWaitMinta1(req1, handshakeTimeoutMs) ?: break
                if (resp[0] == ID_OPEN_CONNECTION_REPLY_1) {
                    reply1 = resp
                    break
                }
                if ((resp[0] == ID_INCOMPATIBLE_PROTOCOL_19 || resp[0] == ID_INCOMPATIBLE_PROTOCOL_1A) && resp.size >= 2) {
                    raknetVersion = resp[1]
                    versionRetries++
                    logUi("Minecraft 1.2.0: server minta RakNet v${raknetVersion.toInt() and 0xFF} (retry #$versionRetries)")
                } else {
                    break
                }
            }

            if (reply1 == null) {
                return false to if (handshakeCancelled.get()) {
                    "Handshake 1.2.0 dibatalkan"
                } else {
                    "Handshake 1.2.0 gagal: tidak menerima Open Connection Reply 1 (0x06) dari $host:$port"
                }
            }

            if (reply1.size >= 25) {
                serverGuid = ByteBuffer.wrap(reply1, 17, 8).order(ByteOrder.BIG_ENDIAN).long
            }
            if (reply1.size >= 28) {
                val reportedMtu = ByteBuffer.wrap(reply1, 26, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
                mtuSize = reportedMtu.coerceIn(576, 1492)
            }

            // Stage 2: Open Connection Request 2 (0x07) -> Reply 2 (0x08)
            val req2 = buildOpenConnectionRequest2(address, port, mtuSize)
            val reply2 = sendAndWaitRaw(
                packet = req2,
                expectedId = ID_OPEN_CONNECTION_REPLY_2,
                timeoutMs = (handshakeTimeoutMs / 2).coerceAtLeast(8_000L)
            ) ?: return false to if (handshakeCancelled.get()) {
                "Handshake 1.2.0 dibatalkan"
            } else {
                "Handshake 1.2.0 gagal: tidak menerima Open Connection Reply 2 (0x08)"
            }

            if (reply2.size >= 25 && serverGuid == 0L) {
                serverGuid = ByteBuffer.wrap(reply2, 17, 8).order(ByteOrder.BIG_ENDIAN).long
            }

            // Stage 3: Connection Request (0x09)
            val connReq = ByteArrayOutputStream().apply {
                write(ID_CONNECTION_REQUEST.toInt())
                write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(clientGuid).array())
                write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(System.currentTimeMillis()).array())
                write(0)
            }.toByteArray()
            sendReliableOrdered(connReq, orderChannel = 0)

            isConnected = true
            lastReceiveTimeMs = System.currentTimeMillis()
            true to "Handshake RakNet v${raknetVersion.toInt() and 0xFF} selesai (MTU $mtuSize)"
        } catch (t: Throwable) {
            close()
            false to "Koneksi RakNet 1.2.0 gagal: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    @Synchronized
    fun sendReliableOrdered(payload: ByteArray, orderChannel: Int = 0): Boolean {
        val sock = socket ?: return false
        val maxFramePayload = (mtuSize - 60).coerceAtLeast(256)
        val orderCounter = sendOrderByChannel.getOrPut(orderChannel) { AtomicInteger(0) }

        return try {
            if (payload.size <= maxFramePayload) {
                val seq = seqCounter.getAndIncrement() and 0xFFFFFF
                val msgIdx = msgIndexCounter.getAndIncrement() and 0xFFFFFF
                val orderIdx = orderCounter.getAndIncrement() and 0xFFFFFF
                val datagram = buildReliableDatagram(
                    seq = seq,
                    msgIdx = msgIdx,
                    orderIdx = orderIdx,
                    orderChannel = orderChannel,
                    payload = payload,
                    isSplit = false,
                    splitCount = 0,
                    splitId = 0,
                    splitIndex = 0
                )
                sendAndTrack(sock, seq, datagram)
            } else {
                val splitId = splitIdCounter.getAndIncrement() and 0xFFFF
                val totalParts = (payload.size + maxFramePayload - 1) / maxFramePayload
                val orderIdx = orderCounter.getAndIncrement() and 0xFFFFFF
                for (partIdx in 0 until totalParts) {
                    val from = partIdx * maxFramePayload
                    val to = minOf(from + maxFramePayload, payload.size)
                    val chunk = payload.copyOfRange(from, to)
                    val seq = seqCounter.getAndIncrement() and 0xFFFFFF
                    val msgIdx = msgIndexCounter.getAndIncrement() and 0xFFFFFF
                    val datagram = buildReliableDatagram(
                        seq = seq,
                        msgIdx = msgIdx,
                        orderIdx = orderIdx,
                        orderChannel = orderChannel,
                        payload = chunk,
                        isSplit = true,
                        splitCount = totalParts,
                        splitId = splitId,
                        splitIndex = partIdx
                    )
                    sendAndTrack(sock, seq, datagram)
                }
            }
            true
        } catch (_: IOException) {
            false
        }
    }

    fun receivePayloads(): List<ByteArray> {
        val sock = socket ?: return emptyList()
        val buf = ByteArray(2048)
        val dp = DatagramPacket(buf, buf.size)
        return try {
            sock.receive(dp)
            if (dp.length <= 0) return emptyList()
            lastReceiveTimeMs = System.currentTimeMillis()
            processIncomingDatagram(buf.copyOf(dp.length))
        } catch (_: SocketTimeoutException) {
            emptyList()
        } catch (_: IOException) {
            emptyList()
        }
    }

    fun retryUnacked() {
        val sock = socket ?: return
        val now = System.currentTimeMillis()
        val iter = belumAck.entries.iterator()
        while (iter.hasNext()) {
            val (_, pending) = iter.next()
            if (now - pending.sentAtMs >= retryIntervalMs) {
                if (pending.retryCount >= 12) {
                    iter.remove()
                    continue
                }
                runCatching {
                    sendRawDatagram(sock, pending.payload)
                    pending.sentAtMs = now
                    pending.retryCount++
                }
            }
        }
    }

    fun hasTimedOut(): Boolean {
        if (!isConnected) return false
        return System.currentTimeMillis() - lastReceiveTimeMs > disconnectTimeoutMs
    }

    fun pendingAckCount(): Int = belumAck.size

    fun close() {
        handshakeCancelled.set(true)
        if (isConnected) {
            runCatching { sendReliableOrdered(byteArrayOf(ID_DISCONNECT_NOTIFICATION)) }
        }
        isConnected = false
        belumAck.clear()
        pecahan.clear()
        synchronized(recvNextOrderByChannel) {
            recvNextOrderByChannel.clear()
            recvHoldBackByChannel.clear()
        }
        runCatching { socket?.close() }
        socket = null
        serverAddress = null
    }

    private fun processIncomingDatagram(raw: ByteArray): List<ByteArray> {
        if (raw.isEmpty()) return emptyList()
        val header = raw[0]

        if (header == FLAG_ACK) {
            parseAckOrNackSeqs(raw).forEach { belumAck.remove(it) }
            return emptyList()
        }

        if (header == FLAG_NACK) {
            val sock = socket
            if (sock != null) {
                parseAckOrNackSeqs(raw).forEach { seq ->
                    belumAck[seq]?.let { pending ->
                        runCatching {
                            sendRawDatagram(sock, pending.payload)
                            pending.sentAtMs = System.currentTimeMillis()
                            pending.retryCount++
                        }
                    }
                }
            }
            return emptyList()
        }

        if ((header.toInt() and 0x80) == 0) {
            return listOf(raw)
        }

        if (raw.size < 4) return emptyList()
        val seq = readUInt24LE(raw, 1)
        sendAck(seq)

        val results = mutableListOf<ByteArray>()
        var offset = 4
        while (offset + 3 <= raw.size) {
            val flags = raw[offset].toInt() and 0xFF
            offset += 1
            val reliability = (flags ushr 5) and 0x07
            val hasSplit = (flags and SPLIT_FLAG) != 0

            val lengthBits = ((raw[offset].toInt() and 0xFF) shl 8) or (raw[offset + 1].toInt() and 0xFF)
            offset += 2
            val lengthBytes = (lengthBits + 7) / 8

            var messageIndex = -1
            if (reliability in setOf(2, 3, 4, 6, 7)) {
                if (offset + 3 > raw.size) break
                messageIndex = readUInt24LE(raw, offset)
                offset += 3
            }
            if (reliability in setOf(1, 4)) {
                if (offset + 3 > raw.size) break
                offset += 3
            }
            var orderIndex = -1
            var orderChannel = -1
            if (reliability in setOf(1, 3, 4, 7)) {
                if (offset + 4 > raw.size) break
                orderIndex = readUInt24LE(raw, offset)
                orderChannel = raw[offset + 3].toInt() and 0xFF
                offset += 4
            }

            var splitCount = 0
            var splitId = 0
            var splitIndex = 0
            if (hasSplit) {
                if (offset + 10 > raw.size) break
                val splitBuf = ByteBuffer.wrap(raw, offset, 10).order(ByteOrder.BIG_ENDIAN)
                splitCount = splitBuf.int
                splitId = splitBuf.short.toInt() and 0xFFFF
                splitIndex = splitBuf.int
                offset += 10
            }

            if (lengthBytes <= 0 || offset + lengthBytes > raw.size) break
            val payload = raw.copyOfRange(offset, offset + lengthBytes)
            offset += lengthBytes

            if (messageIndex >= 0 && !sudah.add(messageIndex)) continue
            if (sudah.size > 8000) sudah.clear()

            val complete = if (hasSplit && splitCount > 1) {
                val bucket = pecahan.getOrPut(splitId) { FragmentBucket(splitCount) }
                val reassembled = bucket.putAndReassemble(splitIndex, payload)
                if (reassembled != null) {
                    pecahan.remove(splitId)
                    reassembled
                } else {
                    null
                }
            } else {
                payload
            }

            if (complete != null) {
                if ((reliability == 3 || reliability == 7) && orderIndex >= 0 && orderChannel >= 0) {
                    deliverOrdered(orderChannel, orderIndex, complete, results)
                } else {
                    results.add(complete)
                }
            }
        }
        cleanupStaleFragments()
        return results
    }

    private fun deliverOrdered(channel: Int, orderIdx: Int, payload: ByteArray, out: MutableList<ByteArray>) {
        synchronized(recvNextOrderByChannel) {
            val expected = recvNextOrderByChannel[channel] ?: 0
            when {
                orderIdx == expected -> {
                    out.add(payload)
                    var next = (expected + 1) and 0xFFFFFF
                    val holdBack = recvHoldBackByChannel[channel]
                    if (holdBack != null) {
                        while (true) {
                            val buffered = holdBack.remove(next) ?: break
                            out.add(buffered)
                            next = (next + 1) and 0xFFFFFF
                        }
                    }
                    recvNextOrderByChannel[channel] = next
                }
                orderIdx > expected -> {
                    val holdBack = recvHoldBackByChannel.getOrPut(channel) { HashMap() }
                    if (holdBack.size < 256) {
                        holdBack[orderIdx] = payload
                    } else {
                        // Hindari kebocoran memori jika ada gap paket lama
                        out.add(payload)
                        recvNextOrderByChannel[channel] = (orderIdx + 1) and 0xFFFFFF
                    }
                }
                else -> Unit // duplikat lama
            }
        }
    }

    private fun cleanupStaleFragments() {
        val now = System.currentTimeMillis()
        val iter = pecahan.entries.iterator()
        while (iter.hasNext()) {
            val (_, bucket) = iter.next()
            if (now - bucket.createdAtMs > 15_000L) iter.remove()
        }
    }

    private fun buildReliableDatagram(
        seq: Int,
        msgIdx: Int,
        orderIdx: Int,
        orderChannel: Int,
        payload: ByteArray,
        isSplit: Boolean,
        splitCount: Int,
        splitId: Int,
        splitIndex: Int
    ): ByteArray {
        val out = ByteArrayOutputStream(payload.size + 32)
        out.write(FLAG_DATA_PACKET_RELIABLE_ORDERED.toInt())
        writeUInt24LE(out, seq)

        val encFlags = if (isSplit) (RELIABILITY_RELIABLE_ORDERED or SPLIT_FLAG) else RELIABILITY_RELIABLE_ORDERED
        out.write(encFlags)

        val bitLength = payload.size * 8
        out.write((bitLength ushr 8) and 0xFF)
        out.write(bitLength and 0xFF)

        writeUInt24LE(out, msgIdx)
        writeUInt24LE(out, orderIdx)
        out.write(orderChannel and 0xFF)

        if (isSplit) {
            out.write(
                ByteBuffer.allocate(10).order(ByteOrder.BIG_ENDIAN)
                    .putInt(splitCount)
                    .putShort(splitId.toShort())
                    .putInt(splitIndex)
                    .array()
            )
        }
        out.write(payload)
        return out.toByteArray()
    }

    private fun sendAndTrack(sock: DatagramSocket, seq: Int, datagram: ByteArray) {
        belumAck[seq] = PendingDatagram(
            sequenceNumber = seq,
            payload = datagram,
            sentAtMs = System.currentTimeMillis()
        )
        sendRawDatagram(sock, datagram)
    }

    private fun sendAck(seq: Int) {
        val sock = socket ?: return
        val out = ByteArrayOutputStream(7)
        out.write(FLAG_ACK.toInt())
        out.write(0x00)
        out.write(0x01)
        out.write(0x01)
        writeUInt24LE(out, seq)
        runCatching { sendRawDatagram(sock, out.toByteArray()) }
    }

    private fun sendRawDatagram(sock: DatagramSocket, data: ByteArray) {
        val addr = serverAddress
        val dp = if (sock.isConnected) {
            DatagramPacket(data, data.size)
        } else if (addr != null) {
            DatagramPacket(data, data.size, addr, serverPort)
        } else {
            throw IOException("Server address belum diset")
        }
        sock.send(dp)
    }

    private fun parseAckOrNackSeqs(raw: ByteArray): List<Int> {
        if (raw.size < 4) return emptyList()
        val count = ((raw[1].toInt() and 0xFF) shl 8) or (raw[2].toInt() and 0xFF)
        val seqs = mutableListOf<Int>()
        var offset = 3
        repeat(count) {
            if (offset >= raw.size) return seqs
            val single = (raw[offset].toInt() and 0xFF) != 0
            offset += 1
            if (single) {
                if (offset + 3 > raw.size) return seqs
                seqs.add(readUInt24LE(raw, offset))
                offset += 3
            } else {
                if (offset + 6 > raw.size) return seqs
                val start = readUInt24LE(raw, offset)
                val end = readUInt24LE(raw, offset + 3)
                offset += 6
                val cappedEnd = minOf(end, start + 256)
                for (s in start..cappedEnd) seqs.add(s)
            }
        }
        return seqs
    }

    private fun buildOpenConnectionRequest1(mtu: Int, version: Byte): ByteArray {
        val targetLen = (mtu - 28).coerceAtLeast(18)
        val out = ByteArrayOutputStream(targetLen)
        out.write(ID_OPEN_CONNECTION_REQUEST_1.toInt())
        out.write(MAGIC)
        out.write(version.toInt() and 0xFF)
        val padLen = (targetLen - out.size()).coerceAtLeast(0)
        out.write(ByteArray(padLen))
        return out.toByteArray()
    }

    private fun buildOpenConnectionRequest2(address: InetAddress, port: Int, mtu: Int): ByteArray {
        val out = ByteArrayOutputStream(64)
        out.write(ID_OPEN_CONNECTION_REQUEST_2.toInt())
        out.write(MAGIC)
        out.write(encodeAddress(address, port))
        out.write(ByteBuffer.allocate(2).order(ByteOrder.BIG_ENDIAN).putShort(mtu.toShort()).array())
        out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(clientGuid).array())
        return out.toByteArray()
    }

    private fun sendAndWaitMinta1(packet: ByteArray, timeoutMs: Long): ByteArray? {
        val sock = socket ?: return null
        val buf = ByteArray(2048)
        val deadline = System.currentTimeMillis() + timeoutMs
        var lastSend = 0L

        while (!handshakeCancelled.get() && System.currentTimeMillis() < deadline) {
            val now = System.currentTimeMillis()
            if (now - lastSend >= retryIntervalMs) {
                sendRawDatagram(sock, packet)
                lastSend = now
            }
            try {
                val dp = DatagramPacket(buf, buf.size)
                sock.receive(dp)
                if (dp.length > 0) {
                    val raw = buf.copyOf(dp.length)
                    val id = raw[0]
                    if (id == ID_OPEN_CONNECTION_REPLY_1 ||
                        id == ID_INCOMPATIBLE_PROTOCOL_19 ||
                        id == ID_INCOMPATIBLE_PROTOCOL_1A
                    ) {
                        lastReceiveTimeMs = System.currentTimeMillis()
                        return raw
                    }
                }
            } catch (_: SocketTimeoutException) {
                // Retry every retryIntervalMs
            }
        }
        return null
    }

    private fun sendAndWaitRaw(packet: ByteArray, expectedId: Byte, timeoutMs: Long): ByteArray? {
        val sock = socket ?: return null
        val buf = ByteArray(2048)
        val deadline = System.currentTimeMillis() + timeoutMs
        var lastSend = 0L

        while (!handshakeCancelled.get() && System.currentTimeMillis() < deadline) {
            val now = System.currentTimeMillis()
            if (now - lastSend >= retryIntervalMs) {
                sendRawDatagram(sock, packet)
                lastSend = now
            }
            try {
                val dp = DatagramPacket(buf, buf.size)
                sock.receive(dp)
                if (dp.length > 0) {
                    val raw = buf.copyOf(dp.length)
                    if (raw[0] == expectedId) {
                        lastReceiveTimeMs = System.currentTimeMillis()
                        return raw
                    }
                }
            } catch (_: SocketTimeoutException) {
                // Retry every retryIntervalMs
            }
        }
        return null
    }

    private fun parsePongMotd(buffer: ByteArray, length: Int): String {
        if (length <= 35) return ""
        return try {
            val strLen = ByteBuffer.wrap(buffer, 33, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
            if (35 + strLen <= length) {
                String(buffer, 35, strLen, Charsets.UTF_8).trim()
            } else {
                ""
            }
        } catch (_: Throwable) {
            ""
        }
    }

    private fun logUi(message: String, isError: Boolean = false) {
        runCatching {
            if (isError) Log.e(TAG, message) else Log.d(TAG, message)
        }
        runCatching { logger?.invoke(message, isError) }
    }
}

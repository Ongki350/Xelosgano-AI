package com.example.ai.minecraft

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
 * Pure Kotlin RakNet UDP client implementing Protocol 9 for Minecraft PE 0.6.1.
 * Supports handshake, reliable ordered framing (flag 0x84), ACK/NACK (0xc0/0xa0),
 * packet fragmentation/reassembly above MTU (1447), retransmission, and timeout tracking.
 */
class RakNetClient(
    private val socketTimeoutMs: Int = SOCKET_TIMEOUT_MS,
    private val retryIntervalMs: Long = RETRY_INTERVAL_MS,
    private val disconnectTimeoutMs: Long = DISCONNECT_TIMEOUT_MS,
    private val logger: ((String, Boolean) -> Unit)? = null
) {
    companion object {
        private const val TAG = "RakNetClient"
        const val PROTOCOL_VERSION: Byte = 9
        const val RAKNET_PROTOCOL_VERSION: Byte = 5 // MCPE 0.6.1 RakNet protocol (minta1)
        const val DEFAULT_MTU: Int = 1447
        const val SOCKET_TIMEOUT_MS: Int = 100
        const val RETRY_INTERVAL_MS: Long = 1000L
        const val DISCONNECT_TIMEOUT_MS: Long = 60_000L
        const val DEFAULT_HANDSHAKE_TIMEOUT_MS: Long = 30_000L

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

        const val FLAG_DATA_PACKET_RELIABLE_ORDERED: Byte = 0x84.toByte()
        const val FLAG_NACK: Byte = 0xa0.toByte()
        const val FLAG_ACK: Byte = 0xc0.toByte()

        private const val RELIABILITY_RELIABLE_ORDERED: Int = 0x60 // (3 << 5)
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

        fun readUInt24LE(data: ByteArray, offset: Int): Int {
            return (data[offset].toInt() and 0xFF) or
                ((data[offset + 1].toInt() and 0xFF) shl 8) or
                ((data[offset + 2].toInt() and 0xFF) shl 16)
        }

        fun toHexPreview(data: ByteArray, maxBytes: Int = 48): String {
            val count = minOf(data.size, maxBytes)
            val sb = StringBuilder(count * 3 + 16)
            for (i in 0 until count) {
                if (i > 0) sb.append(' ')
                sb.append(String.format("%02x", data[i].toInt() and 0xFF))
            }
            if (data.size > maxBytes) {
                sb.append(" ... (${data.size}B)")
            } else {
                sb.append(" (${data.size}B)")
            }
            return sb.toString()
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

    data class EncapsulatedPacket(
        val reliability: Int,
        val payload: ByteArray,
        val messageIndex: Int? = null,
        val orderIndex: Int? = null,
        val orderChannel: Int = 0
    )

    private var socket: DatagramSocket? = null
    private var serverAddress: InetAddress? = null
    private var serverPort: Int = 19132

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
    private val orderIndexCounter = AtomicInteger(0)
    private val splitIdCounter = AtomicInteger(0)
    private val handshakeCancelled = AtomicBoolean(false)

    /** Track unacknowledged reliable datagrams for retransmission (belum_ack). */
    val belumAck = ConcurrentHashMap<Int, PendingDatagram>()

    /** messageIndex yang sudah diproses, supaya kiriman ulang tidak dobel. */
    private val sudah = HashSet<Int>()

    /** Track incoming fragmented packet parts (pecahan). */
    private val pecahan = ConcurrentHashMap<Int, FragmentBucket>()

    /**
     * Send an unconnected ping / Open Connection Request 1 probe to verify server reachability.
     */
    fun testConnection(host: String, port: Int, timeoutMs: Int = 2500): Pair<Boolean, String> {
        var probeSocket: DatagramSocket? = null
        return try {
            val address = InetAddress.getByName(host.trim())
            probeSocket = DatagramSocket().apply {
                soTimeout = socketTimeoutMs
                connect(InetSocketAddress(address, port))
            }
            val startMs = System.currentTimeMillis()

            // Try Unconnected Ping (0x01) and Open Connection Request 1 (0x05)
            val pingPayload = ByteArrayOutputStream().apply {
                write(ID_UNCONNECTED_PING.toInt())
                write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(startMs).array())
                write(MAGIC)
                write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(clientGuid).array())
            }.toByteArray()
            probeSocket.send(DatagramPacket(pingPayload, pingPayload.size))
            logHex("TX", pingPayload, "probe_ping", logToUi = true)

            val openReq1 = buildOpenConnectionRequest1(DEFAULT_MTU)
            probeSocket.send(DatagramPacket(openReq1, openReq1.size))
            logHex("TX", openReq1, "probe_minta1", logToUi = true)

            val buffer = ByteArray(2048)
            val deadline = startMs + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                try {
                    val dp = DatagramPacket(buffer, buffer.size)
                    probeSocket.receive(dp)
                    if (dp.length <= 0) continue
                    val raw = buffer.copyOf(dp.length)
                    logHex("RX", raw, "probe", logToUi = true)
                    val id = raw[0]
                    val rtt = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    when (id) {
                        ID_UNCONNECTED_PONG -> {
                            val motd = parsePongMotd(raw, raw.size)
                            val detail = if (motd.isNotBlank()) " — $motd" else ""
                            return true to "Pong diterima dari $host:$port (${rtt}ms)$detail"
                        }
                        ID_OPEN_CONNECTION_REPLY_1 -> {
                            val negotiatedMtu = if (raw.size >= 28) {
                                ByteBuffer.wrap(raw, 26, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
                            } else {
                                DEFAULT_MTU
                            }
                            return true to "RakNet Reply 1 diterima dari $host:$port (${rtt}ms, MTU $negotiatedMtu)"
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // Keep polling until deadline
                }
            }
            false to "Timeout: Tidak ada respon UDP RakNet dari $host:$port"
        } catch (t: Throwable) {
            false to "Gagal Test Connection: ${t.message ?: t.javaClass.simpleName}"
        } finally {
            runCatching { probeSocket?.close() }
        }
    }

    /**
     * Open UDP socket and execute RakNet handshake matching steve_bot.py:
     * 0x05 (proto 0x05, len MTU-28) -> 0x06 -> 0x07 -> 0x08 -> reliable 0x09 -> wait for 0x10.
     */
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
            orderIndexCounter.set(0)
            splitIdCounter.set(0)
            belumAck.clear()
            pecahan.clear()
            sudah.clear()

            val sock = DatagramSocket().apply {
                soTimeout = socketTimeoutMs
                connect(InetSocketAddress(address, port))
            }
            socket = sock
            val now = System.currentTimeMillis()
            lastReceiveTimeMs = now
            logMessage("Socket UDP connect ke $host:$port (soTimeout=${socketTimeoutMs}ms, MTU=$DEFAULT_MTU)", logToUi = true)

            // Stage 1: Open Connection Request 1 (0x05) -> Reply 1 (0x06), retry setiap 1 detik
            val req1 = buildOpenConnectionRequest1(DEFAULT_MTU)
            val reply1 = sendAndWaitRaw(
                packet = req1,
                expectedId = ID_OPEN_CONNECTION_REPLY_1,
                timeoutMs = handshakeTimeoutMs,
                label = "minta1"
            ) ?: return false to if (handshakeCancelled.get()) {
                "Handshake dibatalkan"
            } else {
                "Handshake gagal: tidak menerima Open Connection Reply 1 (0x06) dari $host:$port"
            }

            if (reply1.size >= 25) {
                serverGuid = ByteBuffer.wrap(reply1, 17, 8).order(ByteOrder.BIG_ENDIAN).long
            }
            if (reply1.size >= 28) {
                val reportedMtu = ByteBuffer.wrap(reply1, 26, 2).order(ByteOrder.BIG_ENDIAN).short.toInt() and 0xFFFF
                mtuSize = reportedMtu.coerceIn(576, 1500)
            }
            logMessage("0x06 Reply 1 OK: serverGuid=$serverGuid, MTU=$mtuSize", logToUi = true)

            // Stage 2: Open Connection Request 2 (0x07) -> Reply 2 (0x08)
            val req2 = buildOpenConnectionRequest2(address, port, mtuSize)
            val reply2 = sendAndWaitRaw(
                packet = req2,
                expectedId = ID_OPEN_CONNECTION_REPLY_2,
                timeoutMs = (handshakeTimeoutMs / 2).coerceAtLeast(8_000L),
                label = "minta2"
            ) ?: return false to if (handshakeCancelled.get()) {
                "Handshake dibatalkan"
            } else {
                "Handshake gagal: tidak menerima Open Connection Reply 2 (0x08)"
            }

            if (reply2.size >= 25 && serverGuid == 0L) {
                serverGuid = ByteBuffer.wrap(reply2, 17, 8).order(ByteOrder.BIG_ENDIAN).long
            }
            logMessage("0x08 Reply 2 OK: mengirim 0x09 Connection Request", logToUi = true)

            // Stage 3: Connection Request (0x09) over reliable ordered channel
            val connReq = ByteArrayOutputStream().apply {
                write(ID_CONNECTION_REQUEST.toInt())
                write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(clientGuid).array())
                write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(System.currentTimeMillis()).array())
                write(0) // useSecurity = false
            }.toByteArray()
            sendReliableOrdered(connReq)

            isConnected = true
            lastReceiveTimeMs = System.currentTimeMillis()
            true to "Handshake RakNet selesai ke $host:$port (MTU $mtuSize)"
        } catch (t: Throwable) {
            close()
            false to "Koneksi RakNet gagal: ${t.message ?: t.javaClass.simpleName}"
        }
    }

    /**
     * Send an encapsulated MCPE / RakNet payload as reliable ordered (flag 0x84).
     * Automatically fragments payloads larger than mtuSize.
     */
    @Synchronized
    fun sendReliableOrdered(payload: ByteArray, orderChannel: Int = 0): Boolean {
        val sock = socket ?: return false
        val addr = serverAddress ?: return false
        val maxFramePayload = (mtuSize - 40).coerceAtLeast(256)

        return try {
            if (payload.size <= maxFramePayload) {
                val seq = seqCounter.getAndIncrement() and 0xFFFFFF
                val msgIdx = msgIndexCounter.getAndIncrement() and 0xFFFFFF
                val orderIdx = orderIndexCounter.getAndIncrement() and 0xFFFFFF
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
                sendAndTrack(sock, addr, serverPort, seq, datagram)
            } else {
                val splitId = splitIdCounter.getAndIncrement() and 0xFFFF
                val totalParts = (payload.size + maxFramePayload - 1) / maxFramePayload
                val orderIdx = orderIndexCounter.getAndIncrement() and 0xFFFFFF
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
                    sendAndTrack(sock, addr, serverPort, seq, datagram)
                }
            }
            true
        } catch (_: IOException) {
            false
        }
    }

    /**
     * Poll incoming UDP datagram once (respecting 100ms timeout).
     * Handles ACK (0xc0), NACK (0xa0), and fragment reassembly automatically.
     * Returns decoded encapsulated MCPE/RakNet payloads ready for MinecraftPEPacket.parse().
     */
    fun receivePayloads(): List<ByteArray> {
        val sock = socket ?: return emptyList()
        val buf = ByteArray(2048)
        val dp = DatagramPacket(buf, buf.size)
        return try {
            sock.receive(dp)
            if (dp.length <= 0) return emptyList()
            lastReceiveTimeMs = System.currentTimeMillis()
            val raw = buf.copyOf(dp.length)
            logHex("RX", raw, "datagram", logToUi = raw[0] != FLAG_ACK && raw[0] != FLAG_NACK)
            processIncomingDatagram(raw)
        } catch (_: SocketTimeoutException) {
            emptyList()
        } catch (_: IOException) {
            emptyList()
        }
    }

    /**
     * Retransmit unacknowledged packets older than retryIntervalMs (1s).
     */
    fun retryUnacked() {
        val sock = socket ?: return
        val now = System.currentTimeMillis()
        val iter = belumAck.entries.iterator()
        while (iter.hasNext()) {
            val (_, pending) = iter.next()
            if (now - pending.sentAtMs >= retryIntervalMs) {
                if (pending.retryCount >= 10) {
                    iter.remove()
                    continue
                }
                try {
                    sendRawDatagram(sock, pending.payload, "retry_seq=${pending.sequenceNumber}", logToUi = false)
                    pending.sentAtMs = now
                    pending.retryCount++
                } catch (_: IOException) {
                    // Ignore transient send failures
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
            runCatching {
                sendReliableOrdered(byteArrayOf(ID_DISCONNECT_NOTIFICATION))
            }
        }
        isConnected = false
        belumAck.clear()
        pecahan.clear()
        runCatching { socket?.close() }
        socket = null
        serverAddress = null
    }

    private fun processIncomingDatagram(raw: ByteArray): List<ByteArray> {
        if (raw.isEmpty()) return emptyList()
        val header = raw[0]

        // ACK (0xc0)
        if (header == FLAG_ACK) {
            parseAckOrNackSeqs(raw).forEach { seq ->
                belumAck.remove(seq)
            }
            return emptyList()
        }

        // NACK (0xa0)
        if (header == FLAG_NACK) {
            val sock = socket
            if (sock != null) {
                parseAckOrNackSeqs(raw).forEach { seq ->
                    belumAck[seq]?.let { pending ->
                        runCatching {
                            sendRawDatagram(sock, pending.payload, "nack_retry_seq=$seq", logToUi = false)
                            pending.sentAtMs = System.currentTimeMillis()
                            pending.retryCount++
                        }
                    }
                }
            }
            return emptyList()
        }

        // Unconnected / raw control packet (e.g. 0x10 / 0x06 / 0x08 / 0x1c)
        if ((header.toInt() and 0x80) == 0) {
            return listOf(raw)
        }

        // Connected Data Packet (0x80..0x8f, typically 0x84)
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

            // Reliable / Reliable Ack Receipt
            var messageIndex = -1
            if (reliability in setOf(2, 3, 4, 6, 7)) {
                if (offset + 3 > raw.size) break
                messageIndex = readUInt24LE(raw, offset)
                offset += 3
            }
            // Sequenced
            if (reliability in setOf(1, 4)) {
                if (offset + 3 > raw.size) break
                offset += 3 // sequenceIndex
            }
            // Ordered
            if (reliability in setOf(1, 3, 4, 7)) {
                if (offset + 4 > raw.size) break
                offset += 4 // orderIndex (3) + orderChannel (1)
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

            if (hasSplit && splitCount > 1) {
                val bucket = pecahan.getOrPut(splitId) { FragmentBucket(splitCount) }
                val reassembled = bucket.putAndReassemble(splitIndex, payload)
                if (reassembled != null) {
                    pecahan.remove(splitId)
                    results.add(reassembled)
                }
            } else {
                results.add(payload)
            }
        }
        cleanupStaleFragments()
        return results
    }

    private fun cleanupStaleFragments() {
        val now = System.currentTimeMillis()
        val iter = pecahan.entries.iterator()
        while (iter.hasNext()) {
            val (_, bucket) = iter.next()
            if (now - bucket.createdAtMs > 15_000L) {
                iter.remove()
            }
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
            val splitMeta = ByteBuffer.allocate(10).order(ByteOrder.BIG_ENDIAN)
                .putInt(splitCount)
                .putShort(splitId.toShort())
                .putInt(splitIndex)
                .array()
            out.write(splitMeta)
        }

        out.write(payload)
        return out.toByteArray()
    }

    private fun sendAndTrack(
        sock: DatagramSocket,
        addr: InetAddress,
        port: Int,
        seq: Int,
        datagram: ByteArray
    ) {
        belumAck[seq] = PendingDatagram(
            sequenceNumber = seq,
            payload = datagram,
            sentAtMs = System.currentTimeMillis()
        )
        val innerId = if (datagram.size > 14) datagram[14].toInt() and 0xFF else -1
        val isImportant = innerId == 0x09 || innerId == 0x13 || innerId == 0x82 || innerId == 0x15
        sendRawDatagram(sock, datagram, "seq=$seq inner=0x${Integer.toHexString(innerId)}", logToUi = isImportant)
    }

    private fun sendAck(seq: Int) {
        val sock = socket ?: return
        val out = ByteArrayOutputStream(7)
        out.write(FLAG_ACK.toInt())
        out.write(0x00) // record count hi
        out.write(0x01) // record count lo
        out.write(0x01) // single sequence number record
        writeUInt24LE(out, seq)
        val bytes = out.toByteArray()
        runCatching {
            sendRawDatagram(sock, bytes, "ack_seq=$seq", logToUi = false)
        }
    }

    private fun sendRawDatagram(sock: DatagramSocket, data: ByteArray, label: String, logToUi: Boolean) {
        val addr = serverAddress
        val dp = if (sock.isConnected) {
            DatagramPacket(data, data.size)
        } else if (addr != null) {
            DatagramPacket(data, data.size, addr, serverPort)
        } else {
            throw IOException("Server address belum diset")
        }
        sock.send(dp)
        logHex("TX", data, label, logToUi = logToUi)
    }

    private fun logHex(direction: String, data: ByteArray, label: String = "", logToUi: Boolean = false) {
        val prefix = if (label.isNotBlank()) "$direction [$label]" else direction
        logMessage("$prefix: ${toHexPreview(data)}", logToUi = logToUi)
    }

    private fun logMessage(message: String, logToUi: Boolean = false, isError: Boolean = false) {
        runCatching {
            if (isError) Log.e(TAG, message) else Log.d(TAG, message)
        }
        if (logToUi) {
            runCatching { logger?.invoke(message, isError) }
        }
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
                for (s in start..cappedEnd) {
                    seqs.add(s)
                }
            }
        }
        return seqs
    }

    private fun buildOpenConnectionRequest1(mtu: Int): ByteArray {
        // Python: minta1 = b"\x05" + MAGIC + b"\x05"; minta1 += bytes(MTU - 28 - len(minta1))
        val targetLen = (mtu - 28).coerceAtLeast(18)
        val out = ByteArrayOutputStream(targetLen)
        out.write(ID_OPEN_CONNECTION_REQUEST_1.toInt())
        out.write(MAGIC)
        out.write(RAKNET_PROTOCOL_VERSION.toInt())
        val padLen = (targetLen - out.size()).coerceAtLeast(0)
        out.write(ByteArray(padLen))
        return out.toByteArray()
    }

    private fun buildOpenConnectionRequest2(address: InetAddress, port: Int, mtu: Int): ByteArray {
        val out = ByteArrayOutputStream(64)
        out.write(ID_OPEN_CONNECTION_REQUEST_2.toInt())
        out.write(MAGIC)
        out.write(encodeRakNetAddress(address, port))
        out.write(ByteBuffer.allocate(2).order(ByteOrder.BIG_ENDIAN).putShort(mtu.toShort()).array())
        out.write(ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(clientGuid).array())
        return out.toByteArray()
    }

    private fun sendAndWaitRaw(
        packet: ByteArray,
        expectedId: Byte,
        timeoutMs: Long,
        label: String = "raw"
    ): ByteArray? {
        val sock = socket ?: return null
        val buf = ByteArray(2048)
        val deadline = System.currentTimeMillis() + timeoutMs
        var lastSend = 0L
        var attempt = 0

        while (!handshakeCancelled.get() && System.currentTimeMillis() < deadline) {
            val now = System.currentTimeMillis()
            if (now - lastSend >= retryIntervalMs) {
                attempt++
                sendRawDatagram(sock, packet, "$label #$attempt", logToUi = true)
                lastSend = now
            }
            try {
                val dp = DatagramPacket(buf, buf.size)
                sock.receive(dp)
                if (dp.length > 0) {
                    val raw = buf.copyOf(dp.length)
                    logHex("RX", raw, label, logToUi = true)
                    if (raw[0] == expectedId) {
                        lastReceiveTimeMs = System.currentTimeMillis()
                        return raw
                    }
                }
            } catch (_: SocketTimeoutException) {
                // Retry every retryIntervalMs (1s) until expectedId received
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
}

internal fun encodeRakNetAddress(address: InetAddress, port: Int): ByteArray {
    val ipBytes = address.address
    val out = ByteArrayOutputStream(7)
    out.write(4) // IPv4
    if (ipBytes.size == 4) {
        for (b in ipBytes) {
            out.write((b.toInt() xor 0xFF) and 0xFF)
        }
    } else {
        out.write(byteArrayOf(0x80.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFE.toByte())) // ~127.0.0.1
    }
    out.write((port ushr 8) and 0xFF)
    out.write(port and 0xFF)
    return out.toByteArray()
}

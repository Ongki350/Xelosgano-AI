package com.example.ai.minecraft120

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Antarmuka cipher AES-256-CFB8 (Android JCA native atau fallback pure Kotlin).
 */
interface Cfb8Cipher {
    fun process(input: ByteArray): ByteArray
}

/**
 * Enkripsi AES-256-CFB8, ECDH secp384r1 (P-384), dan JWT ES384 untuk Minecraft PE 1.2.0 (protokol 137).
 */
object Minecraft120Crypto {
    // Konstanta kurva NIST P-384 / secp384r1
    val P = BigInteger("fffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffeffffffff0000000000000000ffffffff", 16)
    val N = BigInteger("ffffffffffffffffffffffffffffffffffffffffffffffffc7634d81f4372ddf581a0db248b0a77aecec196accc52973", 16)
    val A: BigInteger = P.subtract(BigInteger.valueOf(3))
    val GX = BigInteger("aa87ca22be8b05378eb1c71ef320ad746e1d3b628ba79b9859f741e082542a385502f25dbf55296c3a545e3872760ab7", 16)
    val GY = BigInteger("3617de4a96262c6f5d9e98bf9292dc29f8f41dbd289a147ce9da3113b5f0b8c00a60b1ce1d7e819d7a431d7c90ea0e5f", 16)

    private val DER_PREFIX_P384 = byteArrayOf(
        0x30, 0x76, 0x30, 0x10, 0x06, 0x07, 0x2a, 0x86.toByte(),
        0x48, 0xce.toByte(), 0x3d, 0x02, 0x01, 0x06, 0x05, 0x2b,
        0x81.toByte(), 0x04, 0x00, 0x22, 0x03, 0x62, 0x00, 0x04
    )

    private val DNS_NAMESPACE = UUID.fromString("6ba7b810-9dad-11d1-80b4-00c04fd430c8")
    private val rng = SecureRandom()

    data class ECPoint(val x: BigInteger, val y: BigInteger)

    val G = ECPoint(GX, GY)

    fun generatePrivateKey(): BigInteger {
        val max = N.subtract(BigInteger.ONE)
        var d: BigInteger
        do {
            d = BigInteger(N.bitLength(), rng)
        } while (d <= BigInteger.ZERO || d > max)
        return d
    }

    private fun tambah(p1: ECPoint?, p2: ECPoint?): ECPoint? {
        if (p1 == null) return p2
        if (p2 == null) return p1
        if (p1.x == p2.x && p1.y != p2.y) return null
        val lam = if (p1.x == p2.x && p1.y == p2.y) {
            if (p1.y.signum() == 0) return null
            val num = p1.x.multiply(p1.x).multiply(BigInteger.valueOf(3)).add(A).mod(P)
            val den = p1.y.shiftLeft(1).modInverse(P)
            num.multiply(den).mod(P)
        } else {
            val num = p2.y.subtract(p1.y).mod(P)
            val den = p2.x.subtract(p1.x).mod(P).modInverse(P)
            num.multiply(den).mod(P)
        }
        val x3 = lam.multiply(lam).subtract(p1.x).subtract(p2.x).mod(P)
        val y3 = lam.multiply(p1.x.subtract(x3)).subtract(p1.y).mod(P)
        return ECPoint(x3, y3)
    }

    fun kali(k: BigInteger, titik: ECPoint): ECPoint? {
        var scalar = k.mod(N)
        var hasil: ECPoint? = null
        var tambahin: ECPoint? = titik
        while (scalar.signum() > 0) {
            if (scalar.testBit(0)) {
                hasil = tambah(hasil, tambahin)
            }
            tambahin = tambah(tambahin, tambahin)
            scalar = scalar.shiftRight(1)
        }
        return hasil
    }

    private fun toFixedBytes(value: BigInteger, length: Int = 48): ByteArray {
        val raw = value.toByteArray()
        val out = ByteArray(length)
        if (raw.size >= length) {
            System.arraycopy(raw, raw.size - length, out, 0, length)
        } else {
            System.arraycopy(raw, 0, out, length - raw.size, raw.size)
        }
        return out
    }

    fun kunciPublik(d: BigInteger): ByteArray {
        val q = kali(d, G) ?: error("Gagal menghitung titik publik P-384")
        val out = ByteArrayOutputStream(DER_PREFIX_P384.size + 96)
        out.write(DER_PREFIX_P384)
        out.write(toFixedBytes(q.x, 48))
        out.write(toFixedBytes(q.y, 48))
        return out.toByteArray()
    }

    fun kunciPublikB64(d: BigInteger): String =
        Base64.encodeToString(kunciPublik(d), Base64.NO_WRAP)

    fun b64url(data: ByteArray): String =
        Base64.encodeToString(data, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    fun b64dek(text: String): ByteArray {
        val normalized = text.trim()
            .replace('-', '+')
            .replace('_', '/')
        val padded = when (normalized.length % 4) {
            2 -> "$normalized=="
            3 -> "$normalized="
            else -> normalized
        }
        return Base64.decode(padded, Base64.DEFAULT)
    }

    fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    fun sha384(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-384").digest(data)

    fun tandaTangan(d: BigInteger, data: ByteArray): ByteArray {
        val z = BigInteger(1, sha384(data)).mod(N)
        while (true) {
            val k = generatePrivateKey()
            val pt = kali(k, G) ?: continue
            val r = pt.x.mod(N)
            if (r.signum() == 0) continue
            val s = k.modInverse(N).multiply(z.add(r.multiply(d)).mod(N)).mod(N)
            if (s.signum() == 0) continue
            val out = ByteArray(96)
            val rb = toFixedBytes(r, 48)
            val sb = toFixedBytes(s, 48)
            System.arraycopy(rb, 0, out, 0, 48)
            System.arraycopy(sb, 0, out, 48, 48)
            return out
        }
    }

    fun jwt(d: BigInteger, pubB64: String, isi: JSONObject): String {
        val header = JSONObject()
            .put("alg", "ES384")
            .put("x5u", pubB64)
            .toString()
        val headB64 = b64url(header.toByteArray(Charsets.UTF_8))
        val bodyB64 = b64url(isi.toString().toByteArray(Charsets.UTF_8))
        val signingInput = "$headB64.$bodyB64"
        val sig = tandaTangan(d, signingInput.toByteArray(Charsets.US_ASCII))
        return "$signingInput.${b64url(sig)}"
    }

    fun parseServerHandshakeJwt(token: String): Pair<String, ByteArray>? {
        return runCatching {
            val parts = token.split(".")
            if (parts.size < 2) return null
            val headerJson = JSONObject(String(b64dek(parts[0]), Charsets.UTF_8))
            val bodyJson = JSONObject(String(b64dek(parts[1]), Charsets.UTF_8))
            val serverPubB64 = headerJson.optString("x5u", "")
            val saltB64 = bodyJson.optString("salt", "")
            if (serverPubB64.isBlank() || saltB64.isBlank()) return null
            serverPubB64 to b64dek(saltB64)
        }.getOrNull()
    }

    private fun parseEcPointFromX5u(x5uB64: String): ECPoint? {
        val raw = b64dek(x5uB64)
        val pointOffset = when {
            raw.size == 97 && raw[0] == 0x04.toByte() -> 1
            raw.size >= 97 && raw[raw.size - 97] == 0x04.toByte() -> raw.size - 96
            else -> return null
        }
        val x = BigInteger(1, raw.copyOfRange(pointOffset, pointOffset + 48))
        val y = BigInteger(1, raw.copyOfRange(pointOffset + 48, pointOffset + 96))
        return ECPoint(x, y)
    }

    fun deriveAesKey(priv: BigInteger, serverPubB64: String, salt: ByteArray): ByteArray? {
        val serverPt = parseEcPointFromX5u(serverPubB64) ?: return null
        val sharedPt = kali(priv, serverPt) ?: return null
        val sharedX = toFixedBytes(sharedPt.x, 48)
        val input = ByteArray(salt.size + sharedX.size)
        System.arraycopy(salt, 0, input, 0, salt.size)
        System.arraycopy(sharedX, 0, input, salt.size, sharedX.size)
        return sha256(input)
    }

    /**
     * Membuat cipher AES-256-CFB8. Mencoba JCA native terlebih dahulu,
     * lalu fallback ke implementasi pure Kotlin AES-256 CFB8Murni bila JCA tidak mendukung.
     */
    fun buatCfb8(key: ByteArray, iv: ByteArray, encrypt: Boolean): Cfb8Cipher {
        val iv16 = if (iv.size >= 16) iv.copyOf(16) else ByteArray(16).also {
            System.arraycopy(iv, 0, it, 0, iv.size)
        }
        return try {
            val cipher = Cipher.getInstance("AES/CFB8/NoPadding")
            val mode = if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE
            cipher.init(mode, SecretKeySpec(key, "AES"), IvParameterSpec(iv16))
            object : Cfb8Cipher {
                override fun process(input: ByteArray): ByteArray =
                    if (input.isEmpty()) ByteArray(0) else cipher.update(input) ?: ByteArray(0)
            }
        } catch (_: Throwable) {
            Cfb8Murni(key, iv16, encrypt)
        }
    }

    /**
     * Sesi enkripsi paket batch 1.2.0: AES-256-CFB8 + checksum SHA-256 8 byte.
     */
    class SessionCrypto120(val key: ByteArray) {
        private val iv = key.copyOfRange(0, 16)
        private val encCipher = buatCfb8(key, iv, encrypt = true)
        private val decCipher = buatCfb8(key, iv, encrypt = false)
        private var sendCounter = 0L
        private var recvCounter = 0L

        @Synchronized
        fun encryptPacket(compressedBatch: ByteArray): ByteArray {
            val chk = checksum(sendCounter++, compressedBatch)
            val plain = ByteArray(compressedBatch.size + 8)
            System.arraycopy(compressedBatch, 0, plain, 0, compressedBatch.size)
            System.arraycopy(chk, 0, plain, compressedBatch.size, 8)
            return encCipher.process(plain)
        }

        @Synchronized
        fun decryptPacket(cipherData: ByteArray): ByteArray? {
            if (cipherData.size < 8) return null
            val plain = decCipher.process(cipherData)
            if (plain.size < 8) return null
            val payloadLen = plain.size - 8
            val payload = plain.copyOfRange(0, payloadLen)
            val gotChk = plain.copyOfRange(payloadLen, plain.size)
            val expectedChk = checksum(recvCounter++, payload)
            return if (gotChk.contentEquals(expectedChk)) payload else null
        }

        private fun checksum(counter: Long, data: ByteArray): ByteArray {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(counter).array())
            md.update(data)
            md.update(key)
            return md.digest().copyOfRange(0, 8)
        }
    }

    /**
     * Implementasi UUIDv3 persis seperti Python uuid.uuid3(uuid.NAMESPACE_DNS, name).
     */
    fun uuid3Dns(name: String): UUID {
        val md = MessageDigest.getInstance("MD5")
        val nsBytes = ByteBuffer.allocate(16)
            .putLong(DNS_NAMESPACE.mostSignificantBits)
            .putLong(DNS_NAMESPACE.leastSignificantBits)
            .array()
        md.update(nsBytes)
        md.update(name.toByteArray(Charsets.UTF_8))
        val hash = md.digest()
        hash[6] = ((hash[6].toInt() and 0x0F) or 0x30).toByte() // version 3
        hash[8] = ((hash[8].toInt() and 0x3F) or 0x80).toByte() // variant IETF
        val buf = ByteBuffer.wrap(hash)
        return UUID(buf.long, buf.long)
    }

    /**
     * Menghasilkan skin RGBA 64x32 default ala Steve (base64) untuk client JWT 1.2.0.
     */
    fun defaultSkin64x32Base64(): String {
        val w = 64
        val h = 32
        val rgba = ByteArray(w * h * 4)
        fun setPixel(x: Int, y: Int, r: Int, g: Int, b: Int) {
            if (x !in 0 until w || y !in 0 until h) return
            val i = (y * w + x) * 4
            rgba[i] = r.toByte()
            rgba[i + 1] = g.toByte()
            rgba[i + 2] = b.toByte()
            rgba[i + 3] = 0xFF.toByte()
        }
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int, r: Int, g: Int, b: Int) {
            for (y in y0 until y1) {
                for (x in x0 until x1) setPixel(x, y, r, g, b)
            }
        }
        // Kepala kulit + rambut
        fill(0, 0, 32, 16, 198, 134, 92)
        fill(8, 0, 24, 8, 72, 46, 28)
        fill(8, 8, 16, 10, 72, 46, 28)
        fill(16, 8, 24, 10, 72, 46, 28)
        // Mata
        setPixel(10, 12, 255, 255, 255); setPixel(11, 12, 58, 72, 175)
        setPixel(13, 12, 58, 72, 175); setPixel(14, 12, 255, 255, 255)
        // Badan baju cyan
        fill(16, 16, 40, 32, 0, 170, 170)
        // Lengan kulit + lengan baju
        fill(40, 16, 56, 32, 198, 134, 92)
        fill(40, 16, 56, 24, 0, 170, 170)
        // Kaki celana biru tua
        fill(0, 16, 16, 32, 52, 62, 148)
        return Base64.encodeToString(rgba, Base64.NO_WRAP)
    }

    /**
     * Membangun chain JWT (self-signed) + client JWT lengkap untuk login MCPE 1.2.0.
     */
    fun buildLoginTokens(
        priv: BigInteger,
        pubB64: String,
        username: String,
        botUuid: UUID,
        serverAddress: String
    ): Pair<String, String> {
        val nowSec = System.currentTimeMillis() / 1000L
        val chainBody = JSONObject()
            .put("exp", nowSec + 86400L)
            .put("nbf", nowSec - 60L)
            .put("identityPublicKey", pubB64)
            .put("certificateAuthority", true)
            .put(
                "extraData",
                JSONObject()
                    .put("displayName", username)
                    .put("identity", botUuid.toString())
                    .put("XUID", "")
            )
        val chainJwt = jwt(priv, pubB64, chainBody)
        val chainJson = JSONObject().put("chain", JSONArray().put(chainJwt)).toString()

        val clientId = rng.nextLong().let { if (it == 0L) 123456789L else kotlin.math.abs(it) }
        val clientBody = JSONObject()
            .put("AdRole", 2)
            .put("ClientRandomId", clientId)
            .put("CurrentInputMode", 2)
            .put("DefaultInputMode", 2)
            .put("DeviceModel", "XelosganoAI")
            .put("DeviceOS", 1)
            .put("GameVersion", "1.2.0")
            .put("GuiScale", 0)
            .put("LanguageCode", "id_ID")
            .put("PlatformOfflineId", "")
            .put("PlatformOnlineId", "")
            .put("SelfSignedId", botUuid.toString())
            .put("ServerAddress", serverAddress)
            .put("SkinData", defaultSkin64x32Base64())
            .put("SkinId", "Standard_Custom")
            .put("SkinGeometryName", "geometry.humanoid.custom")
            .put("SkinGeometry", "")
            .put("CapeData", "")
            .put("TenantId", "")
            .put("UIProfile", 0)
        val clientJwt = jwt(priv, pubB64, clientBody)
        return chainJson to clientJwt
    }

    /**
     * Fallback AES-256-CFB8 pure Kotlin tanpa dependensi eksternal.
     */
    private class Cfb8Murni(key: ByteArray, iv: ByteArray, private val encrypt: Boolean) : Cfb8Cipher {
        private val roundKeys = expandKey256(key)
        private val reg = iv.copyOf(16)

        override fun process(input: ByteArray): ByteArray {
            val out = ByteArray(input.size)
            val blockOut = ByteArray(16)
            for (i in input.indices) {
                encryptBlock(reg, blockOut)
                val inByte = input[i]
                val outByte = ((inByte.toInt() xor blockOut[0].toInt()) and 0xFF).toByte()
                out[i] = outByte
                System.arraycopy(reg, 1, reg, 0, 15)
                reg[15] = if (encrypt) outByte else inByte
            }
            return out
        }

        private fun expandKey256(key: ByteArray): IntArray {
            val w = IntArray(60)
            for (i in 0 until 8) {
                w[i] = ((key[4 * i].toInt() and 0xFF) shl 24) or
                    ((key[4 * i + 1].toInt() and 0xFF) shl 16) or
                    ((key[4 * i + 2].toInt() and 0xFF) shl 8) or
                    (key[4 * i + 3].toInt() and 0xFF)
            }
            for (i in 8 until 60) {
                var temp = w[i - 1]
                if (i % 8 == 0) {
                    temp = subWord(rotWord(temp)) xor (RCON[i / 8] shl 24)
                } else if (i % 8 == 4) {
                    temp = subWord(temp)
                }
                w[i] = w[i - 8] xor temp
            }
            return w
        }

        private fun rotWord(word: Int): Int = (word shl 8) or (word ushr 24)

        private fun subWord(word: Int): Int =
            (SBOX[(word ushr 24) and 0xFF] shl 24) or
                (SBOX[(word ushr 16) and 0xFF] shl 16) or
                (SBOX[(word ushr 8) and 0xFF] shl 8) or
                SBOX[word and 0xFF]

        private fun encryptBlock(input: ByteArray, output: ByteArray) {
            var s0 = getIntBE(input, 0) xor roundKeys[0]
            var s1 = getIntBE(input, 4) xor roundKeys[1]
            var s2 = getIntBE(input, 8) xor roundKeys[2]
            var s3 = getIntBE(input, 12) xor roundKeys[3]

            var kIdx = 4
            for (round in 1..13) {
                val t0 = T0[(s0 ushr 24) and 0xFF] xor T1[(s1 ushr 16) and 0xFF] xor T2[(s2 ushr 8) and 0xFF] xor T3[s3 and 0xFF] xor roundKeys[kIdx++]
                val t1 = T0[(s1 ushr 24) and 0xFF] xor T1[(s2 ushr 16) and 0xFF] xor T2[(s3 ushr 8) and 0xFF] xor T3[s0 and 0xFF] xor roundKeys[kIdx++]
                val t2 = T0[(s2 ushr 24) and 0xFF] xor T1[(s3 ushr 16) and 0xFF] xor T2[(s0 ushr 8) and 0xFF] xor T3[s1 and 0xFF] xor roundKeys[kIdx++]
                val t3 = T0[(s3 ushr 24) and 0xFF] xor T1[(s0 ushr 16) and 0xFF] xor T2[(s1 ushr 8) and 0xFF] xor T3[s2 and 0xFF] xor roundKeys[kIdx++]
                s0 = t0; s1 = t1; s2 = t2; s3 = t3
            }

            putIntBE(
                output, 0,
                ((SBOX[(s0 ushr 24) and 0xFF] shl 24) or
                    (SBOX[(s1 ushr 16) and 0xFF] shl 16) or
                    (SBOX[(s2 ushr 8) and 0xFF] shl 8) or
                    SBOX[s3 and 0xFF]) xor roundKeys[kIdx++]
            )
            putIntBE(
                output, 4,
                ((SBOX[(s1 ushr 24) and 0xFF] shl 24) or
                    (SBOX[(s2 ushr 16) and 0xFF] shl 16) or
                    (SBOX[(s3 ushr 8) and 0xFF] shl 8) or
                    SBOX[s0 and 0xFF]) xor roundKeys[kIdx++]
            )
            putIntBE(
                output, 8,
                ((SBOX[(s2 ushr 24) and 0xFF] shl 24) or
                    (SBOX[(s3 ushr 16) and 0xFF] shl 16) or
                    (SBOX[(s0 ushr 8) and 0xFF] shl 8) or
                    SBOX[s1 and 0xFF]) xor roundKeys[kIdx++]
            )
            putIntBE(
                output, 12,
                ((SBOX[(s3 ushr 24) and 0xFF] shl 24) or
                    (SBOX[(s0 ushr 16) and 0xFF] shl 16) or
                    (SBOX[(s1 ushr 8) and 0xFF] shl 8) or
                    SBOX[s2 and 0xFF]) xor roundKeys[kIdx]
            )
        }

        private fun getIntBE(b: ByteArray, off: Int): Int =
            ((b[off].toInt() and 0xFF) shl 24) or
                ((b[off + 1].toInt() and 0xFF) shl 16) or
                ((b[off + 2].toInt() and 0xFF) shl 8) or
                (b[off + 3].toInt() and 0xFF)

        private fun putIntBE(b: ByteArray, off: Int, v: Int) {
            b[off] = (v ushr 24).toByte()
            b[off + 1] = (v ushr 16).toByte()
            b[off + 2] = (v ushr 8).toByte()
            b[off + 3] = v.toByte()
        }

        companion object {
            private val RCON = intArrayOf(0x00, 0x01, 0x02, 0x04, 0x08, 0x10, 0x20, 0x40, 0x80)
            private val SBOX = intArrayOf(
                0x63, 0x7c, 0x77, 0x7b, 0xf2, 0x6b, 0x6f, 0xc5, 0x30, 0x01, 0x67, 0x2b, 0xfe, 0xd7, 0xab, 0x76,
                0xca, 0x82, 0xc9, 0x7d, 0xfa, 0x59, 0x47, 0xf0, 0xad, 0xd4, 0xa2, 0xaf, 0x9c, 0xa4, 0x72, 0xc0,
                0xb7, 0xfd, 0x93, 0x26, 0x36, 0x3f, 0xf7, 0xcc, 0x34, 0xa5, 0xe5, 0xf1, 0x71, 0xd8, 0x31, 0x15,
                0x04, 0xc7, 0x23, 0xc3, 0x18, 0x96, 0x05, 0x9a, 0x07, 0x12, 0x80, 0xe2, 0xeb, 0x27, 0xb2, 0x75,
                0x09, 0x83, 0x2c, 0x1a, 0x1b, 0x6e, 0x5a, 0xa0, 0x52, 0x3b, 0xd6, 0xb3, 0x29, 0xe3, 0x2f, 0x84,
                0x53, 0xd1, 0x00, 0xed, 0x20, 0xfc, 0xb1, 0x5b, 0x6a, 0xcb, 0xbe, 0x39, 0x4a, 0x4c, 0x58, 0xcf,
                0xd0, 0xef, 0xaa, 0xfb, 0x43, 0x4d, 0x33, 0x85, 0x45, 0xf9, 0x02, 0x7f, 0x50, 0x3c, 0x9f, 0xa8,
                0x51, 0xa3, 0x40, 0x8f, 0x92, 0x9d, 0x38, 0xf5, 0xbc, 0xb6, 0xda, 0x21, 0x10, 0xff, 0xf3, 0xd2,
                0xcd, 0x0c, 0x13, 0xec, 0x5f, 0x97, 0x44, 0x17, 0xc4, 0xa7, 0x7e, 0x3d, 0x64, 0x5d, 0x19, 0x73,
                0x60, 0x81, 0x4f, 0xdc, 0x22, 0x2a, 0x90, 0x88, 0x46, 0xee, 0xb8, 0x14, 0xde, 0x5e, 0x0b, 0xdb,
                0xe0, 0x32, 0x3a, 0x0a, 0x49, 0x06, 0x24, 0x5c, 0xc2, 0xd3, 0xac, 0x62, 0x91, 0x95, 0xe4, 0x79,
                0xe7, 0xc8, 0x37, 0x6d, 0x8d, 0xd5, 0x4e, 0xa9, 0x6c, 0x56, 0xf4, 0xea, 0x65, 0x7a, 0xae, 0x08,
                0xba, 0x78, 0x25, 0x2e, 0x1c, 0xa6, 0xb4, 0xc6, 0xe8, 0xdd, 0x74, 0x1f, 0x4b, 0xbd, 0x8b, 0x8a,
                0x70, 0x3e, 0xb5, 0x66, 0x48, 0x03, 0xf6, 0x0e, 0x61, 0x35, 0x57, 0xb9, 0x86, 0xc1, 0x1d, 0x9e,
                0xe1, 0xf8, 0x98, 0x11, 0x69, 0xd9, 0x8e, 0x94, 0x9b, 0x1e, 0x87, 0xe9, 0xce, 0x55, 0x28, 0xdf,
                0x8c, 0xa1, 0x89, 0x0d, 0xbf, 0xe6, 0x42, 0x68, 0x41, 0x99, 0x2d, 0x0f, 0xb0, 0x54, 0xbb, 0x16
            )

            private fun xtime(a: Int): Int = ((a shl 1) xor (if ((a and 0x80) != 0) 0x1b else 0)) and 0xFF

            private val T0 = IntArray(256) { i ->
                val s = SBOX[i]
                val s2 = xtime(s)
                val s3 = s2 xor s
                (s2 shl 24) or (s shl 16) or (s shl 8) or s3
            }
            private val T1 = IntArray(256) { i -> (T0[i] ushr 8) or (T0[i] shl 24) }
            private val T2 = IntArray(256) { i -> (T0[i] ushr 16) or (T0[i] shl 16) }
            private val T3 = IntArray(256) { i -> (T0[i] ushr 24) or (T0[i] shl 8) }
        }
    }
}

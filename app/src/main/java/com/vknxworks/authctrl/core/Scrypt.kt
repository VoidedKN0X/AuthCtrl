package com.vknxworks.authctrl.core

import java.security.MessageDigest

/**
 * scrypt (RFC 7914), the password key derivation of the Aegis vault format. Written here in plain Kotlin
 * (no extra library) and checked against the RFC's test vectors.
 *
 * Memory use is 128 * r * n bytes: 32 MiB for the vault's n = 2^15, r = 8.
 */
object Scrypt {
    fun derive(password: ByteArray, salt: ByteArray, n: Int, r: Int, p: Int, length: Int): ByteArray {
        require(n > 1 && (n and (n - 1)) == 0) { "n must be a power of two above 1" }
        require(r in 1..64 && p in 1..64) { "Unsupported r or p" }
        require(n.toLong() * r * 128 <= MAX_MEMORY) { "These scrypt parameters need too much memory" }
        require(length in 1..1024)
        val blockBytes = 128 * r
        val b = Pbkdf2Sha256.derive(password, salt, 1, p * blockBytes)
        val x = IntArray(32 * r)
        val y = IntArray(32 * r)
        val v = IntArray(32 * r * n)
        val t = IntArray(16)
        for (i in 0 until p) {
            val off = i * blockBytes
            for (k in 0 until 32 * r) x[k] = leInt(b, off + 4 * k)
            for (j in 0 until n) {
                System.arraycopy(x, 0, v, j * 32 * r, 32 * r)
                blockMix(x, y, r, t)
            }
            for (j in 0 until n) {
                val idx = x[(2 * r - 1) * 16] and (n - 1)
                val base = idx * 32 * r
                for (k in 0 until 32 * r) x[k] = x[k] xor v[base + k]
                blockMix(x, y, r, t)
            }
            for (k in 0 until 32 * r) putLeInt(b, off + 4 * k, x[k])
        }
        v.fill(0)
        x.fill(0)
        y.fill(0)
        val out = Pbkdf2Sha256.derive(password, b, 1, length)
        b.fill(0)
        return out
    }

    /** Biggest working memory accepted (bytes), so a hostile file can't ask for gigabytes. */
    const val MAX_MEMORY = 256L * 1024 * 1024

    /** BlockMix with Salsa20/8 on [b] (2r blocks of 16 words), in place; [y] is scratch. */
    private fun blockMix(b: IntArray, y: IntArray, r: Int, t: IntArray) {
        System.arraycopy(b, (2 * r - 1) * 16, t, 0, 16)
        for (i in 0 until 2 * r) {
            for (k in 0 until 16) t[k] = t[k] xor b[i * 16 + k]
            salsa8(t)
            // Even blocks go to the first half, odd blocks to the second.
            val dest = if (i % 2 == 0) (i / 2) * 16 else (r + i / 2) * 16
            System.arraycopy(t, 0, y, dest, 16)
        }
        System.arraycopy(y, 0, b, 0, 32 * r)
    }

    private fun salsa8(b: IntArray) {
        var x0 = b[0]; var x1 = b[1]; var x2 = b[2]; var x3 = b[3]
        var x4 = b[4]; var x5 = b[5]; var x6 = b[6]; var x7 = b[7]
        var x8 = b[8]; var x9 = b[9]; var x10 = b[10]; var x11 = b[11]
        var x12 = b[12]; var x13 = b[13]; var x14 = b[14]; var x15 = b[15]
        for (i in 0 until 4) {
            x4 = x4 xor (x0 + x12).rotateLeft(7); x8 = x8 xor (x4 + x0).rotateLeft(9)
            x12 = x12 xor (x8 + x4).rotateLeft(13); x0 = x0 xor (x12 + x8).rotateLeft(18)
            x9 = x9 xor (x5 + x1).rotateLeft(7); x13 = x13 xor (x9 + x5).rotateLeft(9)
            x1 = x1 xor (x13 + x9).rotateLeft(13); x5 = x5 xor (x1 + x13).rotateLeft(18)
            x14 = x14 xor (x10 + x6).rotateLeft(7); x2 = x2 xor (x14 + x10).rotateLeft(9)
            x6 = x6 xor (x2 + x14).rotateLeft(13); x10 = x10 xor (x6 + x2).rotateLeft(18)
            x3 = x3 xor (x15 + x11).rotateLeft(7); x7 = x7 xor (x3 + x15).rotateLeft(9)
            x11 = x11 xor (x7 + x3).rotateLeft(13); x15 = x15 xor (x11 + x7).rotateLeft(18)
            x1 = x1 xor (x0 + x3).rotateLeft(7); x2 = x2 xor (x1 + x0).rotateLeft(9)
            x3 = x3 xor (x2 + x1).rotateLeft(13); x0 = x0 xor (x3 + x2).rotateLeft(18)
            x6 = x6 xor (x5 + x4).rotateLeft(7); x7 = x7 xor (x6 + x5).rotateLeft(9)
            x4 = x4 xor (x7 + x6).rotateLeft(13); x5 = x5 xor (x4 + x7).rotateLeft(18)
            x11 = x11 xor (x10 + x9).rotateLeft(7); x8 = x8 xor (x11 + x10).rotateLeft(9)
            x9 = x9 xor (x8 + x11).rotateLeft(13); x10 = x10 xor (x9 + x8).rotateLeft(18)
            x12 = x12 xor (x15 + x14).rotateLeft(7); x13 = x13 xor (x12 + x15).rotateLeft(9)
            x14 = x14 xor (x13 + x12).rotateLeft(13); x15 = x15 xor (x14 + x13).rotateLeft(18)
        }
        b[0] += x0; b[1] += x1; b[2] += x2; b[3] += x3
        b[4] += x4; b[5] += x5; b[6] += x6; b[7] += x7
        b[8] += x8; b[9] += x9; b[10] += x10; b[11] += x11
        b[12] += x12; b[13] += x13; b[14] += x14; b[15] += x15
    }

    private fun leInt(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun putLeInt(b: ByteArray, o: Int, v: Int) {
        b[o] = v.toByte(); b[o + 1] = (v ushr 8).toByte(); b[o + 2] = (v ushr 16).toByte(); b[o + 3] = (v ushr 24).toByte()
    }
}

/**
 * HMAC-SHA256 and PBKDF2-HMAC-SHA256 on raw bytes. Written out because javax.crypto refuses an empty key
 * (RFC 7914's first vector uses an empty password) and PBEKeySpec only takes characters.
 */
object Pbkdf2Sha256 {
    fun hmac(key: ByteArray, data: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        val k = if (key.size > 64) md.digest(key) else key
        val ipad = ByteArray(64) { 0x36 }
        val opad = ByteArray(64) { 0x5c }
        for (i in k.indices) {
            ipad[i] = (ipad[i].toInt() xor k[i].toInt()).toByte()
            opad[i] = (opad[i].toInt() xor k[i].toInt()).toByte()
        }
        md.reset()
        md.update(ipad)
        val inner = md.digest(data)
        md.update(opad)
        return md.digest(inner)
    }

    fun derive(password: ByteArray, salt: ByteArray, iterations: Int, length: Int): ByteArray {
        val out = ByteArray(length)
        var block = 1
        var pos = 0
        while (pos < length) {
            var u = hmac(password, salt + byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte()))
            val t = u.copyOf()
            for (i in 1 until iterations) {
                u = hmac(password, u)
                for (k in t.indices) t[k] = (t[k].toInt() xor u[k].toInt()).toByte()
            }
            val n = minOf(t.size, length - pos)
            System.arraycopy(t, 0, out, pos, n)
            pos += n
            block++
        }
        return out
    }
}

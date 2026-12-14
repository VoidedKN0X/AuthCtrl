package com.vknxworks.authctrl.core

/**
 * BLAKE2b (RFC 7693) and Argon2id (RFC 9106, version 0x13), written from the RFCs in plain Kotlin so no
 * crypto library is needed. Used only to open the encrypted exports of Proton Authenticator and Stratum
 * (Authenticator Pro), which derive their key with Argon2id. Checked in the unit tests against the RFC test
 * vectors and against real encrypted export files.
 */
object Blake2b {
    private val IV = longArrayOf(
        0x6a09e667f3bcc908L, -0x4498517a7b3558c5L, 0x3c6ef372fe94f82bL, -0x5ab00ac5a0e2c90fL,
        0x510e527fade682d1L, -0x64fa9773d4c193e1L, 0x1f83d9abfb41bd6bL, 0x5be0cd19137e2179L,
    )

    private val SIGMA = arrayOf(
        intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
        intArrayOf(14, 10, 4, 8, 9, 15, 13, 6, 1, 12, 0, 2, 11, 7, 5, 3),
        intArrayOf(11, 8, 12, 0, 5, 2, 15, 13, 10, 14, 3, 6, 7, 1, 9, 4),
        intArrayOf(7, 9, 3, 1, 13, 12, 11, 14, 2, 6, 5, 10, 4, 0, 15, 8),
        intArrayOf(9, 0, 5, 7, 2, 4, 10, 15, 14, 1, 11, 12, 6, 8, 3, 13),
        intArrayOf(2, 12, 6, 10, 0, 11, 8, 3, 4, 13, 7, 5, 15, 14, 1, 9),
        intArrayOf(12, 5, 1, 15, 14, 13, 4, 10, 0, 7, 6, 3, 9, 2, 8, 11),
        intArrayOf(13, 11, 7, 14, 12, 1, 3, 9, 5, 0, 15, 4, 8, 6, 2, 10),
        intArrayOf(6, 15, 14, 9, 11, 3, 0, 8, 12, 2, 13, 7, 1, 4, 10, 5),
        intArrayOf(10, 2, 8, 4, 7, 6, 1, 5, 15, 11, 9, 14, 3, 12, 13, 0),
    )

    /** BLAKE2b of [data] with an output of [outLen] bytes (1 to 64), no key. */
    fun hash(data: ByteArray, outLen: Int = 64): ByteArray {
        require(outLen in 1..64)
        val h = IV.copyOf()
        h[0] = h[0] xor (0x01010000L or outLen.toLong())
        val m = LongArray(16)
        val v = LongArray(16)
        var offset = 0
        var counter = 0L
        // Every full block except the last one is compressed as "not final".
        while (data.size - offset > 128) {
            counter += 128
            load(data, offset, 128, m)
            compress(h, m, v, counter, false)
            offset += 128
        }
        val rest = data.size - offset
        counter += rest
        load(data, offset, rest, m)
        compress(h, m, v, counter, true)
        val out = ByteArray(64)
        for (i in 0 until 8) for (b in 0 until 8) out[i * 8 + b] = (h[i] ushr (8 * b)).toByte()
        return out.copyOf(outLen)
    }

    private fun load(data: ByteArray, offset: Int, len: Int, m: LongArray) {
        m.fill(0L)
        for (i in 0 until len) {
            val w = i / 8
            m[w] = m[w] or ((data[offset + i].toLong() and 0xFF) shl (8 * (i % 8)))
        }
    }

    private fun compress(h: LongArray, m: LongArray, v: LongArray, counter: Long, last: Boolean) {
        for (i in 0 until 8) { v[i] = h[i]; v[i + 8] = IV[i] }
        v[12] = v[12] xor counter
        if (last) v[14] = v[14].inv()
        for (r in 0 until 12) {
            val s = SIGMA[r % 10]
            g(v, 0, 4, 8, 12, m[s[0]], m[s[1]])
            g(v, 1, 5, 9, 13, m[s[2]], m[s[3]])
            g(v, 2, 6, 10, 14, m[s[4]], m[s[5]])
            g(v, 3, 7, 11, 15, m[s[6]], m[s[7]])
            g(v, 0, 5, 10, 15, m[s[8]], m[s[9]])
            g(v, 1, 6, 11, 12, m[s[10]], m[s[11]])
            g(v, 2, 7, 8, 13, m[s[12]], m[s[13]])
            g(v, 3, 4, 9, 14, m[s[14]], m[s[15]])
        }
        for (i in 0 until 8) h[i] = h[i] xor v[i] xor v[i + 8]
    }

    private fun g(v: LongArray, a: Int, b: Int, c: Int, d: Int, x: Long, y: Long) {
        v[a] = v[a] + v[b] + x
        v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 32)
        v[c] = v[c] + v[d]
        v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 24)
        v[a] = v[a] + v[b] + y
        v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 16)
        v[c] = v[c] + v[d]
        v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 63)
    }
}

object Argon2id {
    private const val VERSION = 0x13
    private const val TYPE_ID = 2
    private const val WORDS = 128 // 64-bit words in a 1 KiB block

    /**
     * The Argon2id tag of [password] and [salt]: [iterations] passes over [memoryKiB] KiB in [parallelism]
     * lanes, [length] bytes out. [secret] and [ad] are the optional key and associated data of RFC 9106.
     * Needs [memoryKiB] KiB of memory; slow on purpose, call it off the main thread.
     */
    fun hash(
        password: ByteArray,
        salt: ByteArray,
        iterations: Int,
        memoryKiB: Int,
        parallelism: Int,
        length: Int,
        secret: ByteArray = ByteArray(0),
        ad: ByteArray = ByteArray(0),
    ): ByteArray {
        require(iterations >= 1 && parallelism >= 1 && length >= 4)
        require(memoryKiB >= 8 * parallelism && memoryKiB <= 1 shl 20) { "Unsupported Argon2 memory size" }
        val h0Input = java.io.ByteArrayOutputStream()
        fun le32(v: Int) { h0Input.write(v); h0Input.write(v ushr 8); h0Input.write(v ushr 16); h0Input.write(v ushr 24) }
        le32(parallelism); le32(length); le32(memoryKiB); le32(iterations); le32(VERSION); le32(TYPE_ID)
        le32(password.size); h0Input.write(password)
        le32(salt.size); h0Input.write(salt)
        le32(secret.size); h0Input.write(secret)
        le32(ad.size); h0Input.write(ad)
        val h0 = Blake2b.hash(h0Input.toByteArray(), 64)

        val segment = memoryKiB / (4 * parallelism)
        val laneLength = segment * 4
        val blocks = laneLength * parallelism
        val mem = LongArray(blocks * WORDS)

        for (lane in 0 until parallelism) {
            for (j in 0..1) {
                val seed = h0 + le32Bytes(j) + le32Bytes(lane)
                val b = hPrime(seed, 1024)
                bytesToWords(b, mem, (lane * laneLength + j) * WORDS)
            }
        }

        val prev = LongArray(WORDS)
        val ref = LongArray(WORDS)
        val r = LongArray(WORDS)
        val tmp = LongArray(WORDS)
        val zero = LongArray(WORDS)
        val input = LongArray(WORDS)
        val address = LongArray(WORDS)

        for (pass in 0 until iterations) {
            for (slice in 0 until 4) {
                for (lane in 0 until parallelism) {
                    val independent = pass == 0 && slice < 2
                    if (independent) {
                        input.fill(0L)
                        input[0] = pass.toLong(); input[1] = lane.toLong(); input[2] = slice.toLong()
                        input[3] = blocks.toLong(); input[4] = iterations.toLong(); input[5] = TYPE_ID.toLong()
                    }
                    val start = if (pass == 0 && slice == 0) 2 else 0
                    if (independent && start == 2) nextAddresses(input, address, zero, r, tmp)
                    var curr = lane * laneLength + slice * segment + start
                    for (index in start until segment) {
                        val prevIndex = if (curr % laneLength == 0) curr + laneLength - 1 else curr - 1
                        val pseudo: Long = if (independent) {
                            if (index % WORDS == 0) nextAddresses(input, address, zero, r, tmp)
                            address[index % WORDS]
                        } else {
                            mem[prevIndex * WORDS]
                        }
                        var refLane = ((pseudo ushr 32) % parallelism).toInt()
                        if (pass == 0 && slice == 0) refLane = lane
                        val sameLane = refLane == lane
                        val area: Long = if (pass == 0) {
                            if (sameLane) (slice * segment + index - 1).toLong()
                            else (slice * segment + if (index == 0) -1 else 0).toLong()
                        } else {
                            if (sameLane) (laneLength - segment + index - 1).toLong()
                            else (laneLength - segment + if (index == 0) -1 else 0).toLong()
                        }
                        val j1 = pseudo and 0xFFFFFFFFL
                        val x = (j1 * j1) ushr 32
                        val y = (area * x) ushr 32
                        val rel = area - 1 - y
                        val startPos = if (pass != 0 && slice != 3) ((slice + 1) * segment).toLong() else 0L
                        val refIndex = ((startPos + rel) % laneLength).toInt()
                        val refBlock = refLane * laneLength + refIndex

                        System.arraycopy(mem, prevIndex * WORDS, prev, 0, WORDS)
                        System.arraycopy(mem, refBlock * WORDS, ref, 0, WORDS)
                        val withXor = pass != 0
                        fillBlock(prev, ref, mem, curr * WORDS, withXor, r, tmp)
                        curr++
                    }
                }
            }
        }

        val last = LongArray(WORDS)
        System.arraycopy(mem, (laneLength - 1) * WORDS, last, 0, WORDS)
        for (lane in 1 until parallelism) {
            val off = (lane * laneLength + laneLength - 1) * WORDS
            for (k in 0 until WORDS) last[k] = last[k] xor mem[off + k]
        }
        mem.fill(0L)
        val out = ByteArray(1024)
        for (k in 0 until WORDS) for (b in 0 until 8) out[k * 8 + b] = (last[k] ushr (8 * b)).toByte()
        return hPrime(out, length)
    }

    private fun nextAddresses(input: LongArray, address: LongArray, zero: LongArray, r: LongArray, tmp: LongArray) {
        input[6]++
        val first = LongArray(WORDS)
        fillBlock(zero, input, first, 0, false, r, tmp)
        fillBlock(zero, first, address, 0, false, r, tmp)
    }

    /** next[off..] = G(prev, ref) (xor the old next[off..] too when [withXor]). */
    private fun fillBlock(prev: LongArray, ref: LongArray, next: LongArray, off: Int, withXor: Boolean, r: LongArray, tmp: LongArray) {
        for (k in 0 until WORDS) {
            r[k] = prev[k] xor ref[k]
            tmp[k] = if (withXor) r[k] xor next[off + k] else r[k]
        }
        for (i in 0 until 8) {
            val o = 16 * i
            round(r, o, o + 1, o + 2, o + 3, o + 4, o + 5, o + 6, o + 7, o + 8, o + 9, o + 10, o + 11, o + 12, o + 13, o + 14, o + 15)
        }
        for (i in 0 until 8) {
            val o = 2 * i
            round(r, o, o + 1, o + 16, o + 17, o + 32, o + 33, o + 48, o + 49, o + 64, o + 65, o + 80, o + 81, o + 96, o + 97, o + 112, o + 113)
        }
        for (k in 0 until WORDS) next[off + k] = tmp[k] xor r[k]
    }

    private fun round(
        v: LongArray, v0: Int, v1: Int, v2: Int, v3: Int, v4: Int, v5: Int, v6: Int, v7: Int,
        v8: Int, v9: Int, v10: Int, v11: Int, v12: Int, v13: Int, v14: Int, v15: Int,
    ) {
        gb(v, v0, v4, v8, v12); gb(v, v1, v5, v9, v13); gb(v, v2, v6, v10, v14); gb(v, v3, v7, v11, v15)
        gb(v, v0, v5, v10, v15); gb(v, v1, v6, v11, v12); gb(v, v2, v7, v8, v13); gb(v, v3, v4, v9, v14)
    }

    private fun fBlaMka(x: Long, y: Long): Long = x + y + 2 * ((x and 0xFFFFFFFFL) * (y and 0xFFFFFFFFL))

    private fun gb(v: LongArray, a: Int, b: Int, c: Int, d: Int) {
        v[a] = fBlaMka(v[a], v[b]); v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 32)
        v[c] = fBlaMka(v[c], v[d]); v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 24)
        v[a] = fBlaMka(v[a], v[b]); v[d] = java.lang.Long.rotateRight(v[d] xor v[a], 16)
        v[c] = fBlaMka(v[c], v[d]); v[b] = java.lang.Long.rotateRight(v[b] xor v[c], 63)
    }

    /** The variable-length hash H' of RFC 9106. */
    private fun hPrime(x: ByteArray, len: Int): ByteArray {
        val input = le32Bytes(len) + x
        if (len <= 64) return Blake2b.hash(input, len)
        val out = ByteArray(len)
        var v = Blake2b.hash(input, 64)
        System.arraycopy(v, 0, out, 0, 32)
        var pos = 32
        while (len - pos > 64) {
            v = Blake2b.hash(v, 64)
            System.arraycopy(v, 0, out, pos, 32)
            pos += 32
        }
        v = Blake2b.hash(v, len - pos)
        System.arraycopy(v, 0, out, pos, len - pos)
        return out
    }

    private fun le32Bytes(v: Int) = byteArrayOf(v.toByte(), (v ushr 8).toByte(), (v ushr 16).toByte(), (v ushr 24).toByte())

    private fun bytesToWords(b: ByteArray, mem: LongArray, off: Int) {
        for (k in 0 until WORDS) {
            var w = 0L
            for (i in 0 until 8) w = w or ((b[k * 8 + i].toLong() and 0xFF) shl (8 * i))
            mem[off + k] = w
        }
    }
}

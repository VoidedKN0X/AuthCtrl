package com.vknxworks.authctrl.data.vault

import android.content.SharedPreferences
import com.vknxworks.authctrl.core.AegisFormat
import com.vknxworks.authctrl.core.Group
import com.vknxworks.authctrl.core.VaultContent
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.AlgorithmParameters
import java.security.Key
import java.security.Provider
import java.security.SecureRandom
import java.security.spec.AlgorithmParameterSpec
import javax.crypto.Cipher
import javax.crypto.CipherSpi
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locking wipes the key at any moment, also while something is being saved. The file must open with the password after
 * that, with either the old or the new contents, and a change that wasn't saved must say so.
 */
class VaultStoreTest {
    private val dir: File = Files.createTempDirectory("vault").toFile()

    /** Called whenever the vault asks where its folder is: right before a file is written there. */
    private var beforeWriting: () -> Unit = {}
    private val file = object : File(dir, VaultStore.FILE_NAME) {
        override fun getParentFile(): File? { beforeWriting(); return super.getParentFile() }
    }
    private val prefs = MemoryPrefs()
    private fun store() = VaultStore(file, prefs) { 1 }
    private val password get() = "made-up password".toCharArray()
    private val other get() = "another password".toCharArray()

    @After fun cleanUp() { dir.deleteRecursively() }

    private fun with(vararg names: String) = VaultContent(groups = names.map { Group("id-$it", it) })
    private val VaultStore.names get() = content.value.groups.map { it.name }
    private suspend fun VaultStore.add(name: String) = update { it.copy(groups = it.groups + Group("id-$name", name)) }

    /** What a new start finds, or null when the password doesn't open it. */
    private suspend fun found(password: CharArray = this.password): List<String>? =
        store().let { s -> if (s.unlockWithPassword(password) == VaultStore.Result.Ok) s.names else null }

    private suspend fun made(vararg names: String) = store().also { s -> s.create(password); names.forEach { s.add(it) } }

    @Test
    fun lockedWhileAChangeIsMadeOrWritten() = runBlocking {
        val s = made("a")
        val before = file.readBytes()
        // While the change is worked out.
        assertTrue(runCatching { s.update { s.close(); it.copy(groups = it.groups + Group("b", "b")) } }.isFailure)
        assertArrayEquals(before, file.readBytes())
        assertEquals(listOf("a"), found())
        // After it was encrypted, before it is written.
        assertEquals(VaultStore.Result.Ok, s.unlockWithPassword(password))
        beforeWriting = { beforeWriting = {}; s.close() }
        assertTrue(runCatching { s.add("b") }.isFailure)
        assertArrayEquals(before, file.readBytes())
        assertEquals(emptyList<String>(), s.names)
        // Opened again meanwhile: what was worked out before that still isn't saved.
        assertEquals(VaultStore.Result.Ok, s.unlockWithPassword(password))
        assertTrue(runCatching { s.update { s.close(); runBlocking { s.unlockWithPassword(password) }; it.copy(groups = emptyList()) } }.isFailure)
        assertEquals(listOf("a"), s.names)
        s.add("c")
        assertEquals(listOf("a", "c"), found())
        assertEquals(listOf(VaultStore.FILE_NAME), dir.list()!!.toList())
    }

    @Test
    fun lockedWhileThePasswordChanges() = runBlocking {
        val s = made("a")
        val before = file.readBytes()
        beforeWriting = { beforeWriting = {}; s.close() }
        assertFalse(runCatching { s.changePassword(other) }.getOrDefault(false))
        assertArrayEquals(before, file.readBytes())
        assertNull(found(other))
        // The slots in memory are the old ones too: the next save must not bring the new password after all.
        assertEquals(VaultStore.Result.Ok, s.unlockWithPassword(password))
        s.add("b")
        assertEquals(listOf("a", "b"), found())
        assertNull(found(other))
        // Not locked: it changes.
        assertTrue(s.changePassword(other))
        assertEquals(listOf("a", "b"), found(other))
        assertNull(found())
    }

    /** Locking at every tenth of the time a password change takes, most of it the slow part with the key in use. */
    @Test
    fun lockedAtAnyMomentOfAPasswordChange() = runBlocking {
        var s = made("a")
        var now = password
        val start = System.nanoTime()
        assertTrue(s.changePassword(now))
        val takes = System.nanoTime() - start
        var next = other
        for (tenth in 0..14) {
            val locking = Thread { Thread.sleep(takes * tenth / 10 / 1_000_000); s.close() }.apply { start() }
            val saved = runCatching { s.changePassword(next) }.getOrDefault(false)
            locking.join()
            val works = if (saved) next else now
            assertEquals("after $tenth tenths", listOf("a"), found(works))
            if (saved) next = now.also { now = next }
            s = store().also { assertEquals(VaultStore.Result.Ok, it.unlockWithPassword(now)) }
        }
    }

    @Test
    fun lockedWhileTheFingerprintIsTurnedOn() = runBlocking {
        val s = made("a")
        val before = file.readBytes()
        // The phone's part uses the key after the vault was locked.
        assertFalse(s.finishBiometricEnrol(cipher(Cipher.ENCRYPT_MODE, ByteArray(12)) { s.close() }))
        assertArrayEquals(before, file.readBytes())
        assertFalse(s.biometricEnabled)
        assertEquals(VaultStore.Result.Ok, s.unlockWithPassword(password))
        s.add("b")
        assertEquals(1, AegisFormat.parseFile(file.readText()).slots!!.size)
        assertTrue(s.finishBiometricEnrol(cipher(Cipher.ENCRYPT_MODE, ByteArray(12))))
        assertTrue(s.biometricEnabled)
        assertTrue(s.checkBiometric(cipher(Cipher.DECRYPT_MODE, ByteArray(12))))
        s.close()
        assertFalse(s.checkBiometric(cipher(Cipher.DECRYPT_MODE, ByteArray(12))))
        val again = store()
        assertEquals(VaultStore.Result.Ok, again.unlockWithBiometric(cipher(Cipher.DECRYPT_MODE, ByteArray(12))))
        assertEquals(listOf("a", "b"), again.names)
        again.disableBiometric()
        assertFalse(again.biometricEnabled)
        assertEquals(1, AegisFormat.parseFile(file.readText()).slots!!.size)
        assertEquals(listOf("a", "b"), found())
    }

    /** One thread saves, another locks, at least a thousand times, each time at another moment. A slow computer may need longer to see both ends often enough. */
    @Test
    fun aThousandChangesWithLockingAtTheSameTime() = runBlocking {
        val s = made("0")
        assertTrue(s.finishBiometricEnrol(cipher(Cipher.ENCRYPT_MODE, ByteArray(12))))
        val key = checkNotNull(AegisFormat.unlockWithPassword(AegisFormat.parseFile(file.readText()), password))
        // A list that takes a while to encrypt.
        s.update { with("0", *Array(400) { "group number $it" }) }
        var started = System.nanoTime()
        repeat(20) { s.update { it } }
        val takes = (System.nanoTime() - started) / 20
        var last = "0"
        var saved = 0
        var refused = 0
        var round = 0
        val end = System.nanoTime() + 60_000_000_000
        while (round < 1000 || (saved <= 50 || refused <= 50) && System.nanoTime() < end) {
            round++
            val go = java.util.concurrent.CountDownLatch(1)
            val locking = Thread {
                go.await()
                val until = System.nanoTime() + takes * (round % 100) / (if (round <= 1000) 80 else 20)
                while (System.nanoTime() < until) Unit
                s.close()
            }.apply { start() }
            go.countDown()
            val ok = runCatching { s.update { v -> v.copy(groups = listOf(Group("n", "$round")) + v.groups.drop(1)) } }.isSuccess
            locking.join()
            if (ok) { last = "$round"; saved++ } else refused++
            val content = runCatching { AegisFormat.decrypt(AegisFormat.parseFile(file.readText()), key) }.getOrNull()
            assertNotNull("round $round: the file doesn't open any more", content)
            assertEquals("round $round", last, content!!.groups.first().name)
            assertEquals("round $round", 401, content.groups.size)
            assertEquals(VaultStore.Result.Ok, s.unlockWithBiometric(cipher(Cipher.DECRYPT_MODE, ByteArray(12))))
        }
        println("saved $saved, refused $refused")
        assertTrue("saved $saved, refused $refused", saved > 50 && refused > 50)
    }

    /** What is exported or checked while the vault locks is whole, or nothing. */
    @Test
    fun exportsWithLockingAtTheSameTime() = runBlocking {
        val s = made()
        assertTrue(s.finishBiometricEnrol(cipher(Cipher.ENCRYPT_MODE, ByteArray(12))))
        val key = checkNotNull(AegisFormat.unlockWithPassword(AegisFormat.parseFile(file.readText()), password))
        s.update { with(*Array(400) { "group number $it" }) }
        val backup = checkNotNull(s.exportEncrypted())
        repeat(1000) { round ->
            val locking = Thread { val until = System.nanoTime() + round * 1_000L; while (System.nanoTime() < until) Thread.onSpinWait(); s.close() }.apply { start() }
            val locked = s.exportEncrypted()
            val plain = s.exportPlain()
            locking.join()
            if (locked != null) assertEquals("round $round", 400, AegisFormat.decrypt(AegisFormat.parseFile(locked), key).groups.size)
            if (plain != null) assertEquals("round $round", 400, AegisFormat.decrypt(AegisFormat.parseFile(plain), key).groups.size)
            assertFalse(s.verifyBackup(backup))
            assertEquals(VaultStore.Result.Ok, s.unlockWithBiometric(cipher(Cipher.DECRYPT_MODE, ByteArray(12))))
            assertTrue(s.verifyBackup(backup))
        }
    }

    @Test
    fun aFileSavedUnderTheWipedKeyIsRecovered() = runBlocking {
        val s = made("a", "b")
        val right = AegisFormat.parseFile(file.readText())
        file.writeText(AegisFormat.encrypt(s.content.value, ByteArray(32), right.slots!!).write())
        val again = store()
        assertEquals(VaultStore.Result.Wrong, again.unlockWithPassword(other))
        assertEquals(VaultStore.Result.Ok, again.unlockWithPassword(password))
        assertEquals(listOf("a", "b"), again.names)
        // Saved under the right key at once.
        val now = AegisFormat.parseFile(file.readText())
        assertEquals(2, AegisFormat.decrypt(now, checkNotNull(AegisFormat.unlockWithPassword(now, password))).groups.size)
        assertTrue(runCatching { AegisFormat.decrypt(now, ByteArray(32)) }.isFailure)
        again.add("c")
        assertEquals(listOf("a", "b", "c"), found())
        // The fingerprint gives the right key as well.
        assertTrue(again.finishBiometricEnrol(cipher(Cipher.ENCRYPT_MODE, ByteArray(12))))
        file.writeText(AegisFormat.encrypt(again.content.value, ByteArray(32), AegisFormat.parseFile(file.readText()).slots!!).write())
        val finger = store()
        assertEquals(VaultStore.Result.Ok, finger.unlockWithBiometric(cipher(Cipher.DECRYPT_MODE, ByteArray(12))))
        assertEquals(listOf("a", "b", "c"), finger.names)
        assertTrue(runCatching { AegisFormat.decrypt(AegisFormat.parseFile(file.readText()), ByteArray(32)) }.isFailure)
        assertEquals(listOf("a", "b", "c"), found())
    }

    @Test
    fun aDamagedFileIsStillDamaged() = runBlocking {
        made("a")
        val right = AegisFormat.parseFile(file.readText())
        // Under a key that is neither the right one nor wiped.
        val damaged = AegisFormat.encrypt(with("a"), AegisFormat.newMasterKey(), right.slots!!).write()
        file.writeText(damaged)
        val s = store()
        assertEquals(VaultStore.Result.Damaged, s.unlockWithPassword(password))
        assertFalse(s.isOpen)
        assertEquals(damaged, file.readText())
        file.writeText("{")
        assertEquals(VaultStore.Result.Damaged, store().unlockWithPassword(password))
        assertEquals("{", file.readText())
    }

    /** No room or no permission: the old file and the old contents stay, and nothing is left beside it. */
    @Test
    fun aChangeThatCantBeWrittenLeavesEverythingAsItWas() = runBlocking {
        val s = made("a")
        val before = file.readBytes()
        File(dir, VaultStore.FILE_NAME + ".tmp").mkdir()
        assertTrue(runCatching { s.add("b") }.isFailure)
        assertEquals(listOf("a"), s.names)
        assertArrayEquals(before, file.readBytes())
        File(dir, VaultStore.FILE_NAME + ".tmp").delete()
        s.add("c")
        assertEquals(listOf("a", "c"), found())
    }

    // ------------------------------------------------------------------ stand-ins for the phone

    /** The fingerprint key's cipher. [first] runs before it looks at what it is given. */
    private fun cipher(mode: Int, nonce: ByteArray, first: () -> Unit = {}): Cipher {
        val real = Cipher.getInstance("AES/GCM/NoPadding").apply { init(mode, SecretKeySpec(ByteArray(32) { 7 }, "AES"), GCMParameterSpec(128, nonce)) }
        val spi = object : CipherSpi() {
            override fun engineDoFinal(input: ByteArray?, offset: Int, length: Int): ByteArray { first(); return real.doFinal(input, offset, length) }
            override fun engineDoFinal(input: ByteArray?, offset: Int, length: Int, output: ByteArray?, at: Int): Int { first(); return real.doFinal(input, offset, length, output, at) }
            override fun engineGetIV(): ByteArray = nonce
            override fun engineInit(mode: Int, key: Key?, random: SecureRandom?) = Unit
            override fun engineInit(mode: Int, key: Key?, spec: AlgorithmParameterSpec?, random: SecureRandom?) = Unit
            override fun engineInit(mode: Int, key: Key?, params: AlgorithmParameters?, random: SecureRandom?) = Unit
            override fun engineSetMode(mode: String?) = Unit
            override fun engineSetPadding(padding: String?) = Unit
            override fun engineGetBlockSize() = 16
            override fun engineGetOutputSize(length: Int) = length + 16
            override fun engineGetParameters(): AlgorithmParameters? = null
            override fun engineUpdate(input: ByteArray?, offset: Int, length: Int): ByteArray = throw UnsupportedOperationException()
            override fun engineUpdate(input: ByteArray?, offset: Int, length: Int, output: ByteArray?, at: Int): Int = throw UnsupportedOperationException()
        }
        val provider = @Suppress("DEPRECATION") object : Provider("test", 1.0, "") {}
        return object : Cipher(spi, provider, "AES/GCM/NoPadding") {}.apply { init(mode, SecretKeySpec(ByteArray(32), "AES")) }
    }

    private class MemoryPrefs : SharedPreferences {
        private val map = java.util.concurrent.ConcurrentHashMap<String, Any>()
        override fun getAll(): MutableMap<String, *> = HashMap(map)
        override fun getString(key: String, default: String?) = map[key] as? String ?: default
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, default: MutableSet<String>?) = map[key] as? MutableSet<String> ?: default
        override fun getInt(key: String, default: Int) = map[key] as? Int ?: default
        override fun getLong(key: String, default: Long) = map[key] as? Long ?: default
        override fun getFloat(key: String, default: Float) = map[key] as? Float ?: default
        override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
        override fun contains(key: String) = map.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun edit() = object : SharedPreferences.Editor {
            private val steps = ArrayList<() -> Unit>()
            private fun put(key: String, value: Any?) = apply { steps += { if (value == null) map.remove(key) else map[key] = value } }
            override fun putString(key: String, value: String?) = put(key, value)
            override fun putStringSet(key: String, value: MutableSet<String>?) = put(key, value)
            override fun putInt(key: String, value: Int) = put(key, value)
            override fun putLong(key: String, value: Long) = put(key, value)
            override fun putFloat(key: String, value: Float) = put(key, value)
            override fun putBoolean(key: String, value: Boolean) = put(key, value)
            override fun remove(key: String) = put(key, null)
            override fun clear() = apply { steps.add(0) { map.clear() } }
            override fun commit(): Boolean { steps.forEach { it() }; return true }
            override fun apply() { commit() }
        }
    }
}

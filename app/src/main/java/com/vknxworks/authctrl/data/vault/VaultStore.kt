package com.vknxworks.authctrl.data.vault

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vknxworks.authctrl.core.AegisFormat
import com.vknxworks.authctrl.core.UriListExport
import com.vknxworks.authctrl.core.VaultContent
import com.vknxworks.authctrl.core.newUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The vault: every entry, encrypted in `files/vault.json` in the Aegis vault format.
 *
 * - A random 256-bit **master key** encrypts the contents (AES-256-GCM). It is only in memory while the app is
 *   unlocked and is wiped when it locks, together with the decrypted entries.
 * - The master key is stored wrapped in **slots**: one from your password (scrypt N=2^15, r=8, p=1, then
 *   AES-256-GCM, exactly as Aegis), and optionally one from an Android Keystore key that only works right
 *   after a strong biometric match and stops working when a new fingerprint is added.
 * - The password can't be recovered: without it (or the fingerprint) the vault can't be opened by anyone.
 * - Wrong passwords: after 5 tries a wait of 30 seconds, doubling up to 15 minutes; it survives restarts.
 *
 * Writes go to a temporary file first, which is opened again with the key, and replace the vault in one rename. So
 * neither a crash nor a wrong key can leave a file that doesn't open.
 *
 * Locking ([close]) can come at any moment, also while something is being saved on another thread. So whoever uses the
 * key works with a copy of their own ([withKey]), and a change is only saved while the vault is still open.
 */
class VaultStore internal constructor(private val file: File, private val prefs: SharedPreferences, private val bootCount: () -> Int) {
    constructor(context: Context) : this(
        File(context.applicationContext.filesDir, FILE_NAME),
        context.applicationContext.getSharedPreferences("vault_meta", Context.MODE_PRIVATE),
        { runCatching { Settings.Global.getInt(context.applicationContext.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1) },
    )

    private val writeLock = Mutex()

    /** A vault has been made (the first-run setup is done). */
    var exists by mutableStateOf(file.exists())
        private set

    private var _bio by mutableStateOf(prefs.getBoolean(K_BIO, false))
    val biometricEnabled: Boolean get() = _bio

    /** For the key and what belongs to it: they are read and changed together, only under this lock. Never held for long. */
    private val memory = Any()
    @Volatile private var masterKey: ByteArray? = null
    private var slots: List<AegisFormat.Slot> = emptyList()
    /** Another number after every opening and closing: whether the vault was open all the time. */
    private var opening = 0

    private val _content = MutableStateFlow(VaultContent())
    /** The decrypted entries and groups; empty while locked. */
    val content: StateFlow<VaultContent> = _content

    /** The master key is in memory: the vault is open. */
    val isOpen: Boolean get() = masterKey != null

    /** The vault as it was open at one moment. [key] is a copy that nobody else wipes. */
    private class Opened(val key: ByteArray, val slots: List<AegisFormat.Slot>, val content: VaultContent, val opening: Int)

    /** Runs [use] with a copy of the key and what belongs to it, and wipes the copy. Null when the vault is locked. */
    private inline fun <T : Any> withKey(use: (Opened) -> T?): T? {
        val opened = synchronized(memory) { masterKey?.let { Opened(it.copyOf(), slots, _content.value, opening) } } ?: return null
        try {
            return use(opened)
        } finally {
            opened.key.fill(0)
        }
    }

    private fun isMasterKey(key: ByteArray): Boolean = synchronized(memory) { masterKey?.contentEquals(key) == true }

    private fun opened(key: ByteArray, slots: List<AegisFormat.Slot>, content: VaultContent) = synchronized(memory) {
        opening++
        masterKey = key
        this.slots = slots
        _content.value = content
    }

    /** Called after every saved change (the automatic backup listens). */
    var onSaved: () -> Unit = {}

    // ---------------------------------------------------------------- set-up and password

    /**
     * Makes a new, empty vault protected by [password]. Slow (scrypt): call it off the main thread, and then
     * [announceCreated] on it.
     */
    suspend fun create(password: CharArray) = writeLock.withLock {
        close()
        deleteKey()
        val key = AegisFormat.newMasterKey()
        val slots = listOf(AegisFormat.passwordSlot(key, password))
        // In memory only once it's saved: until then nobody else knows this key.
        replaceFile(write(VaultContent(), key, slots))
        opened(key, slots, VaultContent())
        prefs.edit().clear().putBoolean(K_BIO, false).commit()
        _bio = false
        markPasswordUsed()
    }

    /**
     * The new vault is there: the set-up screen goes. Apart from [create] so that it happens together with unlocking;
     * otherwise the lock screen could show in between, right after the password was chosen.
     */
    fun announceCreated() { exists = true }

    enum class Result { Ok, Wrong, LockedOut, Damaged }

    /**
     * Opens the vault with [password] (slow on purpose; call it off the main thread). Every try is counted before
     * it's checked, so killing the app mid-check doesn't give a free try.
     */
    suspend fun unlockWithPassword(password: CharArray): Result {
        if (lockoutRemaining() > 0) return Result.LockedOut
        val fails = failedAttempts + 1
        failedAttempts = fails
        val vault = readFile() ?: return Result.Damaged
        val key = AegisFormat.unlockWithPassword(vault, password)
        if (key == null) {
            startLockoutIfDue(fails)
            return Result.Wrong
        }
        return openOrRepair(vault, key).also {
            if (it == Result.Ok) {
                failedAttempts = 0
                markPasswordUsed()
            }
        }
    }

    private suspend fun openOrRepair(vault: AegisFormat.VaultFile, key: ByteArray): Result =
        open(vault, key).let { if (it == Result.Damaged && openWiped(vault, key)) Result.Ok else it }

    /**
     * Up to 0.2.9, locking at the very moment of a save could wipe the key while the contents were being encrypted:
     * they were saved under a key of zeros. [key] is the right one, from a slot. Opens such a file, and saves it
     * under the right key at once; when that fails, the next save or the next unlocking does it.
     */
    private suspend fun openWiped(vault: AegisFormat.VaultFile, key: ByteArray): Boolean = writeLock.withLock {
        val content = runCatching { AegisFormat.decrypt(vault, ByteArray(key.size)) }.getOrNull() ?: return@withLock false
        val slots = vault.slots.orEmpty()
        runCatching { replaceFile(write(content, key, slots)) }
        opened(key, slots, content)
        true
    }

    /**
     * Checks [password] without opening anything (for showing secrets, plain exports and changing the password).
     * Wrong tries count exactly as on the lock screen and start the same waiting time (see [lockoutRemaining]):
     * someone holding the unlocked app can't guess the password here without limit. Slow; off the main thread.
     */
    fun checkPassword(password: CharArray): Boolean {
        if (lockoutRemaining() > 0) return false
        // A vault file that can't be read is not a wrong guess.
        val vault = readFile() ?: return false
        // Counted before it's checked, so ending the app during the check doesn't give a free try.
        val fails = failedAttempts + 1
        failedAttempts = fails
        val key = AegisFormat.unlockWithPassword(vault, password) ?: run {
            startLockoutIfDue(fails)
            return false
        }
        val same = isMasterKey(key)
        key.fill(0)
        if (same) {
            failedAttempts = 0
            markPasswordUsed()
        } else {
            startLockoutIfDue(fails)
        }
        return same
    }

    /** From the fifth wrong try in a row: 30 s, doubling every five more, at most 15 minutes. */
    private fun startLockoutIfDue(fails: Int) {
        if (fails >= MAX_TRIES) startLockout(lockoutMillis(fails))
    }

    /**
     * Replaces the password. The master key stays, so nothing else changes. Slow; off the main thread. False, or an
     * exception, when it wasn't saved, also because the vault was locked meanwhile: then the old password stays.
     */
    suspend fun changePassword(newPassword: CharArray): Boolean = writeLock.withLock {
        withKey { now ->
            val slot = AegisFormat.passwordSlot(now.key, newPassword)
            save(now, now.content, listOf(slot) + now.slots.filter { it.type != AegisFormat.SLOT_PASSWORD })
            markPasswordUsed()
            true
        } ?: false
    }

    private fun open(vault: AegisFormat.VaultFile, key: ByteArray): Result {
        val content = runCatching { AegisFormat.decrypt(vault, key) }.getOrNull() ?: return Result.Damaged
        opened(key, vault.slots.orEmpty(), content)
        // A fingerprint slot whose Keystore key is gone can never open the vault again.
        if (_bio && vault.slots.orEmpty().none { it.type == AegisFormat.SLOT_BIOMETRIC }) setBio(false)
        return Result.Ok
    }

    // ---------------------------------------------------------------- password reminder

    /** Wall-clock time the password was last typed in correctly. */
    val passwordUsedAt: Long get() = prefs.getLong(K_PASSWORD_AT, 0L)

    private fun markPasswordUsed() {
        prefs.edit().putLong(K_PASSWORD_AT, System.currentTimeMillis()).apply()
    }

    /** Whether the reminder of [days] days is due, so the lock screen asks for the password this time. */
    fun passwordDue(days: Int): Boolean {
        if (days <= 0) return false
        val at = passwordUsedAt
        val now = System.currentTimeMillis()
        return at <= 0L || now < at || now - at > days * 24L * 60 * 60 * 1000
    }

    // ---------------------------------------------------------------- fingerprint

    /** A cipher for the prompt that turns fingerprint unlock on. Only while unlocked. */
    fun biometricEnrolCipher(): Cipher? {
        if (masterKey == null) return null
        return runCatching {
            deleteKey()
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            gen.init(
                KeyGenParameterSpec.Builder(BIO_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setUserAuthenticationRequired(true)
                    // 0 = a fresh strong biometric match for every single use.
                    .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                    .setInvalidatedByBiometricEnrollment(true)
                    .build(),
            )
            val key = gen.generateKey()
            Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key) }
        }.getOrNull()
    }

    /** Adds the fingerprint slot with the cipher the prompt unlocked. */
    suspend fun finishBiometricEnrol(cipher: Cipher): Boolean = writeLock.withLock {
        withKey { now ->
            runCatching {
                val out = cipher.doFinal(now.key)
                val slot = AegisFormat.Slot(
                    AegisFormat.SLOT_BIOMETRIC,
                    newUuid(),
                    out.copyOfRange(0, out.size - 16),
                    AegisFormat.Params(cipher.iv, out.copyOfRange(out.size - 16, out.size)),
                )
                save(now, now.content, now.slots.filter { it.type != AegisFormat.SLOT_BIOMETRIC } + slot)
                setBio(true)
            }.isSuccess
        } ?: false
    }

    suspend fun disableBiometric() = writeLock.withLock {
        deleteKey()
        withKey { now ->
            val rest = now.slots.filter { it.type != AegisFormat.SLOT_BIOMETRIC }
            if (rest.size < now.slots.size) runCatching { save(now, now.content, rest) }
        }
        setBio(false)
    }

    private fun setBio(on: Boolean) {
        prefs.edit().putBoolean(K_BIO, on).commit()
        _bio = on
    }

    /**
     * A cipher for the unlock prompt, or null when fingerprint unlock is off or the key was invalidated by a
     * newly added fingerprint (which turns fingerprint unlock off; the password still works).
     */
    fun biometricUnlockCipher(): Cipher? {
        if (!_bio || lockoutRemaining() > 0) return null
        val slot = readFile()?.slots?.firstOrNull { it.type == AegisFormat.SLOT_BIOMETRIC } ?: return null
        return try {
            val key = keyStore().getKey(BIO_ALIAS, null) as? SecretKey ?: run { setBio(false); return null }
            Cipher.getInstance(AES_GCM).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, slot.keyParams.nonce)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            deleteKey()
            setBio(false)
            null
        } catch (e: Exception) {
            null
        }
    }

    /** Opens the vault with the cipher a strong biometric match unlocked. A faked "success" can't do this. */
    suspend fun unlockWithBiometric(cipher: Cipher): Result {
        val vault = readFile() ?: return Result.Damaged
        val slot = vault.slots?.firstOrNull { it.type == AegisFormat.SLOT_BIOMETRIC } ?: return Result.Wrong
        val key = runCatching { cipher.doFinal(slot.key + slot.keyParams.tag) }.getOrNull() ?: return Result.Wrong
        if (key.size != 32) return Result.Wrong
        return openOrRepair(vault, key).also { if (it == Result.Ok) failedAttempts = 0 }
    }

    /** Checks a biometric match for showing secrets: the unlocked cipher must open the same master key. */
    fun checkBiometric(cipher: Cipher): Boolean {
        val slot = synchronized(memory) { slots }.firstOrNull { it.type == AegisFormat.SLOT_BIOMETRIC } ?: return false
        val key = runCatching { cipher.doFinal(slot.key + slot.keyParams.tag) }.getOrNull() ?: return false
        val same = isMasterKey(key)
        key.fill(0)
        return same
    }

    // ---------------------------------------------------------------- contents

    /**
     * Changes the entries and saves them encrypted. Throws when that wasn't done: the vault is locked, also if only
     * since a moment ago, or the file can't be written.
     */
    suspend fun update(transform: (VaultContent) -> VaultContent) {
        writeLock.withLock {
            withKey { now -> save(now, transform(now.content), now.slots) } ?: throw IllegalStateException("The vault is locked")
        }
        onSaved()
    }

    /** The vault as an encrypted Aegis file (password slots only), for backups and exports. */
    fun exportEncrypted(): String? = withKey { now ->
        val passwordSlots = now.slots.filter { it.type == AegisFormat.SLOT_PASSWORD }
        if (passwordSlots.isEmpty()) null else AegisFormat.encrypt(now.content, now.key, passwordSlots).write()
    }

    /**
     * Whether [text] (a backup just written, read back) is an encrypted Aegis file with a password slot whose
     * contents open with the current master key.
     */
    fun verifyBackup(text: String): Boolean = withKey { now ->
        runCatching {
            val f = AegisFormat.parseFile(text)
            val hasPassword = f.encrypted && f.slots.orEmpty().any { it.type == AegisFormat.SLOT_PASSWORD }
            if (hasPassword) AegisFormat.decrypt(f, now.key)
            hasPassword
        }.getOrDefault(false)
    } ?: false

    /** The contents, or null while locked: never the empty list that locking leaves. */
    private fun contentIfOpen(): VaultContent? = synchronized(memory) { if (masterKey == null) null else _content.value }

    /** The vault as a plain (unencrypted) Aegis file. */
    fun exportPlain(): String? = contentIfOpen()?.let { AegisFormat.plain(it).write() }

    /** One otpauth:// link per line. */
    fun exportUris(): String? = contentIfOpen()?.let(UriListExport::write)

    /**
     * Saves what [now] became, and only then has it in memory too. Throws when the vault was locked since [now] was
     * taken: then nothing is saved.
     */
    private fun save(now: Opened, content: VaultContent, slots: List<AegisFormat.Slot>) {
        val tmp = write(content, now.key, slots)
        synchronized(memory) {
            if (opening != now.opening) {
                tmp.delete()
                throw IllegalStateException("The vault was locked meanwhile")
            }
            replaceFile(tmp)
            this.slots = slots
            _content.value = content
        }
    }

    /** Writes the new file beside the vault and opens it again from its bytes. */
    private fun write(content: VaultContent, key: ByteArray, slots: List<AegisFormat.Slot>): File {
        val text = AegisFormat.encrypt(content, key, slots).write()
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        try {
            tmp.outputStream().use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            AegisFormat.decrypt(AegisFormat.parseFile(tmp.readText(Charsets.UTF_8)), key)
        } catch (e: Exception) {
            tmp.delete()
            throw java.io.IOException("Couldn't save the vault", e)
        }
        return tmp
    }

    private fun replaceFile(tmp: File) {
        if (!tmp.renameTo(file)) {
            tmp.delete()
            throw java.io.IOException("Couldn't save the vault")
        }
        exists = true
    }

    private fun readFile(): AegisFormat.VaultFile? =
        runCatching { AegisFormat.parseFile(file.readText(Charsets.UTF_8)) }.getOrNull()

    /** Wipes the master key and the decrypted entries from memory: the app is locked. */
    fun close() = synchronized(memory) {
        opening++
        masterKey?.fill(0)
        masterKey = null
        _content.value = VaultContent()
    }

    /** "Forgot password": deletes the vault, its keys and everything about it. There is no way back. */
    suspend fun wipe() = writeLock.withLock {
        close()
        synchronized(memory) { slots = emptyList() }
        deleteKey()
        file.delete()
        File(file.parentFile, "$FILE_NAME.tmp").delete()
        prefs.edit().clear().commit()
        _bio = false
        exists = false
    }

    // ---------------------------------------------------------------- wrong-password wait

    private var failedAttempts: Int
        get() = prefs.getInt(K_FAILED, 0)
        set(v) { prefs.edit().putInt(K_FAILED, v).commit() }

    /** Measured with the monotonic clock so changing the date or time can't end it; continues after a reboot. */
    private fun startLockout(durationMs: Long) {
        prefs.edit()
            .putLong(K_LOCKOUT_REMAINING, durationMs)
            .putLong(K_LOCKOUT_BASE, SystemClock.elapsedRealtime())
            .putInt(K_LOCKOUT_BOOT, bootCount())
            .commit()
    }

    /** Milliseconds of wrong-password wait left (0 when none). */
    fun lockoutRemaining(): Long {
        val remaining = prefs.getLong(K_LOCKOUT_REMAINING, 0L)
        if (remaining <= 0L) return 0L
        val now = SystemClock.elapsedRealtime()
        val base = prefs.getLong(K_LOCKOUT_BASE, now)
        val rebooted = prefs.getInt(K_LOCKOUT_BOOT, -1) != bootCount() || now < base
        val left = if (rebooted) remaining else (remaining - (now - base)).coerceAtLeast(0L)
        val edit = prefs.edit()
        if (left <= 0L) edit.remove(K_LOCKOUT_REMAINING).remove(K_LOCKOUT_BASE).remove(K_LOCKOUT_BOOT)
        else edit.putLong(K_LOCKOUT_REMAINING, left).putLong(K_LOCKOUT_BASE, now).putInt(K_LOCKOUT_BOOT, bootCount())
        edit.apply()
        return left
    }

    // ---------------------------------------------------------------- helpers

    private fun keyStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    private fun deleteKey() { runCatching { keyStore().deleteEntry(BIO_ALIAS) } }

    companion object {
        const val FILE_NAME = "vault.json"
        const val PASSWORD_MIN = 8
        private const val KEYSTORE = "AndroidKeyStore"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val BIO_ALIAS = "authctrl_vault_biometric"
        private const val MAX_TRIES = 5

        /** The waiting time after [fails] wrong tries in a row (0 below five). */
        internal fun lockoutMillis(fails: Int): Long =
            if (fails < MAX_TRIES) 0L else (30_000L shl ((fails - MAX_TRIES) / MAX_TRIES).coerceAtMost(5)).coerceAtMost(900_000L)

        private const val K_BIO = "biometric"
        private const val K_PASSWORD_AT = "password_used_at"
        private const val K_FAILED = "password_failed"
        private const val K_LOCKOUT_REMAINING = "lockout_remaining"
        private const val K_LOCKOUT_BASE = "lockout_base_elapsed"
        private const val K_LOCKOUT_BOOT = "lockout_boot"
    }
}

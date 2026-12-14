package com.vknxworks.authctrl.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * How often each account's code was copied, and when last, for the "Most used" and "Recently used" orders.
 * Kept on the phone in AuthCtrl's private storage, like Aegis does (Aegis keeps these in its preferences too, not
 * in the vault, so they're not in backups). Only account IDs and numbers are stored: no names, no secrets.
 */
class UsageStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("usage", Context.MODE_PRIVATE)

    private val _counts = MutableStateFlow(read(COUNT) { it as? Int })
    private val _lastUsed = MutableStateFlow(read(LAST) { it as? Long })
    val counts: StateFlow<Map<String, Int>> = _counts
    val lastUsed: StateFlow<Map<String, Long>> = _lastUsed

    private fun <T> read(prefix: String, cast: (Any?) -> T?): Map<String, T> =
        prefs.all.mapNotNull { (k, v) -> if (k.startsWith(prefix)) cast(v)?.let { k.removePrefix(prefix) to it } else null }.toMap()

    /** One more copy of [uuid], now. */
    fun used(uuid: String) {
        val n = (_counts.value[uuid] ?: 0) + 1
        val now = System.currentTimeMillis()
        prefs.edit().putInt(COUNT + uuid, n).putLong(LAST + uuid, now).apply()
        _counts.value = _counts.value + (uuid to n)
        _lastUsed.value = _lastUsed.value + (uuid to now)
    }

    fun reset(uuid: String) {
        prefs.edit().remove(COUNT + uuid).remove(LAST + uuid).apply()
        _counts.value = _counts.value - uuid
        _lastUsed.value = _lastUsed.value - uuid
    }

    /** Drops what's kept for accounts that no longer exist. */
    fun keepOnly(uuids: Set<String>) {
        val gone = (_counts.value.keys + _lastUsed.value.keys).filter { it !in uuids }
        if (gone.isEmpty()) return
        val e = prefs.edit()
        gone.forEach { e.remove(COUNT + it).remove(LAST + it) }
        e.apply()
        _counts.value = _counts.value - gone.toSet()
        _lastUsed.value = _lastUsed.value - gone.toSet()
    }

    fun clear() {
        prefs.edit().clear().apply()
        _counts.value = emptyMap()
        _lastUsed.value = emptyMap()
    }

    private companion object {
        const val COUNT = "c_"
        const val LAST = "t_"
    }
}

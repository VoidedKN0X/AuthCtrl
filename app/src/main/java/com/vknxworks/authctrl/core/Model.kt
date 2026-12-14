package com.vknxworks.authctrl.core

import java.util.UUID

/** A group of entries (Aegis vault format: a random UUID and a name). */
data class Group(val uuid: String, val name: String)

/**
 * An entry's own picture, as Aegis stores it: the image in Base64, its MIME type and its SHA-256. AuthCtrl
 * shows PNG and JPEG pictures and keeps every picture as it came, so it survives a trip back to Aegis.
 */
data class EntryIcon(val data: String, val mime: String?, val hash: String?)

/** One account: its codes ([info]) and what you see in the list. */
data class Entry(
    val uuid: String = newUuid(),
    /** The account name (Aegis: "name"). */
    val name: String,
    /** The service (Aegis: "issuer"). */
    val issuer: String,
    val note: String = "",
    val favorite: Boolean = false,
    val icon: EntryIcon? = null,
    /** UUIDs of the groups the entry is in. */
    val groups: List<String> = emptyList(),
    val info: OtpInfo,
) {
    /** The title shown in the list: the service, or the account when there is no service. */
    val title: String get() = issuer.ifBlank { name }
}

/** Everything in the vault. The order of [entries] is the custom order. */
data class VaultContent(val entries: List<Entry> = emptyList(), val groups: List<Group> = emptyList())

fun newUuid(): String = UUID.randomUUID().toString()

package com.vknxworks.authctrl.core

/** Orders of the code list. */
enum class ListOrder { CUSTOM, ISSUER_AZ, ISSUER_ZA, ACCOUNT_AZ, ACCOUNT_ZA, USAGE, LAST_USED }

/** Filtering, sorting and moving entries in the code list. Plain functions, unit-tested. */
object Arrange {
    /** The group filter for entries that are in no group. */
    const val NO_GROUP = "\u0000no-group"

    /**
     * The entries to show: in [groupUuid] (null: all; [NO_GROUP]: those in no group), matching [query] in the
     * service, account, note or the names of its [groups], in [order], with favourites on top (keeping their order
     * among themselves). [usage] (times copied) and [lastUsed] (when last copied) are for the usage orders.
     */
    fun visible(
        entries: List<Entry>,
        query: String,
        groupUuid: String?,
        order: ListOrder,
        usage: Map<String, Int> = emptyMap(),
        lastUsed: Map<String, Long> = emptyMap(),
        groups: List<Group> = emptyList(),
    ): List<Entry> {
        val q = query.trim()
        val groupNames = groups.associate { it.uuid to it.name }
        val filtered = entries.filter { e ->
            val inGroup = when (groupUuid) {
                null -> true
                NO_GROUP -> e.groups.none { it in groupNames }
                else -> groupUuid in e.groups
            }
            inGroup && (
                q.isEmpty() || e.issuer.contains(q, true) || e.name.contains(q, true) || e.note.contains(q, true) ||
                    e.groups.any { groupNames[it]?.contains(q, true) == true }
                )
        }
        val byIssuer = compareBy<Entry, String>(String.CASE_INSENSITIVE_ORDER) { it.issuer }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        val byAccount = compareBy<Entry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.issuer }
        val sorted = when (order) {
            ListOrder.CUSTOM -> filtered
            ListOrder.ISSUER_AZ -> filtered.sortedWith(byIssuer)
            ListOrder.ISSUER_ZA -> filtered.sortedWith(byIssuer.reversed())
            ListOrder.ACCOUNT_AZ -> filtered.sortedWith(byAccount)
            ListOrder.ACCOUNT_ZA -> filtered.sortedWith(byAccount.reversed())
            // Most used first; ties keep the custom order (sortedBy is stable).
            ListOrder.USAGE -> filtered.sortedByDescending { usage[it.uuid] ?: 0 }
            ListOrder.LAST_USED -> filtered.sortedByDescending { lastUsed[it.uuid] ?: 0L }
        }
        return sorted.filter { it.favorite } + sorted.filter { !it.favorite }
    }

    /** Moves [uuid] to where [target] is in the full list (custom order), before it when moving up, after when down. */
    fun moveTo(entries: List<Entry>, uuid: String, target: String): List<Entry> {
        val from = entries.indexOfFirst { it.uuid == uuid }
        val to = entries.indexOfFirst { it.uuid == target }
        if (from < 0 || to < 0 || from == to) return entries
        val list = entries.toMutableList()
        val item = list.removeAt(from)
        list.add(to, item)
        return list
    }

    /** Moves the entry at [from] to [to] in [visible] (the custom order, unfiltered), as a drag does. */
    fun moveIndex(entries: List<Entry>, visible: List<Entry>, from: Int, to: Int): List<Entry> {
        if (from !in visible.indices || to !in visible.indices || from == to) return entries
        return moveTo(entries, visible[from].uuid, visible[to].uuid)
    }

    /** True when an entry with the same type and secret is already in [entries] (for imports). */
    fun isDuplicate(entries: List<Entry>, candidate: Entry): Boolean =
        entries.any { it.info.type == candidate.info.type && it.info.secret.contentEquals(candidate.info.secret) }

    /**
     * Adds imported [entries] and [groups] to [content]. Groups with a name that already exists are merged into the
     * existing one; an entry whose UUID is taken gets a new one.
     */
    fun merge(content: VaultContent, entries: List<Entry>, groups: List<Group>): VaultContent {
        val allGroups = content.groups.toMutableList()
        val map = HashMap<String, String>()
        for (g in groups) {
            val same = allGroups.firstOrNull { it.name.equals(g.name, ignoreCase = true) }
            if (same != null) {
                map[g.uuid] = same.uuid
            } else {
                val uuid = if (allGroups.any { it.uuid == g.uuid }) newUuid() else g.uuid
                allGroups += Group(uuid, g.name)
                map[g.uuid] = uuid
            }
        }
        val taken = content.entries.mapTo(HashSet()) { it.uuid }
        val added = entries.map { e ->
            val uuid = if (e.uuid in taken) newUuid() else e.uuid
            taken += uuid
            e.copy(uuid = uuid, groups = e.groups.mapNotNull { map[it] }.distinct())
        }
        return VaultContent(content.entries + added, allGroups)
    }

    /** Splits a numeric code in two halves for reading ("123 456", "1234 5678"); other codes stay as they are. */
    fun grouped(code: String): String {
        if (code.length < 6 || !code.all { it.isDigit() }) return code
        val half = code.length / 2
        return code.substring(0, half) + " " + code.substring(half)
    }
}

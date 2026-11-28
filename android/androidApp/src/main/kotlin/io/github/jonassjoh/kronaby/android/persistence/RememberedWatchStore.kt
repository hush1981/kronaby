package io.github.jonassjoh.kronaby.android.persistence

import android.content.Context
import android.content.SharedPreferences

/** A reconnect target, never proof of a live connection. Kept private and excluded from diagnostics. */
data class RememberedWatch(val address: String, val reconnectOnOpen: Boolean = true) {
    init {
        require(ADDRESS.matches(address)) { "Invalid saved Bluetooth address" }
    }

    override fun toString(): String = "RememberedWatch(<redacted>)"

    private companion object {
        val ADDRESS = Regex("(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")
    }
}

data class SavedWatch(val address: String, val name: String = "") {
    init {
        RememberedWatch(address)
        require(validName(name))
    }

    override fun toString(): String = "SavedWatch(<redacted>)"

    companion object {
        const val NAME_LIMIT = 60

        fun validName(name: String): Boolean = name.length <= NAME_LIMIT && name.none { it.isISOControl() }
    }
}

/** One private catalogue; selecting/forgetting never touches the per-watch configuration stores. */
class RememberedWatchStore internal constructor(private val preferences: SharedPreferences) {
    constructor(context: Context, slot: Int = 0) : this(
        // Fork: every simultaneously connected watch slot keeps its own catalogue and selection.
        context.getSharedPreferences(
            if (slot ==
                0
            ) {
                "remembered-watch"
            } else {
                "remembered-watch-$slot"
            },
            Context.MODE_PRIVATE,
        ),
    )

    private var entries: List<SavedWatch> = readEntries()
    private var selected = readSelection()?.takeIf { candidate -> entries.any { it.address == candidate.address } }

    fun load(): RememberedWatch? = selected

    fun watches(): List<SavedWatch> = entries.toList()

    fun save(watch: RememberedWatch, suggestedName: String? = null) {
        val address = watch.address.uppercase()
        val existing = entries.firstOrNull { it.address == address }
        val name = existing?.name ?: suggestedName?.trim()?.takeIf(SavedWatch::validName).orEmpty()
        val updated = (entries.filterNot { it.address == address } + SavedWatch(address, name)).sortedBy { it.address }
        persist(updated, watch.copy(address = address))
    }

    /** Selection is local and paused until the user explicitly reconnects. */
    fun select(address: String): RememberedWatch {
        val entry = entries.single { it.address.equals(address, ignoreCase = true) }
        val target = RememberedWatch(entry.address, reconnectOnOpen = false)
        persist(entries, target)
        return target
    }

    fun rename(address: String, name: String) {
        val trimmed = name.trim()
        require(SavedWatch.validName(trimmed))
        require(entries.any { it.address == address })
        persist(entries.map { if (it.address == address) it.copy(name = trimmed) else it }, selected)
    }

    fun forget(address: String) {
        require(entries.any { it.address == address })
        persist(entries.filterNot { it.address == address }, selected?.takeUnless { it.address == address })
    }

    fun clear() {
        selected?.let { forget(it.address) }
    }

    private fun persist(watches: List<SavedWatch>, target: RememberedWatch?) {
        val editor = preferences.edit().clear().putStringSet(WATCHES, watches.map { it.address }.toSet())
        watches.forEach { editor.putString(NAME + it.address, it.name) }
        target?.let { editor.putString(ADDRESS, it.address).putBoolean(RECONNECT, it.reconnectOnOpen) }
        check(editor.commit()) { "Could not save watch catalogue" }
        entries = watches
        selected = target
    }

    private fun readSelection(): RememberedWatch? = runCatching {
        val address = preferences.getString(ADDRESS, null)?.uppercase() ?: return null
        RememberedWatch(address, preferences.getBoolean(RECONNECT, true))
    }.getOrNull()

    private fun readEntries(): List<SavedWatch> {
        val addresses = runCatching {
            if (preferences.contains(WATCHES)) {
                preferences.getStringSet(WATCHES, emptySet()).orEmpty()
            } else {
                setOfNotNull(readSelection()?.address)
            }
        }.getOrDefault(emptySet())
        return addresses.mapNotNull { address ->
            runCatching {
                val normalized = address.uppercase()
                val name = runCatching { preferences.getString(NAME + normalized, "").orEmpty() }.getOrDefault("")
                SavedWatch(normalized, name.takeIf(SavedWatch::validName).orEmpty())
            }.getOrNull()
        }.distinctBy { it.address }.sortedBy { it.address }
    }

    private companion object {
        const val ADDRESS = "address"
        const val RECONNECT = "reconnect_on_open"
        const val WATCHES = "watches.v1"
        const val NAME = "name."
    }
}

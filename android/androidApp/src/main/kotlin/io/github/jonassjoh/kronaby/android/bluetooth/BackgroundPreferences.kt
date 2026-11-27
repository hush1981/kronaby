package io.github.jonassjoh.kronaby.android.bluetooth

import android.content.Context
import android.content.SharedPreferences

internal class BackgroundPreferences internal constructor(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("background-operation", Context.MODE_PRIVATE))

    // Background use is the default; an explicit earlier choice is kept.
    private var value = runCatching { preferences.getBoolean(ENABLED, true) }.getOrDefault(true)

    fun enabled(): Boolean = value

    fun save(enabled: Boolean) {
        check(preferences.edit().putBoolean(ENABLED, enabled).commit()) { "Could not save background preference" }
        value = enabled
    }

    /** Watches for which Android's companion consent was already offered automatically. */
    fun companionOffered(address: String): Boolean = address in offered()

    fun markCompanionOffered(address: String) {
        preferences.edit().putStringSet(OFFERED, offered() + address).apply()
    }

    private fun offered(): Set<String> =
        runCatching { preferences.getStringSet(OFFERED, emptySet()).orEmpty() }.getOrDefault(emptySet())

    private companion object {
        const val ENABLED = "enabled"
        const val OFFERED = "companion-offered"
    }
}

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

    private companion object {
        const val ENABLED = "enabled"
    }
}

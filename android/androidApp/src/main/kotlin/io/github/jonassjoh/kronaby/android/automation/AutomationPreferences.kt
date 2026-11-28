package io.github.jonassjoh.kronaby.android.automation

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

/** Off by default. Commands from other apps are accepted only with this random token. */
class AutomationPreferences(context: Context) {
    private val preferences = context.getSharedPreferences("automation", Context.MODE_PRIVATE)

    val enabled: Boolean get() = preferences.getBoolean(ENABLED, false)
    val token: String get() = preferences.getString(TOKEN, null) ?: regenerate()

    fun setEnabled(value: Boolean) {
        if (value) token
        preferences.edit().putBoolean(ENABLED, value).apply()
    }

    fun regenerate(): String {
        val bytes = ByteArray(TOKEN_BYTES).also(SecureRandom()::nextBytes)
        val value = bytes.joinToString("") { "%02x".format(it) }
        preferences.edit().putString(TOKEN, value).apply()
        return value
    }

    fun accepts(candidate: String?): Boolean {
        if (!enabled || candidate.isNullOrEmpty()) return false
        return MessageDigest.isEqual(candidate.toByteArray(), token.toByteArray())
    }

    private companion object {
        const val ENABLED = "enabled"
        const val TOKEN = "token"
        const val TOKEN_BYTES = 12
    }
}

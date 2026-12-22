package io.github.jonassjoh.kronaby.android.automation

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

/** Off by default. Commands from other apps are accepted only with this random token. */
class AutomationPreferences(context: Context) {
    private val preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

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

    companion object {
        const val FILE = "automation"
        private const val ENABLED = "enabled"
        private const val TOKEN = "token"
        private const val TOKEN_BYTES = 12

        /**
         * What a settings import stores of the [imported] values. The author of a settings file knows its token, so
         * an import must not make this phone accept it: Automation stays on only where it is on with the same token
         * already ([current]). Otherwise the token is taken over with the switch off, for the user to turn on.
         */
        fun importable(imported: Map<String, Any>, current: Map<String, *>): Map<String, Any> {
            val acceptedBefore = current[ENABLED] == true && current[TOKEN] != null && current[TOKEN] == imported[TOKEN]
            val staysOn = imported[ENABLED] == true && acceptedBefore
            return if (staysOn || ENABLED !in imported) imported else imported + (ENABLED to false)
        }
    }
}

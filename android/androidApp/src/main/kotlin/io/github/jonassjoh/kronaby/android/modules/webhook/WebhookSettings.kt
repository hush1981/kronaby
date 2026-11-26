package io.github.jonassjoh.kronaby.android.modules.webhook

import io.github.jonassjoh.kronaby.android.modules.ModuleCopyConfiguration
import io.github.jonassjoh.kronaby.android.modules.ModuleMigration
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.MAX_REQUEST_BODY_CHARACTERS
import io.github.jonassjoh.kronaby.core.actions.RequestFeedback
import io.github.jonassjoh.kronaby.core.actions.isHttpToken
import io.github.jonassjoh.kronaby.core.actions.parseRequestHeaders
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

data class WebhookRequest(
    val url: String = "",
    val method: String = "GET",
    val headers: String = "",
    val body: String = "",
    val feedback: RequestFeedback = RequestFeedback(),
) {
    val valid: Boolean get() {
        val address = url.toHttpUrlOrNull() ?: return false
        return address.username.isEmpty() && address.password.isEmpty() &&
            address.fragment == null && isHttpToken(method) && method != "CONNECT" &&
            parseRequestHeaders(headers) != null && body.length <= MAX_REQUEST_BODY_CHARACTERS &&
            (method !in setOf("GET", "HEAD", "TRACE") || body.isEmpty())
    }
    override fun toString(): String = "WebhookRequest(<redacted>)"
}

data class WebhookSettings(val request: WebhookRequest = WebhookRequest()) {
    fun configuration(namespace: String = "webhook") = ModuleConfiguration { writer ->
        val prefix = "$namespace.default"
        writer.string("$prefix.url", request.url)
        writer.string("$prefix.method", request.method)
        writer.string("$prefix.headers", request.headers)
        writer.string("$prefix.body", request.body)
        writer.integer("$prefix.start", request.feedback.start)
        writer.integer("$prefix.success", request.feedback.success)
        writer.integer("$prefix.error", request.feedback.error)
    }

    override fun toString(): String = "WebhookSettings(<redacted>)"

    companion object {
        fun load(store: ModulePreferences?, namespace: String = "webhook"): WebhookSettings =
            WebhookSettings(readRequest(store, "$namespace.default"))

        fun legacyMigration(store: ModulePreferences, namespace: String): ModuleMigration {
            val copies = mutableListOf<ModuleCopyConfiguration>()
            val obsolete = mutableSetOf<String>()
            for (button in WatchButton.entries) {
                for (gesture in WatchGesture.entries.filter { it != WatchGesture.LONG_PRESS_RELEASE }) {
                    val prefix = "$namespace.${button.name}.${gesture.name}"
                    val request = readRequest(store, prefix)
                    if (request.url.isNotBlank()) {
                        copies += ModuleCopyConfiguration(
                            WebhookSettings(request).configuration(namespace),
                            setOf(ActionTrigger(button, gesture)),
                        )
                    }
                    listOf("url", "method", "headers", "body", "http", "start", "success", "error")
                        .forEach { obsolete += "$prefix.$it" }
                }
            }
            return ModuleMigration(copies, obsolete)
        }

        private fun readRequest(store: ModulePreferences?, prefix: String): WebhookRequest = WebhookRequest(
            store?.string("$prefix.url").orEmpty(),
            store?.string("$prefix.method", "GET") ?: "GET",
            store?.string("$prefix.headers").orEmpty(),
            store?.string("$prefix.body").orEmpty(),
            RequestFeedback(
                store?.integer("$prefix.start")?.coerceIn(0, 5) ?: 0,
                store?.integer("$prefix.success")?.coerceIn(0, 5) ?: 0,
                store?.integer("$prefix.error")?.coerceIn(0, 5) ?: 0,
            ),
        )
    }
}

val WEBHOOK_METHODS = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS", "TRACE")

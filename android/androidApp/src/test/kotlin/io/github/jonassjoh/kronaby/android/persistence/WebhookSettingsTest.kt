package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.android.modules.webhook.WebhookRequest
import io.github.jonassjoh.kronaby.android.modules.webhook.WebhookSettings
import io.github.jonassjoh.kronaby.android.modules.webhook.iftttRequest
import io.github.jonassjoh.kronaby.android.modules.webhook.validIftttRequest
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.RequestFeedback
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebhookSettingsTest {
    @Test
    fun profilesAndNamespacesRoundTripWithoutChangingUnrelatedSettings() {
        val prefs = MemoryPreferences()
        prefs.edit(write = ModuleConfiguration { it.integer("tally.value", 42) })
        val request = WebhookRequest(
            "https://example.com/action",
            "PATCH",
            "X-Test: first\nX-Test: second",
            "{\"on\":true}",
            feedback = RequestFeedback(1, 2, 3),
        )
        val expected = WebhookSettings(request)
        prefs.edit(write = expected.configuration())
        assertEquals(expected, WebhookSettings.load(prefs))
        assertEquals("PATCH", expected.request.method)
        val ifttt = WebhookSettings(iftttRequest("event_1", "example-key", WebhookRequest()))
        prefs.edit(write = ifttt.configuration("ifttt"))
        assertEquals(expected, WebhookSettings.load(prefs))
        assertEquals(
            "example-key",
            WebhookSettings.load(prefs, "ifttt").request.url.substringAfterLast('/'),
        )
        assertEquals(42, prefs.integer("tally.value"))
        for (action in listOf(WatchAction.WEBHOOK, WatchAction.IFTTT)) {
            val binding = ActionAssignment(ActionTrigger(WatchButton.BOTTOM, WatchGesture.PRESS), action)
            assertEquals(listOf(binding), AssignmentCodec.decode(AssignmentCodec.encode(listOf(binding))))
        }
    }

    @Test
    fun requestValidationAndIftttBuilderKeepCredentialsAtTheExpectedHost() {
        assertTrue(WebhookRequest("http://192.168.1.2/trigger").valid)
        assertFalse(WebhookRequest("https://user:password@example.com/").valid)
        assertFalse(WebhookRequest("https://example.com/", body = "GET body").valid)
        assertFalse(WebhookRequest("https://example.com/", method = "POST\r\nX: bad").valid)
        assertTrue(WebhookRequest("https://example.com/", method = "PATCH", body = "{}").valid)
        val request = iftttRequest("watch_event", "example/key?", WebhookRequest())
        assertTrue(validIftttRequest(request))
        assertFalse(validIftttRequest(iftttRequest("bad event", "key", WebhookRequest())))
        assertFalse(validIftttRequest(iftttRequest("event", "", WebhookRequest())))
        assertEquals("", iftttRequest("", "", request).url)
        assertFalse(validIftttRequest(request.copy(url = request.url.replace("maker.ifttt.com", "other.example"))))
        assertFalse(request.toString().contains("example/key"))
    }

    private class MemoryPreferences : ModulePreferences {
        private val values = mutableMapOf<String, Any>()
        override fun boolean(key: String, default: Boolean) = values[key] as? Boolean ?: default
        override fun integer(key: String, default: Int) = values[key] as? Int ?: default
        override fun string(key: String, default: String) = values[key] as? String ?: default
        override fun edit(durable: Boolean, write: ModuleConfiguration) {
            write.writeTo(object : ModulePreferenceWriter {
                override fun boolean(key: String, value: Boolean) {
                    values[key] = value
                }
                override fun integer(key: String, value: Int) {
                    values[key] = value
                }
                override fun string(key: String, value: String) {
                    values[key] = value
                }
            })
        }
    }
}

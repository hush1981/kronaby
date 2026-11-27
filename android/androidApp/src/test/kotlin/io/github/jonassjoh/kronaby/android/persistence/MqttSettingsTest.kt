package io.github.jonassjoh.kronaby.android.persistence

import io.github.jonassjoh.kronaby.android.modules.mqtt.MqttProblem
import io.github.jonassjoh.kronaby.android.modules.mqtt.MqttRequest
import io.github.jonassjoh.kronaby.android.modules.mqtt.MqttSettings
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.RequestFeedback
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.mqtt.MqttQos
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MqttSettingsTest {
    private val complete = MqttRequest(
        host = "homeassistant.local",
        port = 8883,
        tls = true,
        username = "watch",
        password = "example-password",
        clientId = "kronaby-test",
        topic = "kronaby/top/press",
        payload = "{\"pressed\":true}",
        qos = MqttQos.AT_LEAST_ONCE,
        retain = true,
        feedback = RequestFeedback(1, 2, 3),
    )

    @Test
    fun settingsRoundTripPerCopyWithoutTouchingTheOriginal() {
        val store = WatchActionStore(TestPreferences().instance)
        val copy = store.addCopy(WatchAction.MQTT)
        store.forModule(WatchAction.MQTT).edit(write = MqttSettings(complete).configuration())
        val second = complete.copy(host = "10.0.0.2", tls = false, port = 1883, qos = MqttQos.AT_MOST_ONCE)
        store.forModule(copy).edit(write = MqttSettings(second).configuration())

        assertEquals(complete, MqttSettings.load(store.forModule(WatchAction.MQTT)).request)
        assertEquals(second, MqttSettings.load(store.forModule(copy)).request)
        val binding = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), copy)
        assertEquals(listOf(binding), AssignmentCodec.decode(AssignmentCodec.encode(listOf(binding))))
        assertEquals(WatchAction.MQTT, WatchAction.valueOf("MQTT"))
    }

    @Test
    fun clientIdIsGeneratedUntilSavedAndASavedEmptyIdStaysEmpty() {
        val store = WatchActionStore(TestPreferences().instance)
        val first = MqttSettings.load(store).request.clientId
        assertTrue(first.matches(Regex("kronaby-[0-9a-f]{12}")))
        assertNotEquals(first, MqttSettings.load(store).request.clientId)

        store.edit(write = MqttSettings(MqttRequest(clientId = first)).configuration())
        assertEquals(first, MqttSettings.load(store).request.clientId)
        store.edit(write = MqttSettings(MqttRequest(clientId = "")).configuration())
        assertEquals("", MqttSettings.load(store).request.clientId)
    }

    @Test
    fun validationNamesTheFirstProblem() {
        assertNull(complete.problem)
        assertNull(complete.copy(username = "", password = "", clientId = "", payload = "").problem)
        val cases = mapOf(
            complete.copy(host = "") to MqttProblem.HOST,
            complete.copy(host = "mqtt://broker") to MqttProblem.HOST,
            complete.copy(host = "broker name") to MqttProblem.HOST,
            complete.copy(port = 0) to MqttProblem.PORT,
            complete.copy(port = 65_536) to MqttProblem.PORT,
            complete.copy(topic = "") to MqttProblem.TOPIC,
            complete.copy(topic = "home/+/set") to MqttProblem.TOPIC,
            complete.copy(topic = "home/#") to MqttProblem.TOPIC,
            complete.copy(payload = "x".repeat(65_537)) to MqttProblem.PAYLOAD,
            complete.copy(clientId = "x".repeat(65_536)) to MqttProblem.CLIENT_ID,
            complete.copy(username = "") to MqttProblem.PASSWORD,
        )
        for ((request, problem) in cases) assertEquals(problem, request.problem)
    }

    @Test
    fun tlsMovesOnlyDefaultPortsAndSecretsAreRedacted() {
        val plain = MqttRequest()
        assertEquals(8883, plain.withTls(true).port)
        assertEquals(1883, plain.withTls(true).withTls(false).port)
        assertEquals(1884, plain.copy(port = 1884).withTls(true).port)
        assertTrue("example-password" !in complete.toString())
        assertTrue("example-password" !in MqttSettings(complete).toString())
    }
}

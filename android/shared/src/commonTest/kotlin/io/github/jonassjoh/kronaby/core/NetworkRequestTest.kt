package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.FeatureRegistry
import io.github.jonassjoh.kronaby.core.actions.MqttFeature
import io.github.jonassjoh.kronaby.core.actions.RequestStage
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WebhookFeature
import io.github.jonassjoh.kronaby.core.actions.parseRequestHeaders
import io.github.jonassjoh.kronaby.core.actions.performNetworkRequest
import io.github.jonassjoh.kronaby.core.actions.performWithFeedback
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NetworkRequestTest {
    @Test
    fun headersPreserveDuplicatesAndValueColonsButRejectInjectionAndFraming() {
        val headers = checkNotNull(parseRequestHeaders("Authorization: Bearer example\r\nX-Test: a:b\nX-Test: c"))
        assertEquals(listOf("Bearer example", "a:b", "c"), headers.map { it.value })
        for (invalid in listOf("not a header", "Bad Name: x", "X: a\rb", "Host: other", "Content-Length: 2")) {
            assertNull(parseRequestHeaders(invalid))
        }
        assertNotNull(parseRequestHeaders(""))
    }

    @Test
    fun statusAndNetworkFailureHaveOneTerminalFeedbackAndNoRetries() = runTest {
        for (status in listOf(200, 204, 302, 400, 503, null)) {
            var attempts = 0
            val stages = mutableListOf<RequestStage>()
            val result = performNetworkRequest(
                request = {
                    attempts++
                    status ?: error("Network failure")
                },
                feedback = { stages += it },
            )
            assertEquals(1, attempts)
            assertEquals(status, result.status)
            assertEquals(
                listOf(RequestStage.START, if (result.successful) RequestStage.SUCCESS else RequestStage.ERROR),
                stages,
            )
        }
    }

    @Test
    fun genericFeedbackUsesTheCallersSuccessRuleAndFallback() = runTest {
        val stages = mutableListOf<RequestStage>()
        assertEquals("ok", performWithFeedback({ "ok" }, "failed", { it == "ok" }, { stages += it }))
        assertEquals("refused", performWithFeedback({ "refused" }, "failed", { it == "ok" }, { stages += it }))
        assertEquals("failed", performWithFeedback({ error("Network") }, "failed", { it == "ok" }, { stages += it }))
        assertEquals(
            listOf(
                RequestStage.START,
                RequestStage.SUCCESS,
                RequestStage.START,
                RequestStage.ERROR,
                RequestStage.START,
                RequestStage.ERROR,
            ),
            stages,
        )
    }

    @Test
    fun cancellationDoesNotEmitFailureOrRetry() = runTest {
        val stages = mutableListOf<RequestStage>()
        try {
            performNetworkRequest({ throw CancellationException() }, { stages += it })
            error("Cancellation swallowed")
        } catch (_: CancellationException) {
            assertEquals(listOf(RequestStage.START), stages)
        }
    }

    @Test
    fun exactAssignmentsMissingCommandsAndCentralDisableRemainEnforced() {
        var supported = true
        val commands = object : WatchCommandClient {
            override fun hasCommand(command: WatchCommand) = supported && command == WatchCommand.BUTTON
            override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) = Unit
        }
        for (action in listOf(WatchAction.WEBHOOK, WatchAction.IFTTT, WatchAction.MQTT)) {
            val feature = if (action == WatchAction.MQTT) {
                MqttFeature(commands, action)
            } else {
                WebhookFeature(commands, action)
            }
            val assignment = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.DOUBLE_PRESS), action)
            assertTrue(feature.requested(WatchButtonEvent(0, 3), assignment))
            listOf(WatchButtonEvent(2, 3), WatchButtonEvent(0, 12), WatchButtonEvent(99, 3), WatchButtonEvent(0, 99))
                .forEach { assertFalse(feature.requested(it, assignment)) }
            assertFalse(feature.requested(WatchButtonEvent(0, 3), assignment.copy(action = WatchAction.TALLY_COUNTER)))
            var calls = 0
            FeatureRegistry(listOf(feature)) {
                false
            }.dispatchButtonEvent(WatchButtonEvent(0, 3), null) { _, _ -> calls++ }
            assertEquals(0, calls)
            supported = false
            assertFalse(feature.requested(WatchButtonEvent(0, 3), assignment))
            supported = true
        }
    }
}

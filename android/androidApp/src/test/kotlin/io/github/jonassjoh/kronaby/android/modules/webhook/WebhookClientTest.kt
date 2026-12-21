package io.github.jonassjoh.kronaby.android.modules.webhook

import com.sun.net.httpserver.HttpServer
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WebhookClientTest {
    @Test
    fun patchCustomHeadersAndBodyReachALocalServerOnce() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var method = ""
        var body = ""
        var values = emptyList<String>()
        val attempts = AtomicInteger()
        server.createContext("/action") { exchange ->
            attempts.incrementAndGet()
            method = exchange.requestMethod
            body = exchange.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }
            values = exchange.requestHeaders["X-Custom"].orEmpty()
            exchange.sendResponseHeaders(204, -1)
            exchange.close()
        }
        server.start()
        try {
            val result = OkHttpWebhookClient().execute(
                WebhookRequest(
                    "http://127.0.0.1:${server.address.port}/action",
                    "PATCH",
                    "X-Custom: first\nX-Custom: second\nContent-Type: application/json",
                    "{\"enabled\":true}",
                ),
            )
            assertEquals(204, result)
            assertEquals("PATCH", method)
            assertEquals("{\"enabled\":true}", body)
            assertEquals(listOf("first", "second"), values)
            assertEquals(1, attempts.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun redirectsAndRetryAfterErrorsNeverProduceAFollowUp() = runTest {
        for (code in listOf(302, 408, 421, 503)) {
            val attempts = AtomicInteger()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            server.createContext("/") { exchange ->
                attempts.incrementAndGet()
                exchange.responseHeaders.add("Retry-After", "0")
                exchange.responseHeaders.add("Location", "/other")
                exchange.sendResponseHeaders(code, -1)
                exchange.close()
            }
            server.start()
            try {
                val status = OkHttpWebhookClient().execute(
                    WebhookRequest(
                        "http://127.0.0.1:${server.address.port}/",
                    ),
                )
                assertEquals(code, status)
                assertEquals(1, attempts.get())
            } finally {
                server.stop(0)
            }
        }
    }

    @Test
    fun cancellationClosesTheCallAndDoesNotReplayIt() = runTest {
        val arrived = CountDownLatch(1)
        val release = CountDownLatch(1)
        val attempts = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            attempts.incrementAndGet()
            arrived.countDown()
            release.await(5, TimeUnit.SECONDS)
            exchange.close()
        }
        server.start()
        try {
            val call = async {
                OkHttpWebhookClient().execute(
                    WebhookRequest(
                        "http://127.0.0.1:${server.address.port}/",
                        method = "POST",
                        body = "one",
                    ),
                )
            }
            runCurrent()
            assertTrue(arrived.await(5, TimeUnit.SECONDS))
            call.cancel()
            try {
                call.await()
            } catch (_: CancellationException) { }
            assertEquals(1, attempts.get())
        } finally {
            release.countDown()
            server.stop(0)
        }
    }

    @Test
    fun iftttEmptyPayloadAndOptionalFeedbackUseSharedInfrastructure() = runTest {
        var captured: WebhookRequest? = null
        val service = IftttWebhookClient {
            captured = it
            200
        }
        assertEquals(200, service.execute(iftttRequest("event", "test-key", WebhookRequest())))
        assertEquals("{}", captured?.body)
        var writes = 0
        var eligible = true
        val watch = object : WatchCommandClient {
            override fun hasCommand(command: WatchCommand) = command != WatchCommand.REMOTE_DATA_CONFIG
            override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
                writes++
            }
        }
        sendWatchFeedback(watch, 2, { eligible }, { error("Unexpected BLE failure") })
        assertEquals(1, writes)
        eligible = false
        sendWatchFeedback(watch, 3, { eligible }, { error("Unexpected BLE failure") })
        assertEquals(1, writes)
    }
}

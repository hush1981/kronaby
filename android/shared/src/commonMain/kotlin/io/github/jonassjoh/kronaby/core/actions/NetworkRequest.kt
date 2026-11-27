package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import kotlinx.coroutines.CancellationException

class WebhookFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.WEBHOOK) :
    ButtonActionFeature(watch, action)

enum class RequestStage { START, SUCCESS, ERROR }

data class RequestFeedback(val start: Int = 0, val success: Int = 0, val error: Int = 0) {
    init {
        require(listOf(start, success, error).all { it in 0..5 })
    }
    fun count(stage: RequestStage): Int = when (stage) {
        RequestStage.START -> start
        RequestStage.SUCCESS -> success
        RequestStage.ERROR -> error
    }
}

data class RequestOutcome(val status: Int?) {
    val successful: Boolean get() = status != null && status in 200..299
}

class MqttFeature(watch: WatchCommandClient, action: WatchAction = WatchAction.MQTT) :
    ButtonActionFeature(watch, action)

/** One attempt. Cancellation is not a failure notification and never retries an uncertain side effect. */
suspend fun performNetworkRequest(
    request: suspend () -> Int,
    feedback: suspend (RequestStage) -> Unit,
): RequestOutcome = performWithFeedback(
    attempt = { RequestOutcome(request()) },
    failed = RequestOutcome(null),
    successful = { it.successful },
    feedback = feedback,
)

/** Shared stages for network actions: start pulse, one attempt, then a success or error pulse. */
suspend fun <T> performWithFeedback(
    attempt: suspend () -> T,
    failed: T,
    successful: (T) -> Boolean,
    feedback: suspend (RequestStage) -> Unit,
): T {
    feedback(RequestStage.START)
    val result = try {
        attempt()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        failed
    }
    feedback(if (successful(result)) RequestStage.SUCCESS else RequestStage.ERROR)
    return result
}

data class RequestHeader(val name: String, val value: String) {
    override fun toString(): String = "RequestHeader(<redacted>)"
}

/** Header lines preserve duplicate names and colons inside values. Framing is owned by the HTTP client. */
fun parseRequestHeaders(text: String): List<RequestHeader>? {
    if (text.length > MAX_HEADER_CHARACTERS) return null
    val result = mutableListOf<RequestHeader>()
    for (raw in text.split('\n')) {
        val line = raw.removeSuffix("\r")
        if (line.isBlank()) continue
        val separator = line.indexOf(':')
        if (separator <= 0) return null
        val name = line.substring(0, separator)
        val value = line.substring(separator + 1).trim(' ', '\t')
        if (!isHttpToken(name) || value.any { it.code !in 32..126 && it != '\t' } ||
            name.lowercase() in setOf("host", "content-length", "transfer-encoding", "connection", "upgrade")
        ) {
            return null
        }
        result += RequestHeader(name, value)
    }
    return result.takeIf { it.size <= MAX_HEADER_COUNT }
}

fun isHttpToken(value: String): Boolean = value.isNotEmpty() && value.all {
    it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "!#$%&'*+-.^_`|~"
}

const val MAX_HEADER_CHARACTERS = 16_384
const val MAX_HEADER_COUNT = 64
const val MAX_REQUEST_BODY_CHARACTERS = 65_536

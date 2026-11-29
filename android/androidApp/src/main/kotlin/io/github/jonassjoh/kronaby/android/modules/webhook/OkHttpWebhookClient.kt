package io.github.jonassjoh.kronaby.android.modules.webhook

import io.github.jonassjoh.kronaby.android.net.SharedHttp
import io.github.jonassjoh.kronaby.core.actions.parseRequestHeaders
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

fun interface WebhookClient {
    suspend fun execute(request: WebhookRequest): Int
}

/** No cookies, redirects, authentication follow-ups or automatic retries of side effects. */
class OkHttpWebhookClient : WebhookClient {
    override suspend fun execute(request: WebhookRequest): Int {
        require(request.valid) { "Invalid webhook configuration" }
        val builder = Request.Builder().url(request.url)
        checkNotNull(parseRequestHeaders(request.headers)).forEach { builder.addHeader(it.name, it.value) }
        val body = if (request.body.isNotEmpty() ||
            request.method in setOf("POST", "PUT", "PATCH", "PROPPATCH", "REPORT")
        ) {
            request.body.toByteArray(Charsets.UTF_8).toRequestBody()
        } else {
            null
        }
        val call = webhookHttp.newCall(builder.method(request.method, body).build())
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!continuation.isActive) return
                    if (e is TerminalHttpStatus) {
                        continuation.resume(e.status)
                    } else {
                        continuation.resumeWithException(IOException("Webhook network request failed"))
                    }
                }
                override fun onResponse(call: Call, response: Response) {
                    val status = response.use { it.code }
                    if (continuation.isActive) continuation.resume(status)
                }
            })
        }
    }
}

private class TerminalHttpStatus(val status: Int) : IOException("HTTP $status")

// Every webhook and IFTTT action, each copy and each watch slot shares this client; the first request builds it.
private val webhookHttp: OkHttpClient by lazy {
    SharedHttp.client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            // These statuses can otherwise cause library follow-ups even without connection retries.
            if (response.code in setOf(408, 421, 503)) {
                val status = response.code
                response.close()
                throw TerminalHttpStatus(status)
            }
            response
        }.build()
}

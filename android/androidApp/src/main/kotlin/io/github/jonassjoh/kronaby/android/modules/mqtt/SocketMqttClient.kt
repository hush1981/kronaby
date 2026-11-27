package io.github.jonassjoh.kronaby.android.modules.mqtt

import io.github.jonassjoh.kronaby.core.mqtt.ConnackCode
import io.github.jonassjoh.kronaby.core.mqtt.MqttOutcome
import io.github.jonassjoh.kronaby.core.mqtt.MqttPackets
import io.github.jonassjoh.kronaby.core.mqtt.MqttProtocolException
import io.github.jonassjoh.kronaby.core.mqtt.MqttQos
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

fun interface MqttClient {
    suspend fun publish(request: MqttRequest): MqttOutcome
}

/**
 * Connect, publish once, disconnect. No session, subscription, retry or reconnect. Errors never carry the request,
 * so credentials and payloads cannot reach logs or messages.
 */
class SocketMqttClient(
    private val connectTimeoutMillis: Int = CONNECT_TIMEOUT_MILLIS,
    private val readTimeoutMillis: Int = READ_TIMEOUT_MILLIS,
    private val totalTimeoutMillis: Long = TOTAL_TIMEOUT_MILLIS,
    private val tlsFactory: () -> SSLSocketFactory = { SSLSocketFactory.getDefault() as SSLSocketFactory },
) : MqttClient {
    override suspend fun publish(request: MqttRequest): MqttOutcome {
        require(request.problem == null) { "Invalid MQTT configuration" }
        return withContext(Dispatchers.IO) {
            val socket = Socket()
            try {
                withTimeoutOrNull(totalTimeoutMillis) { closingOnCancel(socket) { exchange(socket, request) } }
                    ?: MqttOutcome.TIMEOUT
            } finally {
                socket.closeQuietly()
            }
        }
    }

    /** Blocking socket calls ignore coroutine cancellation, so closing the socket is what interrupts them. */
    private suspend fun <T> closingOnCancel(socket: Socket, block: () -> T): T = coroutineScope {
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                socket.closeQuietly()
            }
        }
        try {
            block()
        } finally {
            watcher.cancel()
        }
    }

    private fun exchange(plain: Socket, request: MqttRequest): MqttOutcome {
        try {
            plain.connect(InetSocketAddress(request.host, request.port), connectTimeoutMillis)
            plain.soTimeout = readTimeoutMillis
        } catch (_: SocketTimeoutException) {
            return MqttOutcome.TIMEOUT
        } catch (_: IOException) {
            return MqttOutcome.CONNECTION_FAILED
        }
        return try {
            val socket = if (request.tls) secure(plain, request.host) else plain
            socket.use { session(it, request) }
        } catch (_: SSLException) {
            MqttOutcome.TLS_FAILED
        } catch (_: SocketTimeoutException) {
            MqttOutcome.TIMEOUT
        } catch (_: MqttProtocolException) {
            MqttOutcome.PROTOCOL_ERROR
        } catch (_: IOException) {
            MqttOutcome.CONNECTION_FAILED
        }
    }

    private fun secure(plain: Socket, host: String): Socket {
        val socket = tlsFactory().createSocket(plain, host, plain.port, true) as SSLSocket
        // The system trust store validates the chain; this adds the same host-name check HTTPS uses.
        socket.sslParameters = socket.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
        socket.soTimeout = readTimeoutMillis
        socket.startHandshake()
        return socket
    }

    private fun session(socket: Socket, request: MqttRequest): MqttOutcome {
        val output = socket.getOutputStream()
        val input = socket.getInputStream()
        output.write(
            MqttPackets.connect(
                request.clientId,
                request.username.ifEmpty { null },
                request.password.ifEmpty { null },
            ),
        )
        output.flush()

        val connack = MqttPackets.parseConnack(readPacket(input))
        if (connack != ConnackCode.ACCEPTED) return MqttOutcome.fromConnack(connack)

        output.write(
            MqttPackets.publish(request.topic, request.payload.encodeToByteArray(), request.qos, request.retain),
        )
        output.flush()
        if (request.qos == MqttQos.AT_LEAST_ONCE &&
            MqttPackets.parsePuback(readPacket(input)) != MqttPackets.PACKET_ID
        ) {
            throw MqttProtocolException("PUBACK for another packet")
        }

        // The message is already accepted; a failed goodbye does not change the result.
        try {
            output.write(MqttPackets.disconnect())
            output.flush()
        } catch (_: IOException) {
        }
        return MqttOutcome.PUBLISHED
    }

    /** Reads one whole packet. Only short acknowledgements are expected, so larger packets are refused. */
    private fun readPacket(input: InputStream): ByteArray {
        val header = input.readByte()
        var lengthBytes = byteArrayOf()
        val length = MqttPackets.decodeRemainingLength {
            input.readByte().also { lengthBytes += it.toByte() }
        }
        if (length > MAX_ACK_LENGTH) throw MqttProtocolException("Unexpected packet")
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = input.read(body, read, length - read)
            if (count < 0) throw EOFException()
            read += count
        }
        return byteArrayOf(header.toByte()) + lengthBytes + body
    }

    private fun InputStream.readByte(): Int {
        val value = read()
        if (value < 0) throw EOFException()
        return value
    }

    private fun Socket.closeQuietly() {
        try {
            close()
        } catch (_: IOException) {
        }
    }

    companion object {
        const val CONNECT_TIMEOUT_MILLIS = 10_000
        const val READ_TIMEOUT_MILLIS = 10_000
        const val TOTAL_TIMEOUT_MILLIS = 20_000L
        private const val MAX_ACK_LENGTH = 16
    }
}

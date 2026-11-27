package io.github.jonassjoh.kronaby.core.mqtt

/*
 * The MQTT 3.1.1 subset needed to publish one message: CONNECT, CONNACK, PUBLISH (QoS 0/1), PUBACK, DISCONNECT.
 * Section numbers refer to the OASIS MQTT Version 3.1.1 standard. Hand-written because the subset is tiny and the
 * maintained Java clients bring large runtime dependencies; see docs/features/mqtt.md.
 */

enum class MqttQos(val level: Int) {
    AT_MOST_ONCE(0),
    AT_LEAST_ONCE(1),
    ;

    companion object {
        fun fromLevel(level: Int): MqttQos = entries.firstOrNull { it.level == level } ?: AT_MOST_ONCE
    }
}

/** CONNACK return codes, section 3.2.2.3. */
enum class ConnackCode(val code: Int) {
    ACCEPTED(0),
    UNACCEPTABLE_PROTOCOL_VERSION(1),
    IDENTIFIER_REJECTED(2),
    SERVER_UNAVAILABLE(3),
    BAD_USERNAME_OR_PASSWORD(4),
    NOT_AUTHORIZED(5),
}

class MqttProtocolException(message: String) : Exception(message)

object MqttPackets {
    const val DEFAULT_PORT = 1883
    const val DEFAULT_TLS_PORT = 8883
    const val MAX_STRING_BYTES = 65_535
    const val MAX_REMAINING_LENGTH = 268_435_455

    /** Only covers the short connection; the client disconnects right after publishing. */
    const val KEEP_ALIVE_SECONDS = 60

    /** One publish per connection, so the identifier never needs to change. */
    const val PACKET_ID = 1

    private const val CONNECT = 0x10
    private const val CONNACK = 0x20
    private const val PUBLISH = 0x30
    private const val PUBACK = 0x40
    private const val DISCONNECT = 0xE0
    private const val PROTOCOL_LEVEL_3_1_1 = 4
    private const val FLAG_USERNAME = 0x80
    private const val FLAG_PASSWORD = 0x40
    private const val FLAG_CLEAN_SESSION = 0x02
    private const val FLAG_RETAIN = 0x01

    /** Variable-length "remaining length", section 2.2.3: 7 bits per byte, high bit = more bytes follow. */
    fun encodeRemainingLength(length: Int): ByteArray {
        require(length in 0..MAX_REMAINING_LENGTH) { "Remaining length out of range" }
        val out = ArrayList<Byte>(4)
        var value = length
        do {
            var digit = value % 128
            value /= 128
            if (value > 0) digit = digit or 0x80
            out += digit.toByte()
        } while (value > 0)
        return out.toByteArray()
    }

    /** Reads a remaining length from [next]; at most four bytes. */
    fun decodeRemainingLength(next: () -> Int): Int {
        var multiplier = 1
        var value = 0
        repeat(4) {
            val digit = next()
            value += (digit and 0x7F) * multiplier
            if (digit and 0x80 == 0) return value
            multiplier *= 128
        }
        throw MqttProtocolException("Malformed remaining length")
    }

    /** A UTF-8 string with a two-byte big-endian length prefix, section 1.5.3. */
    fun encodeString(value: String): ByteArray = encodeBinary(value.encodeToByteArray())

    fun connect(
        clientId: String,
        username: String? = null,
        password: String? = null,
        keepAliveSeconds: Int = KEEP_ALIVE_SECONDS,
    ): ByteArray {
        require(keepAliveSeconds in 0..0xFFFF)
        require(password == null || username != null) { "A password needs a username in MQTT 3.1.1" }
        var flags = FLAG_CLEAN_SESSION
        if (username != null) flags = flags or FLAG_USERNAME
        if (password != null) flags = flags or FLAG_PASSWORD
        val variableHeader = encodeString("MQTT") +
            byteArrayOf(PROTOCOL_LEVEL_3_1_1.toByte(), flags.toByte()) +
            uint16(keepAliveSeconds)
        var payload = encodeString(clientId)
        if (username != null) payload += encodeString(username)
        if (password != null) payload += encodeString(password)
        return packet(CONNECT, variableHeader + payload)
    }

    fun publish(
        topic: String,
        payload: ByteArray,
        qos: MqttQos,
        retain: Boolean,
        packetId: Int = PACKET_ID,
    ): ByteArray {
        require(validTopic(topic)) { "Invalid topic" }
        require(packetId in 1..0xFFFF)
        var header = PUBLISH or (qos.level shl 1)
        if (retain) header = header or FLAG_RETAIN
        val identifier = if (qos == MqttQos.AT_MOST_ONCE) byteArrayOf() else uint16(packetId)
        return packet(header, encodeString(topic) + identifier + payload)
    }

    fun disconnect(): ByteArray = byteArrayOf(DISCONNECT.toByte(), 0)

    /** CONNACK is always 4 bytes: type, length 2, session-present flags, return code. */
    fun parseConnack(packet: ByteArray): ConnackCode {
        if (packet.size != 4 || packet[0].toInt() and 0xFF != CONNACK || packet[1].toInt() != 2) {
            throw MqttProtocolException("Expected CONNACK")
        }
        if (packet[2].toInt() and 0xFE != 0) throw MqttProtocolException("Malformed CONNACK flags")
        val code = packet[3].toInt() and 0xFF
        return ConnackCode.entries.firstOrNull { it.code == code }
            ?: throw MqttProtocolException("Unknown CONNACK return code")
    }

    /** PUBACK is type 4, length 2, then the packet identifier being acknowledged. */
    fun parsePuback(packet: ByteArray): Int {
        if (packet.size != 4 || packet[0].toInt() and 0xFF != PUBACK || packet[1].toInt() != 2) {
            throw MqttProtocolException("Expected PUBACK")
        }
        return (packet[2].toInt() and 0xFF shl 8) or (packet[3].toInt() and 0xFF)
    }

    /** Topic names for PUBLISH must not be empty or contain wildcards or U+0000, sections 4.7.1 and 4.7.3. */
    fun validTopic(topic: String): Boolean = topic.isNotEmpty() && topic.none { it == '+' || it == '#' } &&
        validString(topic)

    fun validString(value: String): Boolean = '\u0000' !in value && value.encodeToByteArray().size <= MAX_STRING_BYTES

    private fun encodeBinary(bytes: ByteArray): ByteArray {
        require(bytes.size <= MAX_STRING_BYTES) { "String longer than 65,535 bytes" }
        return uint16(bytes.size) + bytes
    }

    private fun packet(header: Int, body: ByteArray): ByteArray =
        byteArrayOf(header.toByte()) + encodeRemainingLength(body.size) + body

    private fun uint16(value: Int): ByteArray = byteArrayOf((value shr 8).toByte(), value.toByte())
}

/** What happened to one publish attempt. Only [PUBLISHED] is a success. */
enum class MqttOutcome {
    PUBLISHED,
    CONNECTION_FAILED,
    TLS_FAILED,
    TIMEOUT,
    BAD_CREDENTIALS,
    NOT_AUTHORIZED,
    IDENTIFIER_REJECTED,
    BROKER_UNAVAILABLE,
    PROTOCOL_ERROR,
    ;

    companion object {
        fun fromConnack(code: ConnackCode): MqttOutcome = when (code) {
            ConnackCode.ACCEPTED -> PUBLISHED
            ConnackCode.UNACCEPTABLE_PROTOCOL_VERSION, ConnackCode.SERVER_UNAVAILABLE -> BROKER_UNAVAILABLE
            ConnackCode.IDENTIFIER_REJECTED -> IDENTIFIER_REJECTED
            ConnackCode.BAD_USERNAME_OR_PASSWORD -> BAD_CREDENTIALS
            ConnackCode.NOT_AUTHORIZED -> NOT_AUTHORIZED
        }
    }
}

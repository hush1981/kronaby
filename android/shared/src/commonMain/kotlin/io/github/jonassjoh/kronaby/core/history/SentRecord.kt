package io.github.jonassjoh.kronaby.core.history

import io.github.jonassjoh.kronaby.core.connection.SendReason
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.connection.SentCommand
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.toHex

/** One line of the sent history: a command and when its write ended. */
class SentRecord(val atMillis: Long, val sent: SentCommand) {
    /** Null for a command without a name in this app, such as the command map's. */
    val command: WatchCommand? = WatchCommand.entries.firstOrNull { it.wireName == sent.name }

    private val packet: Any? by lazy { runCatching { MessagePack.decode(sent.packet) }.getOrNull() }

    /** A read is `[command, argument]`, everything else `{command: value}`. */
    val reads: Boolean get() = packet is List<*>

    /** The value (or a read's argument) as plain numbers, true as 1; null when it holds anything else. */
    val numbers: List<Int>? by lazy {
        when (val decoded = packet) {
            is Map<*, *> -> numbers(decoded.values.singleOrNull())
            is List<*> -> numbers(decoded.takeIf { it.size == READ_FIELDS }?.last())
            else -> null
        }
    }

    /** The command as it was sent, for example `remote_data [90, 180]`; the bytes when the value is no numbers. */
    val text: String
        get() = (if (reads) "read " else "") + sent.name + " " + (numbers ?: sent.packet.toHex())

    /** "time, completed, reason, command, packet", separated by tabs. */
    fun encode(): String = listOf(
        atMillis.toString(),
        if (sent.completed) COMPLETED else NOT_COMPLETED,
        listOfNotNull(sent.reason?.source?.name, sent.reason?.detail).joinToString(":").replace(SEPARATORS, " "),
        sent.name.replace(SEPARATORS, " "),
        sent.packet.joinToString("") { byte -> (byte.toInt() and 0xff).toString(HEX).padStart(HEX_DIGITS, '0') },
    ).joinToString("\t")

    companion object {
        private const val COMPLETED = "1"
        private const val NOT_COMPLETED = "0"
        private const val HEX = 16
        private const val HEX_DIGITS = 2
        private const val FIELDS = 5
        private const val READ_FIELDS = 2
        private val SEPARATORS = Regex("[\\t\\r\\n]")

        /** Null for a line that was cut off or is no record at all. */
        fun decode(line: String): SentRecord? {
            val fields = line.split('\t')
            if (fields.size != FIELDS || fields[1] !in setOf(COMPLETED, NOT_COMPLETED) || fields[3].isBlank()) {
                return null
            }
            val atMillis = fields[0].toLongOrNull() ?: return null
            val packet = packet(fields[4]) ?: return null
            return SentRecord(atMillis, SentCommand(fields[3], packet, fields[1] == COMPLETED, reason(fields[2])))
        }

        // A source this version does not know leaves the command without a reason, not out of the history.
        private fun reason(text: String): SendReason? {
            val source = SendSource.entries.firstOrNull { it.name == text.substringBefore(':') } ?: return null
            return SendReason(source, text.substringAfter(':', "").ifEmpty { null })
        }

        private fun packet(hex: String): ByteArray? {
            if (hex.isEmpty() || hex.length % HEX_DIGITS != 0) return null
            return hex.chunked(HEX_DIGITS).map { digits -> digits.toIntOrNull(HEX)?.toByte() ?: return null }
                .toByteArray()
        }

        private fun numbers(value: Any?): List<Int>? = when (value) {
            is List<*> -> value.map { number(it) ?: return null }
            else -> number(value)?.let(::listOf)
        }

        private fun number(value: Any?): Int? = when (value) {
            is Long -> value.toInt().takeIf { it.toLong() == value }
            is Boolean -> if (value) 1 else 0
            else -> null
        }
    }
}

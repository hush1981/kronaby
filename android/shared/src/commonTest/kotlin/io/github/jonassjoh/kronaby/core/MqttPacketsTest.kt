package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.mqtt.ConnackCode
import io.github.jonassjoh.kronaby.core.mqtt.MqttOutcome
import io.github.jonassjoh.kronaby.core.mqtt.MqttPackets
import io.github.jonassjoh.kronaby.core.mqtt.MqttProtocolException
import io.github.jonassjoh.kronaby.core.mqtt.MqttQos
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MqttPacketsTest {
    @Test
    fun remainingLengthUsesOneToFourBytesAtTheSpecBoundaries() {
        val cases = mapOf(
            0 to "00",
            127 to "7f",
            128 to "8001",
            16_383 to "ff7f",
            16_384 to "808001",
            2_097_151 to "ffff7f",
            2_097_152 to "80808001",
            MqttPackets.MAX_REMAINING_LENGTH to "ffffff7f",
        )
        for ((length, expected) in cases) {
            val encoded = MqttPackets.encodeRemainingLength(length)
            assertEquals(expected, encoded.hex(), "length $length")
            val input = encoded.iterator()
            assertEquals(length, MqttPackets.decodeRemainingLength { input.next().toInt() and 0xFF })
        }
        assertFailsWith<IllegalArgumentException> { MqttPackets.encodeRemainingLength(-1) }
        assertFailsWith<IllegalArgumentException> {
            MqttPackets.encodeRemainingLength(MqttPackets.MAX_REMAINING_LENGTH + 1)
        }
        val endless = listOf(0xFF, 0xFF, 0xFF, 0xFF, 0x01).iterator()
        assertFailsWith<MqttProtocolException> { MqttPackets.decodeRemainingLength { endless.next() } }
    }

    @Test
    fun connectWithoutCredentialsUsesCleanSessionAndKeepAlive() {
        val packet = MqttPackets.connect("kronaby-1", keepAliveSeconds = 60)

        assertEquals(
            "10" + "15" + "00044d515454" + "04" + "02" + "003c" + "0009" + "6b726f6e6162792d31",
            packet.hex(),
        )
    }

    @Test
    fun connectWithCredentialsSetsFlagsAndAppendsThemInOrder() {
        val packet = MqttPackets.connect("c", username = "u", password = "pw", keepAliveSeconds = 10)

        assertEquals(
            "10" + "14" + "00044d515454" + "04" + "c2" + "000a" + "000163" + "000175" + "00027077",
            packet.hex(),
        )
        assertEquals("82", MqttPackets.connect("c", username = "u").hex().substring(18, 20))
        assertFailsWith<IllegalArgumentException> { MqttPackets.connect("c", password = "pw") }
    }

    @Test
    fun publishQos0AndQos1WithRetainAndUtf8() {
        val qos0 = MqttPackets.publish("a/b", "on".encodeToByteArray(), MqttQos.AT_MOST_ONCE, retain = false)
        assertEquals("30" + "07" + "0003612f62" + "6f6e", qos0.hex())

        val qos1 = MqttPackets.publish("a/b", "on".encodeToByteArray(), MqttQos.AT_LEAST_ONCE, retain = true, 7)
        assertEquals("33" + "09" + "0003612f62" + "0007" + "6f6e", qos1.hex())

        val unicode = MqttPackets.publish("å", byteArrayOf(), MqttQos.AT_MOST_ONCE, retain = true)
        assertEquals("31" + "04" + "0002c3a5", unicode.hex())
    }

    @Test
    fun publishWithLongPayloadUsesMultiByteLength() {
        val payload = ByteArray(16_384 - 5)
        val packet = MqttPackets.publish("abc", payload, MqttQos.AT_MOST_ONCE, retain = false)

        assertContentEquals(byteArrayOf(0x30, 0x80.toByte(), 0x80.toByte(), 0x01), packet.copyOfRange(0, 4))
        assertEquals(1 + 3 + 16_384, packet.size)
    }

    @Test
    fun disconnectIsTwoBytes() {
        assertEquals("e000", MqttPackets.disconnect().hex())
    }

    @Test
    fun connackReturnCodesMapToOutcomes() {
        assertEquals(ConnackCode.ACCEPTED, MqttPackets.parseConnack(bytes(0x20, 2, 0, 0)))
        assertEquals(ConnackCode.ACCEPTED, MqttPackets.parseConnack(bytes(0x20, 2, 1, 0)))
        val expected = mapOf(
            1 to MqttOutcome.BROKER_UNAVAILABLE,
            2 to MqttOutcome.IDENTIFIER_REJECTED,
            3 to MqttOutcome.BROKER_UNAVAILABLE,
            4 to MqttOutcome.BAD_CREDENTIALS,
            5 to MqttOutcome.NOT_AUTHORIZED,
        )
        for ((code, outcome) in expected) {
            assertEquals(outcome, MqttOutcome.fromConnack(MqttPackets.parseConnack(bytes(0x20, 2, 0, code))))
        }
        assertEquals(MqttOutcome.PUBLISHED, MqttOutcome.fromConnack(ConnackCode.ACCEPTED))
    }

    @Test
    fun malformedConnackAndPubackAreRejected() {
        listOf(
            bytes(0x20, 2, 0),
            bytes(0x30, 2, 0, 0),
            bytes(0x20, 3, 0, 0),
            bytes(0x20, 2, 2, 0),
            bytes(0x20, 2, 0, 6),
        )
            .forEach { assertFailsWith<MqttProtocolException> { MqttPackets.parseConnack(it) } }

        assertEquals(1, MqttPackets.parsePuback(bytes(0x40, 2, 0, 1)))
        assertEquals(0x1234, MqttPackets.parsePuback(bytes(0x40, 2, 0x12, 0x34)))
        listOf(bytes(0x40, 2, 0), bytes(0x20, 2, 0, 1), bytes(0x40, 3, 0, 1))
            .forEach { assertFailsWith<MqttProtocolException> { MqttPackets.parsePuback(it) } }
    }

    @Test
    fun topicValidationRejectsWildcardsEmptyNulAndOversizedTopics() {
        assertTrue(MqttPackets.validTopic("kronaby/button"))
        assertTrue(MqttPackets.validTopic("/"))
        assertTrue(MqttPackets.validTopic("a".repeat(MqttPackets.MAX_STRING_BYTES)))
        assertFalse(MqttPackets.validTopic(""))
        assertFalse(MqttPackets.validTopic("home/+/light"))
        assertFalse(MqttPackets.validTopic("home/#"))
        assertFalse(MqttPackets.validTopic("a\u0000b"))
        assertFalse(MqttPackets.validTopic("a".repeat(MqttPackets.MAX_STRING_BYTES + 1)))
        // Three bytes each in UTF-8, so 21,846 characters exceed the byte limit.
        assertFalse(MqttPackets.validTopic("€".repeat(21_846)))
        assertFailsWith<IllegalArgumentException> {
            MqttPackets.publish("a/#", byteArrayOf(), MqttQos.AT_MOST_ONCE, retain = false)
        }
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    private fun ByteArray.hex(): String = joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
}

package io.github.jonassjoh.kronaby.core

import com.ensarsarajcic.kotlinx.serialization.msgpack.MsgPack
import com.ensarsarajcic.kotlinx.serialization.msgpack.MsgPackNullableDynamicSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull

/** Characterizes candidate 0.6.1; acceptance here does not imply production suitability. */
class MessagePackLibraryEvaluationTest {
    private fun decode(vararg bytes: Int): Any? =
        MsgPack.decodeFromByteArray(MsgPackNullableDynamicSerializer, bytes.map(Int::toByte).toByteArray())

    @Test
    fun decodesCommandMapWithNumericKeys() {
        val envelope = decode(0x81, 0, 0x81, 0x48, 0xa1, 0x76) as Map<*, *>
        val commands = envelope.values.single() as Map<*, *>
        assertEquals(72, (commands.keys.single() as Number).toInt())
        assertEquals("v", commands.values.single())
    }

    @Test
    fun decodesNilTerminatorAndHeterogeneousEvents() {
        assertNull((decode(0x81, 0, 0xc0) as Map<*, *>).values.single())
        assertEquals(listOf(true, null, "x"), decode(0x93, 0xc3, 0xc0, 0xa1, 0x78))
    }

    @Test
    fun rejectsTruncatedString() {
        assertFails { decode(0xa2, 0x61) }
    }

    @Test
    fun acceptsTrailingValueSoCallerNeedsAnAdditionalBoundaryCheck() {
        assertEquals(1.toByte(), decode(1, 2))
    }

    @Test
    fun overwritesDuplicateMapKeysSoPostDecodeValidationCannotRecoverThem() {
        val result = decode(0x82, 1, 2, 1, 3) as Map<*, *>
        assertEquals(1, result.size)
        assertEquals(3.toByte(), result.values.single())
    }

    @Test
    fun integerKeyTypesDependOnWireWidthSoKeysNeedNormalization() {
        val compact = (decode(0x81, 1, 0xc0) as Map<*, *>).keys.single()
        val wide = (decode(0x81, 0xd2, 0, 0, 0, 1, 0xc0) as Map<*, *>).keys.single()
        assertEquals(Byte::class, compact!!::class)
        assertEquals(Int::class, wide!!::class)
    }
}

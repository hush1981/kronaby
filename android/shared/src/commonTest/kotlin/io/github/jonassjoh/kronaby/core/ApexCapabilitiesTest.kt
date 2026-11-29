package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ApexCapabilitiesTest {
    @Test
    fun apexModelHasKnownFallbackLayout() {
        val apex = DialCapabilities.forModel("A1003-7632")
        assertEquals(3, apex?.faceCount)
        assertEquals(setOf(1), apex?.hundredScaleDials)
        assertEquals(setOf(2), apex?.weekdayScaleDials)
        assertEquals(true, apex?.remoteDataFix)
        assertNull(DialCapabilities.forModel("A1000-1600"))
        assertNull(DialCapabilities.forModel(null))
    }

    @Test
    fun extraFacesAndUnknownThirdFieldAreTolerated() {
        val face = listOf(listOf(4320L, 4320L), 1L, 42L)
        val sub = listOf(listOf(360L), 8L, 99L)
        val parsed = DialCapabilities.parse(mapOf(21L to listOf(face, sub, sub, sub)))
        assertEquals(3, parsed.faceCount)
        assertEquals(listOf(2, 1, 1), parsed.handCounts)
        assertEquals(setOf(1, 2), parsed.hundredScaleDials)
    }
}

class ApexRealCapTest {
    // Captured from an Apex 43 mm (firmware 20180911.01.03): the map declares 24 entries but carries 25.
    private val raw = listOf(
        "81 07 de 00 18 03 c3 00 c3 19 c3 06 c3 08 c3 1b c3 14 c3 17 c3 04 c3 09",
        "c3 0a c3 0b c3 12 c3 0e c3 0f c3 13 c3 18 c3 1a c3 01 93 92 78 cc b4 91",
        "cc b4 91 cc b4 15 93 93 92 78 cc b4 05 00 93 91 cc b4 18 02 93 91 cc b4",
        "22 04 02 03 05 c3 07 c3 16 c3 18 c3",
    ).joinToString(" ").split(' ').map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun apexCapParsesWithTrailingBytesIgnored() {
        val fields = io.github.jonassjoh.kronaby.core.protocol.WatchProtocol.informationResponse(7, raw, lenient = true)
        val caps = DialCapabilities.parse(fields)
        assertEquals(3, caps.faceCount)
        assertEquals(listOf(2, 1, 1), caps.handCounts)
        assertEquals(true, caps.remoteDataFix)
        assertEquals(setOf(1), caps.hundredScaleDials)
        assertEquals(setOf(1), caps.dateScaleDials)
        assertEquals(setOf(2), caps.weekdayScaleDials)
        assertEquals(setOf(2), caps.twentyFourHourDials)
        assertEquals(2, io.github.jonassjoh.kronaby.core.protocol.MessagePack.decodeLenient(raw).second)
    }
}

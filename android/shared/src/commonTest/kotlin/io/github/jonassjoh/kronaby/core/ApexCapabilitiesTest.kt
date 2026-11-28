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

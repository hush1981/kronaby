package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialInput
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.dateDialAvailable
import io.github.jonassjoh.kronaby.core.dial.dialFeature
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DateDialTest {
    @Test
    fun nativeDateUsesDiscoveredCommandAndCoexistsWithOtherModes() {
        val feature = dialFeature(DialContent.DATE)
        assertEquals(0, feature.nativeMode)
        assertFalse(feature.usesWeather)
        assertNull(feature.render(DialSettings(content = DialContent.DATE), DialInput()))
        assertEquals(
            mapOf(307L to listOf(0L, 4L, 5L)),
            MessagePack.decode(WatchProtocol.defaultDials(307, listOf(0, 4, 5))),
        )
    }

    @Test
    fun dateNeedsClockAndNativeConfigurationButNoRemoteData() {
        val commands = mutableSetOf(WatchCommand.DATETIME, WatchCommand.DEFAULT_COMPLICATIONS)
        val caps = DialCapabilities(3, dateScaleDials = setOf(2))
        assertTrue(dateDialAvailable(caps, commands::contains, 0))
        assertFalse(dateDialAvailable(caps, commands::contains, 1))
        assertTrue(dateDialAvailable(caps, commands::contains, 2))
        assertFalse(dateDialAvailable(caps, commands::contains, -1))
        assertFalse(dateDialAvailable(caps, commands::contains, 3))
        commands += WatchCommand.SHOW_VIEW
        assertFalse(dateDialAvailable(caps, commands::contains, 0))
        commands -= WatchCommand.SHOW_VIEW
        commands -= WatchCommand.DATETIME
        assertFalse(dateDialAvailable(caps, commands::contains, 0))
        commands += WatchCommand.DATETIME
        commands -= WatchCommand.DEFAULT_COMPLICATIONS
        assertFalse(dateDialAvailable(caps, commands::contains, 0))
    }

    @Test
    fun dateScaleIsExplicitAndNeverAssumedForLegacySubdials() {
        val modern = DialCapabilities.parse(
            mapOf(21L to listOf(listOf(listOf(720L, 360L), 0L, 0L), listOf(listOf(360L), 24L, 0L))),
        )
        assertEquals(setOf(1), modern.dateScaleDials)
        assertEquals(setOf(1), modern.hundredScaleDials)
        val legacy = DialCapabilities.parse(mapOf(1L to listOf(listOf(720L, 360L), listOf(360L))))
        assertTrue(legacy.dateScaleDials.isEmpty())
        assertTrue(DialCapabilities().dateScaleDials.isEmpty())
    }
}

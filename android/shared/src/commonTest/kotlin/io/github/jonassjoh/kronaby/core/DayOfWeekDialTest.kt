package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialInput
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.DialWriter
import io.github.jonassjoh.kronaby.core.dial.dayOfWeekDialAvailable
import io.github.jonassjoh.kronaby.core.dial.dialFeature
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DayOfWeekDialTest {
    @Test
    fun weekdayRequiresAnExplicitSubdialScaleAndCalendarCommands() {
        val commands = mutableSetOf(WatchCommand.DATETIME, WatchCommand.DEFAULT_COMPLICATIONS)
        val caps = DialCapabilities(3, weekdayScaleDials = setOf(0, 2, 3))
        assertFalse(dayOfWeekDialAvailable(caps, commands::contains, 0))
        assertFalse(dayOfWeekDialAvailable(caps, commands::contains, 1))
        assertTrue(dayOfWeekDialAvailable(caps, commands::contains, 2))
        assertFalse(dayOfWeekDialAvailable(caps, commands::contains, 3))
        assertFalse(dayOfWeekDialAvailable(caps, commands::contains, -1))
        assertFalse(dayOfWeekDialAvailable(DialCapabilities(), commands::contains, 1))
        commands += WatchCommand.SHOW_VIEW
        assertFalse(dayOfWeekDialAvailable(caps, commands::contains, 2))
        commands -= WatchCommand.SHOW_VIEW
        commands -= WatchCommand.DATETIME
        assertFalse(dayOfWeekDialAvailable(caps, commands::contains, 2))
        commands += WatchCommand.DATETIME
        commands -= WatchCommand.DEFAULT_COMPLICATIONS
        assertFalse(dayOfWeekDialAvailable(caps, commands::contains, 2))
    }

    @Test
    fun weekdayAndDateScalesRemainIndependentAndLegacyNeverImpliesWeekdays() {
        val caps = DialCapabilities.parse(
            mapOf(
                21L to listOf(
                    listOf(listOf(720L, 360L), 0L, 0L),
                    listOf(listOf(360L), 32L, 0L),
                    listOf(listOf(360L), 24L, 0L),
                ),
            ),
        )
        assertEquals(setOf(1), caps.weekdayScaleDials)
        assertEquals(setOf(2), caps.dateScaleDials)
        assertEquals(setOf(2), caps.hundredScaleDials)
        val legacy = DialCapabilities.parse(mapOf(1L to listOf(listOf(720L, 360L), listOf(360L))))
        assertTrue(legacy.weekdayScaleDials.isEmpty())
    }

    @Test
    fun firmwareOwnsTheWeekdayAndWriterRestoresItAfterAnOverride() = runTest {
        val feature = dialFeature(DialContent.DAY_OF_WEEK)
        assertEquals(28, feature.nativeMode)
        assertFalse(feature.usesWeather)
        assertFalse(feature.usesPhoneBattery)
        assertNull(feature.render(DialSettings(content = DialContent.DAY_OF_WEEK), DialInput()))
        val packets = mutableListOf<Pair<WatchCommand, Any?>>()
        val client = object : WatchCommandClient {
            override fun hasCommand(command: WatchCommand) = command != WatchCommand.REMOTE_DATA_CONFIG
            override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) {
                packets += command to MessagePack.decode(encode(431))
            }
        }
        val writer = DialWriter(client) { 3 }
        writer.show(listOf(0, 28), null, null)
        writer.show(listOf(0, 4), null, null)
        writer.show(listOf(0, 28), null, null)
        assertEquals(
            List(3) { WatchCommand.DEFAULT_COMPLICATIONS },
            packets.map { it.first },
        )
        assertEquals(mapOf(431L to listOf(0L, 28L)), packets.first().second)
        assertEquals(packets.first(), packets.last())
    }
}

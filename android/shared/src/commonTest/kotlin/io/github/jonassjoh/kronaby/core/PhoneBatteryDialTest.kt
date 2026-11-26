package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.DialInput
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.dialFeature
import io.github.jonassjoh.kronaby.core.dial.phoneBatteryDialAvailable
import io.github.jonassjoh.kronaby.core.dial.phoneBatteryPercentage
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhoneBatteryDialTest {
    @Test
    fun rawLevelsAreNormalizedWithoutOverflowAndInvalidValuesStayUnknown() {
        assertEquals(0.0, phoneBatteryPercentage(0, 100))
        assertEquals(50.0, phoneBatteryPercentage(25, 50))
        assertEquals(100.0, phoneBatteryPercentage(Int.MAX_VALUE, Int.MAX_VALUE))
        assertEquals(100.0 / 3, phoneBatteryPercentage(1, 3))
        for ((level, scale) in listOf(-1 to 100, 101 to 100, 0 to 0, 0 to -1)) {
            assertNull(phoneBatteryPercentage(level, scale))
        }
    }

    @Test
    fun batteryUsesTheOfficialThreeDegreesPerPercentAndCeilingWithoutWeather() {
        val feature = dialFeature(DialContent.PHONE_BATTERY)
        assertTrue(feature.usesPhoneBattery)
        assertFalse(feature.usesWeather)
        assertNull(feature.nativeMode)
        for ((percent, angle) in listOf(0.0 to 0, 0.1 to 1, 25.0 to 75, 50.0 to 150, 99.9 to 300, 100.0 to 300)) {
            assertEquals(
                HandAngles(angle, angle),
                feature.render(DialSettings(), DialInput(phoneBatteryPercent = percent)),
            )
        }
    }

    @Test
    fun unavailableOrInvalidBatteryDoesNotProduceARealLookingZero() {
        val feature = dialFeature(DialContent.PHONE_BATTERY)
        assertNull(feature.render(DialSettings(), DialInput()))
        for (percent in listOf(-1.0, 101.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertNull(feature.render(DialSettings(), DialInput(phoneBatteryPercent = percent)))
        }
    }

    @Test
    fun supportNeedsRemoteFixCommandsAndCompatibleSlotButNoBatteryWatchCommand() {
        val commands = mutableSetOf(WatchCommand.DEFAULT_COMPLICATIONS, WatchCommand.REMOTE_DATA)
        val caps = DialCapabilities(3, true, hundredScaleDials = setOf(1))
        assertTrue(phoneBatteryDialAvailable(caps, commands::contains, 0))
        assertTrue(phoneBatteryDialAvailable(caps, commands::contains, 1))
        assertFalse(phoneBatteryDialAvailable(caps, commands::contains, 2))
        assertFalse(phoneBatteryDialAvailable(caps, commands::contains, -1))
        assertFalse(phoneBatteryDialAvailable(caps, commands::contains, 3))
        assertFalse(phoneBatteryDialAvailable(caps.copy(remoteDataFix = false), commands::contains, 0))
        commands += WatchCommand.SHOW_VIEW
        assertFalse(phoneBatteryDialAvailable(caps, commands::contains, 0))
        commands -= WatchCommand.SHOW_VIEW
        commands -= WatchCommand.REMOTE_DATA
        assertFalse(phoneBatteryDialAvailable(caps, commands::contains, 0))
        commands += WatchCommand.REMOTE_DATA
        commands -= WatchCommand.DEFAULT_COMPLICATIONS
        assertFalse(phoneBatteryDialAvailable(caps, commands::contains, 0))
    }
}

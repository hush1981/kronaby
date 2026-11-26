package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.calibration.CalibrationHand
import io.github.jonassjoh.kronaby.core.calibration.HandCalibration
import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HandCalibrationTest {
    @Test
    fun modeIsBooleanAndBothMovementFormatsUseDynamicIdsAndSignedIncrements() {
        assertEquals(mapOf(333L to true), MessagePack.decode(HandCalibration.mode(333, true)))
        assertEquals(mapOf(333L to false), MessagePack.decode(HandCalibration.mode(333, false)))
        assertEquals(
            mapOf(444L to listOf(2L, 1L, -10L)),
            MessagePack.decode(HandCalibration.move(444, WatchCommand.RECALIBRATE_HAND, CalibrationHand(2, 1), -10)),
        )
        assertEquals(
            mapOf(555L to listOf(5L, 1L)),
            MessagePack.decode(HandCalibration.move(555, WatchCommand.RECALIBRATE_MOVE, CalibrationHand(2, 1), 1)),
        )
        for (increment in listOf(0, 11, -11, Int.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException> {
                HandCalibration.move(444, WatchCommand.RECALIBRATE_HAND, CalibrationHand(0, 0), increment)
            }
        }
        assertFailsWith<IllegalArgumentException> { HandCalibration.mode(-1, true) }
        assertFailsWith<IllegalArgumentException> {
            HandCalibration.move(444, WatchCommand.RECALIBRATE_HAND, CalibrationHand(3, 0), 1)
        }
    }

    @Test
    fun handLayoutUsesReportedCountsAndNeverGuessesUnknownLegacyHands() {
        val caps = DialCapabilities.parse(mapOf(1L to listOf(listOf(720L, 360L), listOf(360L))))
        assertEquals(listOf(2, 1), caps.handCounts)
        assertEquals(
            listOf(CalibrationHand(0, 1, true), CalibrationHand(0, 0, true), CalibrationHand(1, 0)),
            HandCalibration.hands(caps),
        )
        assertTrue(HandCalibration.hands(DialCapabilities(faceCount = 2)).isEmpty())
        assertTrue(HandCalibration.hands(caps.copy(handCounts = listOf(2, 3))).isEmpty())
        assertTrue(HandCalibration.hands(caps.copy(faceCount = 1)).isEmpty())
    }

    @Test
    fun commandChoicePrefersReportedNewFormatAndExcludesDisplayWatches() {
        val commands = mutableSetOf(WatchCommand.RECALIBRATE, WatchCommand.RECALIBRATE_MOVE)
        assertEquals(WatchCommand.RECALIBRATE_MOVE, HandCalibration.command(commands::contains))
        commands += WatchCommand.RECALIBRATE_HAND
        assertEquals(WatchCommand.RECALIBRATE_HAND, HandCalibration.command(commands::contains))
        commands += WatchCommand.SHOW_VIEW
        assertNull(HandCalibration.command(commands::contains))
        commands -= WatchCommand.SHOW_VIEW
        commands -= WatchCommand.RECALIBRATE
        assertNull(HandCalibration.command(commands::contains))
    }
}

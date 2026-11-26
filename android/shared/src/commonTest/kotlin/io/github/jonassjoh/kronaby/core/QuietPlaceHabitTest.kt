package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.FeatureRegistry
import io.github.jonassjoh.kronaby.core.actions.HabitDay
import io.github.jonassjoh.kronaby.core.actions.HabitLog
import io.github.jonassjoh.kronaby.core.actions.PhoneActionFeature
import io.github.jonassjoh.kronaby.core.actions.SavedPlace
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import io.github.jonassjoh.kronaby.core.schedules.WatchQuietHours
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QuietPlaceHabitTest {
    @Test
    fun newPhoneActionsUseExactCopyBindingsCommandAvailabilityAndCentralEnabledFiltering() {
        for (base in listOf(WatchAction.HABIT_TRACKER, WatchAction.LOCATION_BOOKMARK, WatchAction.QUIET_CALL)) {
            var supported = true
            val watch = object : WatchCommandClient {
                override fun hasCommand(command: WatchCommand) = supported && command == WatchCommand.BUTTON
                override suspend fun send(command: WatchCommand, encode: (Int) -> ByteArray) = error("No watch writes")
            }
            val action = base.instance(2)
            val feature = PhoneActionFeature(watch, action)
            val binding = ActionAssignment(ActionTrigger(WatchButton.TOP, WatchGesture.PRESS), action)
            assertTrue(feature.requested(WatchButtonEvent(0, 1), binding))
            assertFalse(feature.requested(WatchButtonEvent(0, 1), binding.copy(action = base)))
            assertFalse(feature.requested(WatchButtonEvent(0, 12), binding))
            assertFalse(feature.requested(WatchButtonEvent(99, 1), binding))
            assertFalse(feature.requested(WatchButtonEvent(0, 99), binding))
            supported = false
            assertFalse(feature.requested(WatchButtonEvent(0, 1), binding))
            supported = true
            var enabled = false
            var dispatched = 0
            val registry = FeatureRegistry(listOf(feature)) { enabled }
            registry.dispatchButtonEvent(WatchButtonEvent(0, 1), null) { _, _ -> dispatched++ }
            enabled = true
            registry.dispatchButtonEvent(WatchButtonEvent(0, 1), WatchAction.TALLY_COUNTER) { _, _ -> dispatched++ }
            assertEquals(0, dispatched)
            registry.dispatchButtonEvent(WatchButtonEvent(0, 1), null) { _, _ -> dispatched++ }
            assertEquals(1, dispatched)
        }
    }

    @Test
    fun firmwareQuietHoursUseBooleanAndClockFieldsWithNoWeekdayMask() {
        assertEquals(
            mapOf(456L to listOf(true, 22L, 30L, 6L, 15L)),
            MessagePack.decode(WatchQuietHours(true, 22 * 60 + 30, 6 * 60 + 15).packet(456)),
        )
        assertEquals(
            mapOf(456L to listOf(false, 22L, 0L, 6L, 0L)),
            MessagePack.decode(WatchQuietHours().packet(456)),
        )
        for (invalid in listOf(
            WatchQuietHours(true, 0, 0),
            WatchQuietHours(true, -1, 30),
            WatchQuietHours(false, 1, 1440),
        )) {
            assertFalse(invalid.valid)
            assertFailsWith<IllegalArgumentException> { invalid.packet(456) }
        }
    }

    @Test
    fun habitLogResetsByCalendarDateRetainsHistoryAndBoundsCountsWithoutOverflow() {
        var rows = HabitLog.record(emptyList(), 20000)
        rows = HabitLog.record(rows, 20000)
        rows = HabitLog.record(rows, 20001)
        assertEquals(listOf(HabitDay(20001, 1), HabitDay(20000, 2)), rows)
        assertEquals(rows, HabitLog.decode(HabitLog.encode(rows)))
        repeat(40) { rows = HabitLog.record(rows, 20002L + it) }
        assertEquals(31, rows.size)
        assertEquals(20041L, rows.first().epochDay)
        assertFailsWith<IllegalArgumentException> { HabitLog.record(listOf(HabitDay(1, HabitLog.MAX_COUNT)), 1) }
        for (bad in listOf("", "2;", "1;1,-1", "1;1,1;1,2", "1;999999999999,1", "1;1,999999999999")) {
            assertNull(HabitLog.decode(bad))
        }
    }

    @Test
    fun savedPlacesRoundTripWithoutLoggingAndNeverAcceptInvalidCoordinatesOrFalseFreshness() {
        val place = SavedPlace(59.33, 18.06, 1500.0, 12345)
        assertEquals(place, SavedPlace.decode(place.encode()))
        assertEquals("SavedPlace(redacted)", place.toString())
        assertTrue(SavedPlace.recent(120000))
        assertFalse(SavedPlace.recent(-1))
        assertFalse(SavedPlace.recent(120001))
        for (bad in listOf("1;91;0;1;0", "1;0;181;1;0", "1;NaN;0;1;0", "1;0;0;-1;0", "1;0;0;1;-1", "bad")) {
            assertNull(SavedPlace.decode(bad))
        }
    }
}

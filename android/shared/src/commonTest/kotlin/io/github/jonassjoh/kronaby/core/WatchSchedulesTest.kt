package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import io.github.jonassjoh.kronaby.core.schedules.AlarmScheduleCodec
import io.github.jonassjoh.kronaby.core.schedules.MovingReminder
import io.github.jonassjoh.kronaby.core.schedules.WeeklyAlarm
import io.github.jonassjoh.kronaby.core.schedules.validAlarmSchedule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchSchedulesTest {
    @Test
    fun alarmsAreFlatTriplesAndDisabledRecordsStayOnThePhone() {
        val alarms = listOf(
            WeeklyAlarm(1, 7 * 60 + 30, WeeklyAlarm.WEEKDAYS),
            WeeklyAlarm(2, 23 * 60 + 59, 128),
            WeeklyAlarm(3, 1, enabled = false),
        )
        assertEquals(
            mapOf(259L to listOf(7L, 30L, 62L, 23L, 59L, 128L)),
            MessagePack.decode(WatchProtocol.alarms(259, alarms)),
        )
        assertEquals(mapOf(72L to emptyList<Long>()), MessagePack.decode(WatchProtocol.alarms(72, emptyList())))
        assertEquals(
            mapOf(72L to emptyList<Long>()),
            MessagePack.decode(WatchProtocol.alarms(72, listOf(WeeklyAlarm(1, 0, enabled = false)))),
        )
    }

    @Test
    fun isoWeekdaysAndEightAlarmLimitAreValidatedBeforeEncoding() {
        for (day in 1..7) assertTrue(WeeklyAlarm(1, 0, 1 shl day).valid)
        val full = (1..8).map { WeeklyAlarm(it, it * 60) }
        assertTrue(validAlarmSchedule(full))
        assertEquals(24, ((MessagePack.decode(WatchProtocol.alarms(3, full)) as Map<*, *>)[3L] as List<*>).size)
        for (mask in listOf(0, 1, 3, 255, 256, -2)) {
            assertFails { WatchProtocol.alarms(3, listOf(WeeklyAlarm(1, 0, mask))) }
        }
        assertFails { WatchProtocol.alarms(3, full + WeeklyAlarm(9, 0)) }
        assertFails { WatchProtocol.alarms(3, listOf(WeeklyAlarm(1, 0), WeeklyAlarm(1, 3))) }
        assertFalse(WeeklyAlarm(1, 1440).valid)
        assertFalse(WeeklyAlarm(1, -1).valid)
    }

    @Test
    fun localCodecPreservesIdsDisabledEntriesAndEmptySchedule() {
        val alarms = listOf(WeeklyAlarm(3, 0, 2, false), WeeklyAlarm(1, 1439))
        assertEquals(alarms, AlarmScheduleCodec.decode(AlarmScheduleCodec.encode(alarms)))
        assertEquals(emptyList(), AlarmScheduleCodec.decode(AlarmScheduleCodec.encode(emptyList())))
        assertFails { AlarmScheduleCodec.encode(listOf(WeeklyAlarm(1, 0, 0))) }
    }

    @Test
    fun malformedPreferencesCannotTurnIntoAValidClearRequest() {
        for (value in listOf("", "2;", "1;broken", "1;1,0,254,2", "1;1,0,0,1", "1;1,1440,2,1", "1;1,0,2,1;1,1,4,1")) {
            assertNull(AlarmScheduleCodec.decode(value))
        }
    }

    @Test
    fun stillnessUsesOnlyTheDocumentedPresetAndZeroDisablePayload() {
        assertEquals(
            mapOf(401L to listOf(60L, 10L, 8L, 19L)),
            MessagePack.decode(WatchProtocol.stillness(401, MovingReminder(true))),
        )
        assertEquals(
            mapOf(402L to listOf(0L, 0L, 0L, 0L)),
            MessagePack.decode(WatchProtocol.stillness(402, MovingReminder(false))),
        )
        assertFails { WatchProtocol.stillness(-1, MovingReminder(true)) }
    }
}

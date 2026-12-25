package io.github.jonassjoh.kronaby.android.ui.diagnostics

import io.github.jonassjoh.kronaby.core.connection.SendReason
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.connection.SentCommand
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.history.SentEntry
import io.github.jonassjoh.kronaby.core.history.SentFaces
import io.github.jonassjoh.kronaby.core.history.SentRecord
import io.github.jonassjoh.kronaby.core.history.collapsed
import io.github.jonassjoh.kronaby.core.history.sentEntries
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SentHistoryPageTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val watch = DrawnWatch(3, emptySet(), berlin)
    private val chat = SendReason(SendSource.NOTIFICATION, "chat")

    private fun record(
        atMillis: Long,
        command: WatchCommand,
        value: Any,
        reason: SendReason = chat,
        completed: Boolean = true,
    ) = SentRecord(
        atMillis,
        SentCommand(command.wireName, MessagePack.encode(mapOf(1 to value)), completed, reason),
    )

    private fun pulse(atMillis: Long, reason: SendReason = chat) =
        sentEntries(listOf(record(atMillis, WatchCommand.VIBRATOR_START, 150, reason))).single()

    @Test
    fun theDayIsDrawnFromMidnightToMidnightAlsoWhenTheClocksChange() {
        val winter = DaySpan(LocalDate.of(2026, 12, 25), berlin)
        assertEquals(0.25f, winter.position(winter.hour(6)))
        assertEquals(winter.hour(12), winter.moment(0.5f))
        assertEquals(1f, winter.position(winter.hour(24)))
        assertEquals(1f, winter.position(winter.hour(24) + 1))
        assertEquals(0f, winter.position(0))

        // The night of 29 March 2026 has an hour less, the one of 25 October an hour more.
        assertEquals(5f / 23, DaySpan(LocalDate.of(2026, 3, 29), berlin).run { position(hour(6)) })
        assertEquals(7f / 25, DaySpan(LocalDate.of(2026, 10, 25), berlin).run { position(hour(6)) })
    }

    @Test
    fun aTapMeansWhatWasCausedBeforeTheUpkeepAroundIt() {
        val upkeep = SendReason(SendSource.WATCH_FACE)
        val face = listOf(0L, 30_000L, 60_000L, 90_000L).flatMap { at ->
            listOf(
                record(at, WatchCommand.REMOTE_DATA, listOf(0, 0, 47, 47), upkeep),
                record(at + 300, WatchCommand.DEFAULT_COMPLICATIONS, listOf(5, 10, 28), upkeep),
            )
        }
        val run = sentEntries(face).collapsed().single()
        val message = pulse(100_000)
        val entries = listOf(message, run)

        assertEquals(message, entryNear(entries, 80_000, reachMillis = 20_000))
        assertEquals(run, entryNear(entries, 60_000, reachMillis = 20_000))
        assertEquals(message, entryNear(entries, 500_000, reachMillis = 20_000))
        assertNull(entryNear(emptyList(), 60_000, reachMillis = 20_000))
    }

    @Test
    fun handsStandWhereTheyWereSentOrWhereTheClockPutsThem() {
        // Friday, 25 December 2026, 14:30 in Berlin.
        val moment = Instant.parse("2026-12-25T13:30:00Z").toEpochMilli()
        val native = SentFaces(modes = listOf(5, 1, 28), worldMinutes = 90)
        assertEquals(
            listOf(HandAngles(75, 180), HandAngles(120, 0), HandAngles(257, 257)),
            native.handsAt(moment, watch),
        )
        val sent = SentFaces(listOf(3, 10, 4), listOf(HandAngles(90, 180), HandAngles(47, 47), HandAngles(9, 9)))
        // Only the watch knows its step progress; what was once sent for that dial is not what it shows.
        assertEquals(listOf(HandAngles(90, 180), HandAngles(47, 47), null), sent.handsAt(moment, watch))

        // Nothing sent yet: the main dial tells the time, a small one is not known. A watch may have fewer dials.
        assertEquals(listOf(HandAngles(75, 180), null, null), SentFaces().handsAt(moment, watch))
        assertEquals(1, SentFaces().handsAt(moment, watch.copy(faces = 1)).size)
        assertEquals(
            HandAngles(217, 217),
            native.copy(worldMinutes = 0).handsAt(moment, watch.copy(twentyFourHourDials = setOf(1)))[1],
        )
    }

    @Test
    fun positionsReadLikeTheDial() {
        assertEquals(listOf("12", "3", "11", "45°"), listOf(0, 90, 330, 45).map(::dialMark))
        assertEquals("45 s", durationText(45_400))
        assertEquals("2 min 10 s", durationText(130_000))
        assertEquals("1 min 0 s", durationText(59_600))
    }

    @Test
    fun aClockIsReadOnlyFromAWholeAndSensibleTime() {
        fun clock(vararg fields: Int): SentEntry =
            sentEntries(listOf(record(0, WatchCommand.DATETIME, fields.toList()))).single()
        assertEquals(14 * 3600 + 3 * 60 + 2, clock(2026, 12, 25, 14, 3, 2, 4).clockSecond)
        assertNull(clock(2026, 12, 25, 14, 3).clockSecond)
        assertNull(clock(2026, 12, 25, 24, 3, 2, 4).clockSecond)
        assertNull(pulse(0).clockSecond)
    }

    @Test
    fun rawLinesShowEveryCommandUnlessThereAreTooMany() {
        fun lines(entry: SentEntry) = rawLines(entry.commands, limit = 3, "not confirmed") { "$it" }
        val failed = sentEntries(
            listOf(
                record(1, WatchCommand.REMOTE_DATA, listOf(90, 180)),
                record(2, WatchCommand.DEFAULT_COMPLICATIONS, listOf(3), completed = false),
            ),
        ).single()
        assertEquals(listOf("1 remote_data [90, 180]", "2 comp_def [3] · not confirmed"), lines(failed))

        fun ringing(times: Int) = sentEntries(
            List(times) { record(it * 3_000L, WatchCommand.VIBRATOR_START, 150, SendReason(SendSource.CALL)) },
        ).collapsed().single()
        assertEquals(
            listOf("0 vibrator_start [150]", "3000 vibrator_start [150]", "6000 vibrator_start [150]"),
            lines(ringing(times = 3)),
        )
        assertEquals(
            listOf("0 vibrator_start [150]", "3000 vibrator_start [150]", "… +2", "12000 vibrator_start [150]"),
            lines(ringing(times = 5)),
        )
    }
}

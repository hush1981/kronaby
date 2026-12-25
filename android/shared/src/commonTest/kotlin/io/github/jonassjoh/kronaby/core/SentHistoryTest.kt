package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.connection.SendReason
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.connection.SentCommand
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.clockHands
import io.github.jonassjoh.kronaby.core.history.HandChange
import io.github.jonassjoh.kronaby.core.history.PulseSpan
import io.github.jonassjoh.kronaby.core.history.SentEntry
import io.github.jonassjoh.kronaby.core.history.SentKind
import io.github.jonassjoh.kronaby.core.history.SentRecord
import io.github.jonassjoh.kronaby.core.history.SentSubject
import io.github.jonassjoh.kronaby.core.history.collapsed
import io.github.jonassjoh.kronaby.core.history.followsClock
import io.github.jonassjoh.kronaby.core.history.sentEntries
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SentHistoryTest {
    private val chat = SendReason(SendSource.NOTIFICATION, "chat")
    private val face = SendReason(SendSource.WATCH_FACE)
    private val stopwatch = SendReason(SendSource.ACTION, "STOPWATCH")

    /** A day's records in the order they are added; [at] is in seconds. */
    private class Day {
        val records = mutableListOf<SentRecord>()

        fun sent(
            at: Double,
            reason: SendReason?,
            command: WatchCommand,
            packet: ByteArray,
            completed: Boolean = true,
        ) = apply {
            records += SentRecord((at * 1000).toLong(), SentCommand(command.wireName, packet, completed, reason))
        }

        fun hands(at: Double, reason: SendReason, vararg hands: HandAngles, completed: Boolean = true) =
            sent(at, reason, WatchCommand.REMOTE_DATA, WatchProtocol.remoteDials(1, hands.toList()), completed)

        fun modes(at: Double, reason: SendReason, vararg modes: Int) =
            sent(at, reason, WatchCommand.DEFAULT_COMPLICATIONS, WatchProtocol.defaultDials(2, modes.toList()))

        fun pulses(at: Double, reason: SendReason, count: Int) =
            sent(at, reason, WatchCommand.VIBRATOR_START, WatchProtocol.feedbackVibrations(3, count))

        /** A complete face: main dial time, a value on small dial 1, the weekday on small dial 2. */
        fun face(at: Double, reason: SendReason, value: HandAngles) =
            hands(at, reason, HandAngles(0, 0), value).modes(at + 0.3, reason, 5, 10, 28)

        fun entries(): List<SentEntry> = sentEntries(records)
    }

    @Test
    fun aRecordSurvivesItsLine() {
        val record = SentRecord(
            1_766_600_000_123,
            SentCommand("remote_data", WatchProtocol.remoteDials(63, listOf(HandAngles(90, 180))), true, chat),
        )
        val read = assertNotNull(SentRecord.decode(record.encode()))
        assertEquals(record.atMillis, read.atMillis)
        assertEquals("remote_data", read.sent.name)
        assertEquals(chat, read.sent.reason)
        assertTrue(read.sent.completed)
        assertContentEquals(record.sent.packet, read.sent.packet)
        assertEquals(WatchCommand.REMOTE_DATA, read.command)
        assertEquals(listOf(90, 180), read.numbers)

        val failed = SentRecord(5, SentCommand("comp_def", byteArrayOf(0x7f, -1), false, SendReason(SendSource.CALL)))
        val readFailed = assertNotNull(SentRecord.decode(failed.encode()))
        assertFalse(readFailed.sent.completed)
        assertEquals(SendReason(SendSource.CALL), readFailed.sent.reason)
        assertNull(readFailed.numbers)
        // Nothing in a name can break the line.
        val odd = SentRecord(6, SentCommand("a\tb", byteArrayOf(1), true, SendReason(SendSource.ACTION, "x\ny")))
        assertEquals("x y", SentRecord.decode(odd.encode())?.sent?.reason?.detail)
    }

    @Test
    fun brokenLinesAreNoRecordsAndUnknownNamesStay() {
        val broken = listOf(
            "", "1", "1\t1\tCALL\tcomp_def", "x\t1\tCALL\tcomp_def\t81", "1\t2\tCALL\tcomp_def\t81",
            "1\t1\tCALL\tcomp_def\t8", "1\t1\tCALL\tcomp_def\tzz", "1\t1\tCALL\tcomp_def\t", "1\t1\tCALL\t\t81",
        )
        broken.forEach { assertNull(SentRecord.decode(it), it) }

        val later = assertNotNull(SentRecord.decode("1\t1\tNEWER_SOURCE:x\tnewer_command\t810101"))
        assertNull(later.sent.reason)
        assertNull(later.command)
        assertEquals(listOf(1), later.numbers)
    }

    @Test
    fun valuesAreReadAsNumbersAndReadsAreToldApart() {
        fun record(value: Any?) = SentRecord(0, SentCommand("cap", MessagePack.encode(value), true, null))

        assertEquals(listOf(1, 22, 0), record(mapOf(4 to listOf(true, 22, 0))).numbers)
        assertEquals(listOf(8000), record(mapOf(4 to 8000)).numbers)
        assertNull(record(mapOf(4 to "text")).numbers)
        assertNull(record(mapOf(4 to listOf(1, "text"))).numbers)
        assertNull(record(mapOf(4 to 1, 5 to 2)).numbers)
        assertNull(record(mapOf(4 to 1L + Int.MAX_VALUE)).numbers)
        assertFalse(record(mapOf(4 to 1)).reads)

        assertTrue(record(listOf(7, emptyList<Int>())).reads)
        assertEquals(emptyList(), record(listOf(7, emptyList<Int>())).numbers)
        assertEquals(listOf(3), record(listOf(7, 3)).numbers)
        assertNull(record(listOf(7, 3, 4)).numbers)
    }

    @Test
    fun aNotificationIsItsPulsesItsHandsAndTheWayBack() {
        val entries = Day().face(0.0, face, HandAngles(47, 47))
            .pulses(10.0, chat, 3)
            .hands(11.0, chat, HandAngles(90, 180)).modes(11.4, chat, 3)
            .face(16.0, chat, HandAngles(47, 47))
            .entries()

        assertEquals(
            listOf(SentSubject.FACES, SentSubject.VIBRATION, SentSubject.FACES, SentSubject.FACES),
            entries.map { it.subject },
        )
        assertEquals(listOf(0, 2, 3, 5), entries.map { it.position })
        assertEquals(listOf(face, chat, chat, chat), entries.map { it.reason })
        assertEquals(3, entries[1].pulses)

        val shown = entries[2]
        assertNull(shown.before.fixed(0))
        assertEquals(HandAngles(90, 180), shown.after.fixed(0))
        // The list was shorter: the small dials keep what they show.
        assertEquals(HandAngles(47, 47), shown.after.fixed(1))
        assertEquals(28, shown.after.modes[2])

        val back = entries[3]
        assertEquals(HandAngles(90, 180), back.before.fixed(0))
        assertNull(back.after.fixed(0))
        assertEquals(listOf<Int?>(5, 10, 28), back.after.modes)
    }

    @Test
    fun aFaceWriteIsOneEntryWithTimeZoneAndValidity() {
        val entries = Day()
            .sent(0.0, face, WatchCommand.DATETIME, MessagePack.encode(mapOf(9 to listOf(2026, 12, 25, 8, 0, 0, 4))))
            .sent(0.5, face, WatchCommand.TIMEZONE, WatchProtocol.timezone(4, 5, 30))
            .sent(1.0, face, WatchCommand.REMOTE_DATA_CONFIG, WatchProtocol.remoteDataConfig(5, 2))
            .hands(3.0, face, HandAngles(0, 0), HandAngles(10, 10)).modes(5.5, face, 5, 10, 1)
            .entries()

        assertEquals(listOf(SentSubject.CLOCK, SentSubject.FACES), entries.map { it.subject })
        assertEquals(4, entries[1].records.size)
        assertEquals(5 * 60 + 30, entries[1].after.worldMinutes)
    }

    @Test
    fun handsThatWereOnlyMovedDoNotSwallowTheReturnToTheTime() {
        val entries = Day().hands(0.0, chat, HandAngles(90, 90)).modes(0.3, chat, 3)
            // The next notification moves the hands that are still shown, then the time comes back.
            .hands(2.0, chat, HandAngles(120, 120)).modes(4.0, chat, 5)
            .entries()
        assertEquals(listOf(2, 1, 1), entries.map { it.records.size })
        assertEquals(HandAngles(120, 120), entries[2].before.fixed(0))
        assertNull(entries[2].after.fixed(0))
    }

    @Test
    fun aFailedWriteLeavesTheFaceUnchangedAndEndsTheEntry() {
        val entries = Day().face(0.0, face, HandAngles(47, 47))
            .hands(5.0, chat, HandAngles(90, 90), completed = false)
            .hands(6.0, chat, HandAngles(90, 90)).modes(6.3, chat, 3)
            .entries()
        assertEquals(listOf(false, true, false), entries.map { it.failed })
        // The entry tells what was asked for, the next one starts from what is known.
        assertEquals(HandAngles(90, 90), entries[1].after.hands[0])
        assertEquals(entries[1].before, entries[2].before)
        assertEquals(HandAngles(90, 90), entries[2].after.fixed(0))
    }

    @Test
    fun anEntrySaysWhatItDidToTheHands() {
        val changes = Day().face(0.0, face, HandAngles(47, 47)).face(30.0, face, HandAngles(47, 47))
            .hands(40.0, chat, HandAngles(90, 180)).modes(40.3, chat, 3)
            .face(45.0, chat, HandAngles(47, 47))
            .hands(75.0, face, HandAngles(0, 0), HandAngles(50, 50), HandAngles(200, 200)).modes(75.3, face, 5, 10, 36)
            .entries().map { it.handChange }
        assertEquals(
            listOf(
                HandChange.Small(mapOf(1 to 47)),
                HandChange.None,
                HandChange.Main(HandAngles(90, 180)),
                HandChange.Back,
                HandChange.Small(mapOf(1 to 50, 2 to 200)),
            ),
            changes,
        )
    }

    @Test
    fun aMalformedPacketIsListedButChangesNoFace() {
        val entries = Day().face(0.0, face, HandAngles(47, 47))
            .sent(5.0, chat, WatchCommand.REMOTE_DATA, byteArrayOf(0x81.toByte(), 1, 0x93.toByte(), 1))
            .sent(20.0, chat, WatchCommand.REMOTE_DATA, MessagePack.encode(mapOf(1 to listOf(400, 5))))
            .sent(40.0, chat, WatchCommand.REMOTE_DATA, MessagePack.encode(mapOf(1 to listOf(40))))
            .entries()
        assertEquals(4, entries.size)
        assertTrue(entries.drop(1).all { it.subject == SentSubject.FACES && it.after == entries[0].after })
    }

    @Test
    fun manyPulsesAndMorseDigitsAreOneSignal() {
        val morse = SendReason(SendSource.ACTION, "MORSE_TIME")
        val entries = Day().pulses(0.0, chat, 6).pulses(1.6, chat, 5)
            .pulses(20.0, morse, 5).pulses(22.0, morse, 4).pulses(24.0, morse, 2)
            .entries()
        assertEquals(listOf(11, 11), entries.map { it.pulses })
        assertEquals(listOf(2, 3), entries.map { it.patterns.size })
    }

    @Test
    fun pulsesLieWhereTheyWereAskedForAndNeverOnTopOfEachOther() {
        val spans = Day().pulses(0.0, chat, 2).pulses(0.2, chat, 1).pulses(2.0, chat, 1).entries().single().pulseSpans
        assertEquals(
            listOf(PulseSpan(0, 150), PulseSpan(250, 400), PulseSpan(400, 550), PulseSpan(2_000, 2_150)),
            spans,
        )
        val malformed = Day().sent(0.0, chat, WatchCommand.VIBRATOR_START, byteArrayOf(1)).entries().single()
        assertEquals(emptyList(), malformed.pulseSpans)
        assertEquals(0, malformed.pulses)
        assertEquals(emptyList(), Day().face(0.0, face, HandAngles(0, 0)).entries().single().pulseSpans)
    }

    @Test
    fun commandsAreSpelledOutWithTheirValue() {
        val records = Day().hands(0.0, chat, HandAngles(90, 180))
            .sent(1.0, chat, WatchCommand.VIBRATOR_START, byteArrayOf(0x7f, -1)).records
        assertEquals(listOf("remote_data [90, 180]", "vibrator_start 7f ff"), records.map { it.text })
        val read = SentCommand("cap", WatchProtocol.informationRequest(222), true, null)
        assertEquals("read cap []", SentRecord(0, read).text)
    }

    @Test
    fun readsOfOneConnectionAreOneEntryOfTheOtherKind() {
        val connection = SendReason(SendSource.CONNECTION)
        val day = Day()
        repeat(3) { page ->
            day.records += SentRecord(
                page * 5_000L,
                SentCommand("map_cmd", WatchProtocol.mapRequest(page), true, connection),
            )
        }
        val entries = day.sent(16.0, connection, WatchCommand.CAPABILITIES, WatchProtocol.informationRequest(222))
            .sent(17.0, connection, WatchCommand.ALERT_ASSIGN, WatchProtocol.alertAssign(8, true))
            .entries()
        assertEquals(listOf(SentSubject.READ, SentSubject.SETTING), entries.map { it.subject })
        assertEquals(4, entries[0].records.size)
        assertTrue(entries.all { it.kind == SentKind.OTHER })
    }

    @Test
    fun refreshesOfTheSameFaceBecomeARunUntilAValueChangesOrTheyPause() {
        val day = Day()
        repeat(10) { day.face(it * 30.0, face, HandAngles(47, 47)) }
        day.face(400.0, face, HandAngles(47, 47)) // 130 s late, the phone slept
        repeat(5) { day.face(430.0 + it * 30, face, HandAngles(50, 50)) }
        day.face(2_000.0, face, HandAngles(50, 50))

        val runs = day.entries().collapsed()
        assertEquals(listOf(11, 5, 1), runs.map { it.times })
        assertEquals(130_000L, runs[0].longestGapMillis)
        assertEquals(400_300L, runs[0].lastMillis)
        assertEquals(day.records.take(22), runs[0].commands)
        // The change is where the second run starts.
        assertEquals(HandAngles(47, 47), runs[1].before.fixed(1))
        assertEquals(HandAngles(50, 50), runs[1].after.fixed(1))
        assertEquals(listOf(0, 22, 32), runs.map { it.position })
    }

    @Test
    fun somethingElseInBetweenEndsARun() {
        val day = Day().face(0.0, face, HandAngles(47, 47)).face(30.0, face, HandAngles(47, 47))
            .pulses(40.0, chat, 1).face(60.0, face, HandAngles(47, 47))
        assertEquals(listOf(2, 1, 1), day.entries().collapsed().map { it.times })
        val hands = day.entries().filter { it.kind == SentKind.HANDS }
        assertEquals(listOf(3), hands.collapsed().map { it.times })
    }

    @Test
    fun aWorldTimeThatGoesOnWithTheClockIsNoChange() {
        val day = Day()
        repeat(20) { half ->
            val minute = 8 * 60 + 55 + half / 2
            day.face(half * 30.0, face, clockHands(minute / 60, minute % 60))
        }
        assertEquals(listOf(20), day.entries().collapsed().map { it.times })

        assertTrue(followsClock(clockHands(11, 59), clockHands(0, 0), 1))
        assertFalse(followsClock(clockHands(11, 59), clockHands(0, 5), 1))
        // One hand on a 0–24 scale: a degree every four minutes, also past midnight.
        assertTrue(followsClock(HandAngles(100, 100), HandAngles(101, 101), 4))
        assertTrue(followsClock(HandAngles(359, 359), HandAngles(0, 0), 2))
        assertTrue(followsClock(HandAngles(0, 0), HandAngles(1, 1), 4))
        assertFalse(followsClock(HandAngles(100, 100), HandAngles(104, 104), 1))
        assertFalse(followsClock(HandAngles(100, 100), HandAngles(0, 0), 1))
    }

    @Test
    fun aRunningStopwatchAndTheCallPulsesAreRuns() {
        val day = Day().hands(0.0, stopwatch, HandAngles(0, 0)).modes(0.2, stopwatch, 3)
        repeat(60) { second -> day.hands(1.2 + second, stopwatch, HandAngles(0, second * 6)) }
        // Moved by hand later on: an entry of its own.
        day.hands(120.0, stopwatch, HandAngles(30, 30))
        val runs = day.entries().collapsed()
        assertEquals(listOf(61, 1), runs.map { it.times })
        assertEquals(62, runs[0].commands.size)
        assertEquals(HandAngles(0, 354), runs[0].after.fixed(0))
        assertNull(runs[0].before.fixed(0))

        val call = SendReason(SendSource.CALL)
        val ringing = Day()
        repeat(4) { ringing.pulses(it * 3.0, call, 2) }
        ringing.pulses(12.0, call, 3)
        assertEquals(listOf(4, 1), ringing.entries().collapsed().map { it.times })
    }

    @Test
    fun findWatchIsARunOfItsPattern() {
        val search = SendReason(SendSource.FIND_WATCH)
        val day = Day()
        repeat(5) { round ->
            day.sent(
                round * 2.6,
                search,
                WatchCommand.VIBRATOR_START,
                WatchProtocol.customVibration(3, listOf(500, 200, 500, 200, 500)),
            )
        }
        val runs = day.sent(
            14.0,
            search,
            WatchCommand.VIBRATOR_END,
            WatchProtocol.stopVibration(6),
        ).entries().collapsed()
        assertEquals(listOf(SentSubject.VIBRATION, SentSubject.VIBRATION_STOP), runs.map { it.subject })
        assertEquals(5, runs[0].times)
        assertEquals(3, runs[0].pulses)
    }

    @Test
    fun aClockThatWasSetBackNeitherJoinsNorBreaksEntries() {
        val entries = Day().hands(100.0, chat, HandAngles(90, 90)).modes(40.0, chat, 3)
            .face(41.0, face, HandAngles(47, 47)).face(10.0, face, HandAngles(47, 47))
            .entries()
        assertEquals(listOf(1, 1, 2, 2), entries.map { it.records.size })
        assertEquals(4, entries.collapsed().size)
        assertEquals(emptyList(), sentEntries(emptyList()).collapsed())
    }
}

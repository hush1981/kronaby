package io.github.jonassjoh.kronaby.android.diagnostics

import io.github.jonassjoh.kronaby.core.connection.SendReason
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.connection.SentCommand
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SentHistoryTest {
    private val directory = Files.createTempDirectory("sent-history").toFile()
    private val direct = Executor { it.run() }
    private var time = Instant.parse("2026-12-19T10:00:00Z")
    private var zone: ZoneId = ZoneOffset.UTC

    private fun newHistory() = SentHistory(directory, { zone }, { time }, direct)

    private fun command(name: String, source: SendSource = SendSource.APP) =
        SentCommand(name, byteArrayOf(1, 2), true, SendReason(source))

    private fun files(): List<File> = directory.walkTopDown().filter { it.isFile }.toList()

    @AfterTest
    fun removeFiles() {
        directory.deleteRecursively()
    }

    @Test
    fun aDayOutlastsARestartAndIsKeptPerWatch() = runTest {
        val history = newHistory()
        history.add(WATCH, command("vibrator_start", SendSource.CALL))
        time = time.plusSeconds(5)
        history.add(WATCH, command("comp_def"))
        history.add(OTHER_WATCH, command("alarm"))

        val restarted = newHistory()
        val sent = restarted.day(WATCH.lowercase(), restarted.today())
        assertEquals(listOf("vibrator_start", "comp_def"), sent.map { it.sent.name })
        assertEquals(SendSource.CALL, sent.first().sent.reason?.source)
        assertEquals(5_000L, sent[1].atMillis - sent[0].atMillis)
        assertEquals(listOf("alarm"), restarted.day(OTHER_WATCH, restarted.today()).map { it.sent.name })
        // The address is personal; only its digest names the folder.
        assertTrue(files().none { WATCH in it.path || WATCH.lowercase() in it.path })
    }

    @Test
    fun daysFollowThePhonesTimeZone() = runTest {
        zone = ZoneId.of("Europe/Berlin")
        time = Instant.parse("2026-12-19T22:59:59Z")
        val history = newHistory()
        history.add(WATCH, command("before"))
        time = time.plusSeconds(1)
        history.add(WATCH, command("after"))

        assertEquals(LocalDate.of(2026, 12, 20), history.today())
        assertEquals(listOf("before"), history.day(WATCH, LocalDate.of(2026, 12, 19)).map { it.sent.name })
        assertEquals(listOf("after"), history.day(WATCH, LocalDate.of(2026, 12, 20)).map { it.sent.name })
    }

    @Test
    fun daysOlderThanAWeekAreRemovedForEveryWatch() = runTest {
        val history = newHistory()
        val first = history.today()
        history.add(WATCH, command("first"))
        history.add(OTHER_WATCH, command("first"))
        val foreign = directory.resolve("notes.txt").apply { writeText("not a day") }

        time = time.plus(Duration.ofDays(6))
        history.add(WATCH, command("kept"))
        assertEquals(1, history.day(WATCH, first).size)

        time = time.plus(Duration.ofDays(1))
        history.add(WATCH, command("later"))
        assertTrue(history.day(WATCH, first).isEmpty())
        assertTrue(history.day(OTHER_WATCH, first).isEmpty())
        assertEquals(1, history.day(WATCH, first.plusDays(6)).size)
        assertTrue(foreign.exists())

        // Also at the start, when nothing is sent.
        time = time.plus(Duration.ofDays(30))
        newHistory()
        assertEquals(listOf(foreign), files())
    }

    @Test
    fun aLineThatWasCutOffIsLeftOut() = runTest {
        val history = newHistory()
        history.add(WATCH, command("whole"))
        files().single().appendText("17661\t1\tAP\n")
        history.add(WATCH, command("next"))
        assertEquals(listOf("whole", "next"), history.day(WATCH, history.today()).map { it.sent.name })
    }

    @Test
    fun deletingRemovesOneWatchOnly() = runTest {
        val history = newHistory()
        history.add(WATCH, command("one"))
        history.add(OTHER_WATCH, command("two"))
        val before = history.revision.value
        history.clear(WATCH)

        assertTrue(history.revision.value > before)
        assertTrue(history.day(WATCH, history.today()).isEmpty())
        assertEquals(1, history.day(OTHER_WATCH, history.today()).size)
    }

    @Test
    fun aClosedHistoryTakesNothingMoreAndKeepsItsFiles() {
        val io = Executors.newSingleThreadExecutor()
        val history = SentHistory(directory, { zone }, { time }, io)
        history.add(WATCH, command("kept"))
        history.close()
        // A late write must not fail either.
        history.add(WATCH, command("late"))
        assertTrue(io.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals(1, files().single().readLines().size)
    }

    @Test
    fun storageProblemsAreNoProblemOfTheSender() = runTest {
        val blocked = directory.resolve("blocked").apply { writeText("a file, not a folder") }
        val history = SentHistory(blocked, { zone }, { time }, direct)
        history.add(WATCH, command("lost"))
        assertTrue(history.day(WATCH, history.today()).isEmpty())
        assertFalse(blocked.isDirectory)
    }

    private companion object {
        const val WATCH = "AA:BB:CC:DD:EE:FF"
        const val OTHER_WATCH = "11:22:33:44:55:66"
    }
}

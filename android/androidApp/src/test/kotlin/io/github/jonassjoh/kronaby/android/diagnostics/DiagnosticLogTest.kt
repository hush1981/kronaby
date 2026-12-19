package io.github.jonassjoh.kronaby.android.diagnostics

import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DiagnosticLogTest {
    private val directory = Files.createTempDirectory("diagnostic-log").toFile()
    private val file = File(directory, "log.txt")
    private val direct = Executor { it.run() }
    private var time = Instant.parse("2026-12-19T10:00:00Z")
    private var settings = DiagnosticLogSettings()

    private fun newLog() = DiagnosticLog(file, { settings }, { time }, direct)

    @Test
    fun shortLogKeepsTheLastLinesInMemoryOnly() {
        val log = newLog()
        repeat(DiagnosticLog.SHORT_LINE_LIMIT + 5) { log.add("line $it") }

        val lines = log.snapshot()
        assertEquals(DiagnosticLog.SHORT_LINE_LIMIT, lines.size)
        assertTrue(lines.first().endsWith("line 5"))
        assertFalse(file.exists())
    }

    @Test
    fun dayLogDropsLinesOlderThanADayAndOutlastsARestart() {
        settings = DiagnosticLogSettings(keepDay = true)
        val log = newLog()
        log.add("old")
        time = time.plus(Duration.ofHours(23))
        log.add("crash\n  at somewhere")
        time = time.plus(Duration.ofHours(2))
        log.add("new")

        assertEquals(2, log.snapshot().size)
        val restarted = newLog().snapshot()
        assertEquals(2, restarted.size)
        assertTrue(restarted.first().endsWith("crash\n  at somewhere"))
        assertTrue(restarted.last().endsWith("new"))
    }

    @Test
    fun switchingSavesTheLinesHeldAndSwitchingBackRemovesTheFile() {
        val log = newLog()
        log.add("before")
        settings = DiagnosticLogSettings(keepDay = true)
        log.settingsChanged()
        log.add("after")
        assertEquals(2, file.readLines().size)

        settings = DiagnosticLogSettings()
        log.settingsChanged()
        assertFalse(file.exists())
        assertEquals(2, log.snapshot().size)
    }

    @Test
    fun aStartWithTheShortLogRemovesAnOlderFile() {
        file.writeText("$time left over\n")
        assertTrue(newLog().snapshot().isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun withoutWatchTrafficCommandsAndEventsAreLeftOut() {
        settings = DiagnosticLogSettings(watchTraffic = false)
        val log = newLog()

        assertFalse(log.add("TX vibrator_start: 0a"))
        assertFalse(log.add("RX event: 01"))
        assertFalse(log.add("Event: Button(1)"))
        assertTrue(log.add("Disconnected: link lost"))
        assertEquals(1, log.snapshot().size)
    }

    @Test
    fun theSavedFileIsRewrittenOnceDroppedLinesPileUp() {
        settings = DiagnosticLogSettings(keepDay = true)
        val log = newLog()
        repeat(600) { log.add("early $it") }
        time = time.plus(Duration.ofHours(25))
        repeat(600) { log.add("late $it") }

        assertEquals(600, log.snapshot().size)
        assertTrue(file.readLines().size < 1200)
    }
}

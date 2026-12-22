package io.github.jonassjoh.kronaby.android.diagnostics

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * What the diagnostic log keeps. [keepDay] off: the last [DiagnosticLog.SHORT_LINE_LIMIT] lines, in memory only.
 * On: the last 24 hours, also written to the app's private storage so they outlast a restart. [watchTraffic] off
 * leaves out the commands and events exchanged with the watch, which make up most of the lines.
 */
data class DiagnosticLogSettings(val keepDay: Boolean = false, val watchTraffic: Boolean = true)

/** The log settings, shared by all watch slots. */
internal object DiagnosticLogSettingsStore {
    private const val PREFERENCES = "diagnostic-log"
    private const val KEEP_DAY = "keep_day"
    private const val WATCH_TRAFFIC = "watch_traffic"
    private var shared: MutableStateFlow<DiagnosticLogSettings>? = null

    @Synchronized
    private fun flow(context: Context): MutableStateFlow<DiagnosticLogSettings> = shared ?: run {
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        MutableStateFlow(
            DiagnosticLogSettings(
                preferences.getBoolean(KEEP_DAY, false),
                preferences.getBoolean(WATCH_TRAFFIC, true),
            ),
        ).also { shared = it }
    }

    fun settings(context: Context): StateFlow<DiagnosticLogSettings> = flow(context).asStateFlow()

    fun configure(context: Context, value: DiagnosticLogSettings) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putBoolean(KEEP_DAY, value.keepDay)
            .putBoolean(WATCH_TRAFFIC, value.watchTraffic)
            .apply()
        flow(context).value = value
    }
}

/**
 * The diagnostic log of one watch slot. Lines carry their time in front. With [DiagnosticLogSettings.keepDay]
 * every line is appended to [file] and the file is read back at the start; lines older than a day are dropped.
 * File work runs on [io], one task after the other, so a log call never waits for storage.
 */
internal class DiagnosticLog(
    private val file: File,
    private val settings: () -> DiagnosticLogSettings,
    private val now: () -> Instant = Instant::now,
    private val io: Executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "diagnostic-log").apply { isDaemon = true }
    },
) {
    private class Entry(val time: Instant, val line: String)

    private val entries = ArrayDeque<Entry>()

    // Lines in the file, counted here so the file is rewritten only when dropped lines pile up in it.
    private var storedLines = 0
    private var storing = false

    // Time of the oldest line in the file; the file is rewritten once that is well past a day.
    private var storedSince: Instant? = null
    private var discarded = false

    init {
        if (settings().keepDay) {
            synchronized(entries) {
                load()
                trim(keepDay = true, now())
                rewrite()
            }
        } else {
            io.execute { file.delete() }
        }
    }

    /** Adds a line; false when the chosen level leaves it out. */
    fun add(message: String): Boolean {
        val current = settings()
        if (!current.watchTraffic && isWatchTraffic(message)) return false
        val time = now()
        val entry = Entry(time, "$time $message")
        synchronized(entries) {
            if (discarded) return false
            entries.addLast(entry)
            trim(current.keepDay, time)
            if (current.keepDay && storing) {
                storedLines++
                val stale = storedSince?.isBefore(time.minus(KEEP_DAY).minus(REWRITE_SLACK_TIME)) == true
                if (stale || storedLines > entries.size * 2 + REWRITE_SLACK_LINES) {
                    rewrite()
                } else {
                    io.execute { runCatching { file.appendText(entry.line + "\n") } }
                }
            }
        }
        return true
    }

    fun snapshot(): List<String> = synchronized(entries) {
        trim(settings().keepDay, now())
        entries.map { it.line }
    }

    /** The settings changed: the lines held are saved from now on, or the saved file is removed. */
    fun settingsChanged() {
        val keepDay = settings().keepDay
        synchronized(entries) {
            // A removed slot's log must not write its file again; a new slot may have taken its number.
            if (discarded) return
            trim(keepDay, now())
            if (keepDay && !storing) {
                rewrite()
            } else if (!keepDay && storing) {
                storing = false
                storedLines = 0
                io.execute { file.delete() }
            }
        }
    }

    private fun trim(keepDay: Boolean, time: Instant) {
        if (keepDay) {
            val oldest = time.minus(KEEP_DAY)
            while (entries.size > DAY_LINE_LIMIT || entries.firstOrNull()?.time?.isBefore(oldest) == true) {
                entries.removeFirst()
            }
        } else {
            while (entries.size > SHORT_LINE_LIMIT) entries.removeFirst()
        }
    }

    /** The slot is removed: nothing more is kept, and the saved file goes. */
    fun discard() {
        synchronized(entries) {
            discarded = true
            entries.clear()
            storing = false
            storedLines = 0
            storedSince = null
        }
        io.execute {
            file.delete()
            File(file.path + ".new").delete()
        }
    }

    private fun rewrite() {
        val text = entries.joinToString("") { it.line + "\n" }
        storing = true
        storedLines = entries.size
        storedSince = entries.firstOrNull()?.time ?: now()
        io.execute {
            runCatching {
                file.parentFile?.mkdirs()
                val draft = File(file.path + ".new")
                draft.writeText(text)
                if (!draft.renameTo(file)) {
                    file.writeText(text)
                    draft.delete()
                }
            }
        }
    }

    // A line that does not start with a time belongs to the message before it (a stack trace, for example).
    private fun load() {
        val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
        var time: Instant? = null
        val message = StringBuilder()

        fun flush() {
            val entryTime = time ?: return
            entries.addLast(Entry(entryTime, message.toString()))
        }
        for (line in lines) {
            val lineTime = runCatching { Instant.parse(line.substringBefore(' ')) }.getOrNull()
            if (lineTime == null) {
                if (time != null) message.append('\n').append(line)
            } else {
                flush()
                time = lineTime
                message.setLength(0)
                message.append(line)
            }
        }
        flush()
    }

    companion object {
        const val SHORT_LINE_LIMIT = 1000
        const val DAY_LINE_LIMIT = 30_000

        /** Lines the Diagnostics page shows; saving and sharing carry all of them. */
        const val SHOWN_LINE_LIMIT = 300
        private const val REWRITE_SLACK_LINES = 500
        private val REWRITE_SLACK_TIME: Duration = Duration.ofHours(1)
        private val SLOT_FILE = Regex("diagnostic-log(?:-(\\d+))?\\.txt(?:\\.new)?")

        /** The file the log of [slot] is kept in. */
        fun slotFile(directory: File, slot: Int): File =
            directory.resolve(if (slot == 0) "diagnostic-log.txt" else "diagnostic-log-$slot.txt")

        /** Removes the saved logs of slots that are gone, for example after a slot was removed. */
        fun removeOrphans(directory: File, slots: Set<Int>) {
            directory.listFiles().orEmpty().forEach { file ->
                val match = SLOT_FILE.matchEntire(file.name) ?: return@forEach
                val slot = match.groupValues[1].ifEmpty { "0" }.toIntOrNull()
                if (slot !in slots) file.delete()
            }
        }

        /** Removes copies made for sharing once [maxAge] has passed; the receiving app has read them by then. */
        fun removeSharedCopies(directory: File, nowMillis: Long, maxAge: Duration) {
            directory.listFiles().orEmpty().forEach { file ->
                if (nowMillis - file.lastModified() >= maxAge.toMillis()) file.delete()
            }
        }
        private val KEEP_DAY: Duration = Duration.ofHours(24)
        private val WATCH_TRAFFIC_PREFIXES = listOf("TX ", "RX ", "GATT write completed", "Event: ")

        /** Lines written for every command sent to the watch and every event it reports. */
        fun isWatchTraffic(message: String): Boolean = WATCH_TRAFFIC_PREFIXES.any { message.startsWith(it) }
    }
}

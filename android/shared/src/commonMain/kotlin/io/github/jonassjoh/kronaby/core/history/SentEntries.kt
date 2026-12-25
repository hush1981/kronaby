package io.github.jonassjoh.kronaby.core.history

import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.dial.DialWriter
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.dial.clockHands
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

enum class SentKind { HANDS, VIBRATION, OTHER }

/** What an entry is about. */
enum class SentSubject(val kind: SentKind) {
    FACES(SentKind.HANDS),
    CLOCK(SentKind.HANDS),
    CALIBRATION(SentKind.HANDS),
    VIBRATION(SentKind.VIBRATION),
    VIBRATION_STOP(SentKind.VIBRATION),

    /** The patterns the watch's own alerts vibrate with; writing them does not vibrate. */
    ALERT_PATTERNS(SentKind.OTHER),
    SETTING(SentKind.OTHER),
    READ(SentKind.OTHER),
}

/**
 * What the faces (main dial, small dial 1, small dial 2) were last told to show, worked out from the commands alone:
 * the watch does not report its hands. Null where nothing was sent yet.
 */
data class SentFaces(
    val modes: List<Int?> = List(DialWriter.MAX_FACES) { null },
    val hands: List<HandAngles?> = List(DialWriter.MAX_FACES) { null },
    /** How far the watch's own world time runs ahead of its clock. */
    val worldMinutes: Int = 0,
) {
    /** The position this app gave the face; null while the watch moves it by itself or nothing is known of it. */
    fun fixed(index: Int): HandAngles? = hands[index].takeIf { modes[index] == DialWriter.REMOTE_MODES[index] }

    /** A shorter list leaves the later faces as they are, and a malformed one changes nothing. */
    internal fun with(record: SentRecord): SentFaces {
        val numbers = record.numbers?.takeIf { !record.reads } ?: return this
        return when (record.command) {
            WatchCommand.DEFAULT_COMPLICATIONS -> copy(modes = modes.replacedBy(numbers))

            WatchCommand.REMOTE_DATA -> positions(numbers)?.let { copy(hands = hands.replacedBy(it)) } ?: this

            WatchCommand.TIMEZONE ->
                if (numbers.size == 2) copy(worldMinutes = numbers[0] * MINUTES_PER_HOUR + numbers[1]) else this

            else -> this
        }
    }

    private fun <T> List<T?>.replacedBy(sent: List<T>): List<T?> = mapIndexed { index, old ->
        sent.getOrElse(index) { old }
    }

    private fun positions(numbers: List<Int>): List<HandAngles>? =
        numbers.takeIf { it.size % 2 == 0 && it.all { angle -> angle in 0 until FULL_TURN } }
            ?.chunked(2) { (hour, minute) -> HandAngles(hour, minute) }
}

/** What an entry did to the hands, as far as it can be told from what was sent. */
sealed interface HandChange {
    /** The main hands were put to a position of this app's. */
    data class Main(val hands: HandAngles) : HandChange

    /** The main hands went back to what the watch shows by itself. */
    data object Back : HandChange

    /** New positions on small dials, in degrees by face. */
    data class Small(val degrees: Map<Int, Int>) : HandChange

    /** The faces were written with nothing new for the hands. */
    data object None : HandChange
}

/** A pulse, in milliseconds from the first command of its entry on. */
data class PulseSpan(val fromMillis: Long, val untilMillis: Long)

/**
 * One thing sent to the watch: the commands that belong together, for example hand positions and the modes that show
 * them. After [collapsed] it may stand for a run: itself and its [repeats].
 */
data class SentEntry(
    /** Place of the first command in the day. It stays the same while the day is still being written. */
    val position: Int,
    val records: List<SentRecord>,
    val before: SentFaces,
    /** What the faces were to show from then on, also when the write did not complete. */
    val after: SentFaces,
    /** What only repeated this entry afterwards, oldest first. */
    val repeats: List<SentEntry> = emptyList(),
) {
    val times: Int get() = repeats.size + 1

    /** Every command of the entry or of the whole run, oldest first. */
    val commands: List<SentRecord> get() = records + repeats.flatMap { it.records }

    val subject: SentSubject get() = subject(records.first())
    val kind: SentKind get() = subject.kind
    val reason get() = records.first().sent.reason
    val atMillis: Long get() = records.first().atMillis
    val lastMillis: Long get() = (repeats.lastOrNull()?.records ?: records).last().atMillis

    /** The longest time between two of a run. */
    val longestGapMillis: Long get() =
        (listOf(this) + repeats).zipWithNext { earlier, later -> later.atMillis - earlier.atMillis }.maxOrNull() ?: 0

    /** A write did not complete: whether the watch got it is not known. A run has none of these. */
    val failed: Boolean get() = records.any { !it.sent.completed }

    /** On and off times in milliseconds, one list per command. */
    val patterns: List<List<Int>> get() =
        if (subject == SentSubject.VIBRATION) records.map { it.numbers.orEmpty() } else emptyList()

    val pulses: Int get() = patterns.sumOf { (it.size + 1) / 2 }

    /** The pulses as asked for. A pattern sent before the last one ended is taken to follow it. */
    val pulseSpans: List<PulseSpan> get() {
        val spans = mutableListOf<PulseSpan>()
        records.zip(patterns) { record, pattern ->
            var position = maxOf(record.atMillis - atMillis, spans.lastOrNull()?.untilMillis ?: 0)
            pattern.forEachIndexed { index, duration ->
                val until = position + duration.coerceAtLeast(0)
                if (index % 2 == 0) spans += PulseSpan(position, until)
                position = until
            }
        }
        return spans
    }

    val handChange: HandChange get() {
        after.fixed(0)?.let { return HandChange.Main(it) }
        if (before.fixed(0) != null) return HandChange.Back
        // Small dials have one hand.
        val moved = (1 until DialWriter.MAX_FACES).mapNotNull { index ->
            after.fixed(index)?.takeIf { it != before.fixed(index) }?.let { index to it.hour }
        }
        return if (moved.isEmpty()) HandChange.None else HandChange.Small(moved.toMap())
    }
}

/** The commands of a day, oldest first, put together to entries. */
fun sentEntries(records: List<SentRecord>): List<SentEntry> {
    val entries = mutableListOf<SentEntry>()
    var faces = SentFaces()
    records.forEachIndexed { position, record ->
        val after = faces.with(record)
        val current = entries.lastOrNull()
        if (current != null && belongs(current.records, record)) {
            entries[entries.lastIndex] = current.copy(records = current.records + record, after = after)
        } else {
            entries += SentEntry(position, listOf(record), before = faces, after = after)
        }
        // Whether the watch got a write that did not complete is not known; the faces stay as they were.
        if (record.sent.completed) faces = after
    }
    return entries
}

/**
 * Entries that only repeat the one before become a run: a face refreshed every half minute, hands that follow a
 * running stopwatch, the pulses of a call. A face whose value changed and a pause in the refreshes start a new run.
 */
fun List<SentEntry>.collapsed(): List<SentEntry> {
    val runs = mutableListOf<MutableList<SentEntry>>()
    for (entry in this) {
        val run = runs.lastOrNull()
        if (run != null && run.last().repeatedBy(entry)) run += entry else runs += mutableListOf(entry)
    }
    return runs.map { run ->
        if (run.size == 1) run[0] else run[0].copy(after = run.last().after, repeats = run.drop(1))
    }
}

private fun subject(record: SentRecord): SentSubject = when {
    record.reads -> SentSubject.READ

    else -> when (record.command) {
        in FACE_COMMANDS -> SentSubject.FACES

        WatchCommand.DATETIME -> SentSubject.CLOCK

        WatchCommand.RECALIBRATE, WatchCommand.RECALIBRATE_HAND, WatchCommand.RECALIBRATE_MOVE ->
            SentSubject.CALIBRATION

        WatchCommand.VIBRATOR_START -> SentSubject.VIBRATION

        WatchCommand.VIBRATOR_END -> SentSubject.VIBRATION_STOP

        WatchCommand.VIBRATOR_CONFIG -> SentSubject.ALERT_PATTERNS

        else -> SentSubject.SETTING
    }
}

/** Whether [next] is the rest of what [group] began. */
private fun belongs(group: List<SentRecord>, next: SentRecord): Boolean {
    val previous = group.last()
    val pause = next.atMillis - previous.atMillis
    if (!previous.sent.completed || previous.sent.reason != next.sent.reason || pause < 0) return false
    val subject = subject(next)
    if (subject != subject(previous)) return false
    return when (subject) {
        SentSubject.FACES -> pause <= WRITE_MILLIS && completesFace(group, next)

        // One signal can take several patterns: more than nine pulses, or the digits of a time in Morse code.
        SentSubject.VIBRATION ->
            next.sent.reason?.source != SendSource.FIND_WATCH &&
                pause <= previous.numbers.orEmpty().sum() + PATTERN_PAUSE_MILLIS

        SentSubject.ALERT_PATTERNS -> pause <= WRITE_MILLIS

        // The command map of an Apex takes about a minute.
        SentSubject.READ -> pause <= READ_MILLIS

        else -> false
    }
}

/**
 * A face goes out in the order of [FACE_COMMANDS], each command at most once. Modes that show none of the positions
 * just sent are a write of their own: the return to the time after hands that were only moved.
 */
private fun completesFace(group: List<SentRecord>, next: SentRecord): Boolean {
    if (FACE_COMMANDS.indexOf(next.command) <= FACE_COMMANDS.indexOf(group.last().command)) return false
    val showsPositions = next.command != WatchCommand.DEFAULT_COMPLICATIONS ||
        group.none { it.command == WatchCommand.REMOTE_DATA }
    return showsPositions || next.numbers.orEmpty().any { it in DialWriter.REMOTE_MODES }
}

private fun SentEntry.repeatedBy(next: SentEntry): Boolean {
    val gap = next.atMillis - atMillis
    if (failed || next.failed || reason != next.reason || subject != next.subject || gap < 0) return false
    return when (subject) {
        SentSubject.FACES ->
            after.modes == next.after.modes &&
                if (reason?.source == SendSource.WATCH_FACE) {
                    gap <= REFRESH_GAP_MILLIS &&
                        !after.moved(next.after, minutesBetween(records.last(), next.records.last()))
                } else {
                    gap <= LIVE_GAP_MILLIS && after.modes.indices.any { after.fixed(it) != null }
                }

        SentSubject.VIBRATION -> gap <= LIVE_GAP_MILLIS && patterns == next.patterns

        else -> false
    }
}

/** A face shows another value now; a world time that only went on with the clock does not count. */
private fun SentFaces.moved(next: SentFaces, minutes: Long): Boolean = hands.indices.any { index ->
    val from = fixed(index)
    val to = next.fixed(index)
    from != to && (from == null || to == null || !followsClock(from, to, minutes))
}

/**
 * Whether two positions are the same clock, [minutes] apart: two hands, or one hand on a 0–24 scale. The write ends
 * a little after the position was worked out, hence a tolerance of one minute.
 */
internal fun followsClock(from: HandAngles, to: HandAngles, minutes: Long): Boolean {
    val elapsed = (minutes - 1).coerceAtLeast(0)..minutes + 1
    val minute = from.minute / DEGREES_PER_MINUTE
    val hour = (from.hour - minute / 2).coerceAtLeast(0) / DEGREES_PER_HOUR
    val twoHands = from == clockHands(hour, minute) && elapsed.any { step ->
        val time = ((hour * MINUTES_PER_HOUR + minute + step) % (HOURS_ON_DIAL * MINUTES_PER_HOUR)).toInt()
        to == clockHands(time / MINUTES_PER_HOUR, time % MINUTES_PER_HOUR)
    }
    if (twoHands) return true
    if (from.hour != from.minute || to.hour != to.minute) return false
    // One degree is four minutes on a 0–24 scale.
    val moved = (to.hour - from.hour + FULL_TURN) % FULL_TURN
    return moved in elapsed.first / MINUTES_PER_DEGREE..(elapsed.last + MINUTES_PER_DEGREE - 1) / MINUTES_PER_DEGREE
}

private fun minutesBetween(from: SentRecord, to: SentRecord): Long =
    to.atMillis / MILLIS_PER_MINUTE - from.atMillis / MILLIS_PER_MINUTE

// In the order DialWriter sends them.
private val FACE_COMMANDS = listOf(
    WatchCommand.TIMEZONE,
    WatchCommand.REMOTE_DATA_CONFIG,
    WatchCommand.REMOTE_DATA,
    WatchCommand.DEFAULT_COMPLICATIONS,
)

// A single write can take some seconds on a slow connection.
private const val WRITE_MILLIS = 5_000L
private const val READ_MILLIS = 30_000L
private const val PATTERN_PAUSE_MILLIS = 2_000L

// Hands that follow a stopwatch are written every second, the pulses of a call every three.
private const val LIVE_GAP_MILLIS = 5_000L

// Refreshed every half minute; a sleeping phone is later. Longer pauses are to be seen.
private const val REFRESH_GAP_MILLIS = 5 * 60_000L
private const val MILLIS_PER_MINUTE = 60_000L
private const val MINUTES_PER_HOUR = 60
private const val HOURS_ON_DIAL = 12
private const val FULL_TURN = 360
private const val DEGREES_PER_HOUR = 30
private const val DEGREES_PER_MINUTE = 6
private const val MINUTES_PER_DEGREE = 4

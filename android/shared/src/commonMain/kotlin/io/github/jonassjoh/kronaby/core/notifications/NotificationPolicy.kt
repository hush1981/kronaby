package io.github.jonassjoh.kronaby.core.notifications

import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol

/**
 * Where the main hands point after a notification: dial numbers 1–12 for the hour and the minute hand.
 * A null hand points to 12. Set per app and per person.
 */
data class HandTarget(val hour: Int? = null, val minute: Int? = null) {
    init {
        require(hour == null || hour in NUMBERS)
        require(minute == null || minute in NUMBERS)
        require(hour != null || minute != null)
    }

    fun angles(): HandAngles = HandAngles(((hour ?: 12) % 12) * DEGREES, ((minute ?: 12) % 12) * DEGREES)

    companion object {
        val NUMBERS = 1..12
        private const val DEGREES = 30

        fun of(hour: Int?, minute: Int?): HandTarget? =
            if (hour == null && minute == null) null else HandTarget(hour, minute)
    }
}

data class QuietHours(
    val enabled: Boolean = false,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
    val weekdayMask: Int = EVERY_DAY,
) {
    init {
        require(startMinute in 0 until 1440 && endMinute in 0 until 1440)
        require(startMinute != endMinute)
        require(weekdayMask in 0..EVERY_DAY && weekdayMask and 1 == 0)
    }

    /** ISO weekday bits 1–7 select the day a quiet period starts, including overnight periods. */
    fun contains(minute: Int, isoDayOfWeek: Int): Boolean {
        require(minute in 0 until 1440)
        require(isoDayOfWeek in 1..7)
        if (!enabled) return false
        val startDay = if (startMinute > endMinute && minute < endMinute) {
            if (isoDayOfWeek == 1) 7 else isoDayOfWeek - 1
        } else {
            isoDayOfWeek
        }
        if (weekdayMask and (1 shl startDay) == 0) return false
        return if (startMinute < endMinute) {
            minute in startMinute until endMinute
        } else {
            minute >= startMinute || minute < endMinute
        }
    }

    companion object {
        const val EVERY_DAY = 254
    }
}

/**
 * Per-app text filter. A notification is forwarded only if its title or text contains one of [include]
 * (when set) and none of [exclude]. Case-insensitive substring match.
 */
data class TextFilter(val include: List<String> = emptyList(), val exclude: List<String> = emptyList()) {
    val empty: Boolean get() = include.isEmpty() && exclude.isEmpty()

    fun allows(text: String): Boolean {
        val haystack = text.lowercase()
        if (exclude.any { haystack.contains(it.lowercase()) }) return false
        return include.isEmpty() || include.any { haystack.contains(it.lowercase()) }
    }

    companion object {
        fun words(text: String): List<String> = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
}

data class NotificationSettings(
    val enabled: Boolean = false,
    val apps: Map<String, Int> = emptyMap(),
    val followPhoneDnd: Boolean = true,
    // Nothing is forwarded while the phone's screen is on and unlocked: the user is looking at it already.
    val skipWhilePhoneInUse: Boolean = false,
    val includeSilent: Boolean = false,
    val quietHours: QuietHours = QuietHours(),
    val callsEnabled: Boolean = false,
    val callPulses: Int = 2,
    val hands: Map<String, HandTarget> = emptyMap(),
    val people: Map<String, Map<String, HandTarget>> = emptyMap(),
    val handSeconds: Int = DEFAULT_HAND_SECONDS,
    val textFilters: Map<String, TextFilter> = emptyMap(),
    // Per-app vibration pattern (preset name or "on,off,on" ms); replaces the plain pulses when set.
    val patterns: Map<String, String> = emptyMap(),
    // A forwarded notification that stays unread on the phone vibrates again every so many minutes; 0 = never.
    val remindMinutes: Int = 0,
    val remindTimes: Int = DEFAULT_REMIND_TIMES,
) {
    init {
        require(remindMinutes == 0 || remindMinutes in REMIND_MINUTES_RANGE)
        require(remindTimes in REMIND_TIMES_RANGE)
        require(apps.all { (name, pulses) -> name.isNotBlank() && pulses in PULSE_RANGE })
        require(callPulses in PULSE_RANGE)
        require(handSeconds in HAND_SECONDS_RANGE)
        require(people.values.all { names -> names.keys.all { it.isNotBlank() } })
    }

    /** Only apps with person rules need the sender at all; others never have their notification title read. */
    fun wantsSender(packageName: String): Boolean = people[packageName].orEmpty().isNotEmpty()

    /** Text is read only for apps with a text filter. */
    fun wantsText(packageName: String): Boolean = textFilters[packageName]?.empty == false

    /**
     * A person rule wins over the app's own hands. Names are matched case-insensitively against the notification's
     * sender/conversation names: exact first, then "contains" (so "Anna" also matches "Anna Schmidt").
     */
    fun handsFor(packageName: String, senders: List<String>): HandTarget? {
        val rules = people[packageName].orEmpty()
        val names = senders.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val exact = rules.entries.firstOrNull { (name, _) -> name.trim().lowercase() in names }
        val partial = exact ?: rules.entries.firstOrNull { (name, _) ->
            val wanted = name.trim().lowercase()
            names.any { it.contains(wanted) }
        }
        return partial?.value ?: hands[packageName]
    }

    fun permits(minute: Int, isoDayOfWeek: Int, phoneDnd: Boolean): Boolean =
        enabled && !(followPhoneDnd && phoneDnd) && !quietHours.contains(minute, isoDayOfWeek)

    fun permitsCalls(minute: Int, isoDayOfWeek: Int, phoneDnd: Boolean): Boolean =
        callsEnabled && !(followPhoneDnd && phoneDnd) && !quietHours.contains(minute, isoDayOfWeek)

    companion object {
        // One vibrator_start pattern; no artificial cap below what the watch accepts.
        val PULSE_RANGE = 1..WatchProtocol.MAX_VIBRATION_PULSES
        val HAND_SECONDS_RANGE = 3..60
        const val DEFAULT_HAND_SECONDS = 8
        val REMIND_MINUTES_RANGE = 1..30
        val REMIND_TIMES_RANGE = 1..10
        const val DEFAULT_REMIND_MINUTES = 5
        const val DEFAULT_REMIND_TIMES = 3
    }
}

/** Metadata only. Notification text, titles, contacts and extras never cross this boundary. */
data class NotificationEvent(
    val packageName: String,
    val key: String,
    val postedAt: Long,
    val ongoing: Boolean = false,
    val groupSummary: Boolean = false,
    val silent: Boolean = false,
    val onlyAlertOnce: Boolean = false,
    val localOnly: Boolean = false,
    val suspended: Boolean = false,
    // Sender/conversation names, read only for apps with person rules; kept in memory, never logged.
    val senders: List<String> = emptyList(),
    // Title and message text, read only for apps with a text filter; kept in memory, never logged.
    val text: String = "",
) {
    override fun toString(): String = "NotificationEvent(redacted)"
}

/** Why a notification from a selected app was not forwarded; never carries anything about the notification. */
enum class NotificationSkip { PHONE_DND, QUIET_HOURS, PHONE_IN_USE, SILENT, TEXT_FILTER, NOT_READY, TOO_SOON }

/** Main-thread policy: no queue, no replay, bounded duplicate history and a monotonic flood limit. */
class NotificationPolicy(private val ownPackage: String) {
    private val recent = linkedMapOf<String, Long>()
    private var lastAccepted: Long? = null

    /**
     * Set by [select] when it turns down a notification the user would expect on the watch: a new one from a
     * selected app with forwarding on. Null after an accepted one and for everything that is never forwarded.
     */
    var skipped: NotificationSkip? = null
        private set

    fun remember(event: NotificationEvent) {
        val latest = maxOf(recent[event.key] ?: Long.MIN_VALUE, event.postedAt)
        recent.remove(event.key)
        recent[event.key] = latest
        if (recent.size > HISTORY_LIMIT) recent.remove(recent.keys.first())
    }

    fun removed(key: String) {
        recent.remove(key)
    }

    fun reset() {
        recent.clear()
        lastAccepted = null
        skipped = null
    }

    fun select(
        event: NotificationEvent,
        settings: NotificationSettings,
        elapsedMillis: Long,
        minute: Int,
        isoDayOfWeek: Int,
        phoneDnd: Boolean,
        ready: Boolean,
        phoneInUse: Boolean = false,
    ): Int? {
        skipped = null
        val previous = recent[event.key]
        remember(event)
        if (previous != null && (event.postedAt <= previous || event.onlyAlertOnce)) return null
        if (event.packageName == ownPackage || event.ongoing || event.groupSummary || event.localOnly ||
            event.suspended
        ) {
            return null
        }
        val pulses = settings.apps[event.packageName] ?: return null
        if (!settings.enabled) return null
        if (settings.followPhoneDnd && phoneDnd) return skip(NotificationSkip.PHONE_DND)
        if (settings.quietHours.contains(minute, isoDayOfWeek)) return skip(NotificationSkip.QUIET_HOURS)
        if (settings.skipWhilePhoneInUse && phoneInUse) return skip(NotificationSkip.PHONE_IN_USE)
        if (event.silent && !settings.includeSilent) return skip(NotificationSkip.SILENT)
        val filter = settings.textFilters[event.packageName]
        if (filter != null && !filter.empty && !filter.allows(event.text)) return skip(NotificationSkip.TEXT_FILTER)
        if (!ready) return skip(NotificationSkip.NOT_READY)
        val last = lastAccepted
        if (last != null && elapsedMillis - last < MIN_INTERVAL_MILLIS) return skip(NotificationSkip.TOO_SOON)
        // Reserve before attempting a write: an uncertain BLE outcome must never cause a retry.
        lastAccepted = elapsedMillis
        return pulses
    }

    private fun skip(reason: NotificationSkip): Int? {
        skipped = reason
        return null
    }

    companion object {
        const val MIN_INTERVAL_MILLIS = 5000L
        private const val HISTORY_LIMIT = 128
    }
}

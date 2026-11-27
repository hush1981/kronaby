package io.github.jonassjoh.kronaby.core.notifications

import io.github.jonassjoh.kronaby.core.protocol.WatchProtocol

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

data class NotificationSettings(
    val enabled: Boolean = false,
    val apps: Map<String, Int> = emptyMap(),
    val followPhoneDnd: Boolean = true,
    val includeSilent: Boolean = false,
    val quietHours: QuietHours = QuietHours(),
    val callsEnabled: Boolean = false,
    val callPulses: Int = 2,
) {
    init {
        require(apps.all { (name, pulses) -> name.isNotBlank() && pulses in PULSE_RANGE })
        require(callPulses in PULSE_RANGE)
    }

    fun permits(minute: Int, isoDayOfWeek: Int, phoneDnd: Boolean): Boolean =
        enabled && !(followPhoneDnd && phoneDnd) && !quietHours.contains(minute, isoDayOfWeek)

    fun permitsCalls(minute: Int, isoDayOfWeek: Int, phoneDnd: Boolean): Boolean =
        callsEnabled && !(followPhoneDnd && phoneDnd) && !quietHours.contains(minute, isoDayOfWeek)

    companion object {
        // One vibrator_start pattern; no artificial cap below what the watch accepts.
        val PULSE_RANGE = 1..WatchProtocol.MAX_VIBRATION_PULSES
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
) {
    override fun toString(): String = "NotificationEvent(redacted)"
}

/** Main-thread policy: no queue, no replay, bounded duplicate history and a monotonic flood limit. */
class NotificationPolicy(private val ownPackage: String) {
    private val recent = linkedMapOf<String, Long>()
    private var lastAccepted: Long? = null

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
    }

    fun select(
        event: NotificationEvent,
        settings: NotificationSettings,
        elapsedMillis: Long,
        minute: Int,
        isoDayOfWeek: Int,
        phoneDnd: Boolean,
        ready: Boolean,
    ): Int? {
        val previous = recent[event.key]
        remember(event)
        if (previous != null && (event.postedAt <= previous || event.onlyAlertOnce)) return null
        if (!ready || !settings.permits(minute, isoDayOfWeek, phoneDnd)) return null
        if (event.packageName == ownPackage || event.ongoing || event.groupSummary || event.localOnly ||
            event.suspended
        ) {
            return null
        }
        if (event.silent && !settings.includeSilent) return null
        val pulses = settings.apps[event.packageName] ?: return null
        val last = lastAccepted
        if (last != null && elapsedMillis - last < MIN_INTERVAL_MILLIS) return null
        // Reserve before attempting a write: an uncertain BLE outcome must never cause a retry.
        lastAccepted = elapsedMillis
        return pulses
    }

    companion object {
        const val MIN_INTERVAL_MILLIS = 5000L
        private const val HISTORY_LIMIT = 128
    }
}

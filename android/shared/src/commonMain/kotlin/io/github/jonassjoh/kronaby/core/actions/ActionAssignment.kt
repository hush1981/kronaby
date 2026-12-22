package io.github.jonassjoh.kronaby.core.actions

import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture

/** A reusable start trigger; mode controls are handled by the active feature. */
data class ActionTrigger(val button: WatchButton, val gesture: WatchGesture) {
    init {
        require(gesture != WatchGesture.LONG_PRESS_RELEASE) { "Release is a continuation, not a start trigger" }
    }

    fun matches(event: WatchButtonEvent): Boolean = event.button == button && event.gesture == gesture
}

/** Stable persisted module identity. Originals retain their existing names; copies add #number. */
@JvmInline
value class WatchAction private constructor(val name: String) {
    val number: Int get() = name.substringAfter('#', "1").toInt()
    val base: WatchAction get() = entries.single { it.name == name.substringBefore('#') }
    fun instance(number: Int): WatchAction {
        require(number >= 1)
        return if (number == 1) base else WatchAction("${base.name}#$number")
    }
    override fun toString(): String = name

    companion object {
        val WEBHOOK = WatchAction("WEBHOOK")
        val IFTTT = WatchAction("IFTTT")
        val TALLY_COUNTER = WatchAction("TALLY_COUNTER")
        val MEDIA_PLAY_PAUSE = WatchAction("MEDIA_PLAY_PAUSE")
        val MEDIA_NEXT_TRACK = WatchAction("MEDIA_NEXT_TRACK")
        val MEDIA_PLAY = WatchAction("MEDIA_PLAY")
        val TEMPORARY_DIAL = WatchAction("TEMPORARY_DIAL")
        val MEDIA_PREVIOUS_TRACK = WatchAction("MEDIA_PREVIOUS_TRACK")
        val VOLUME_UP = WatchAction("VOLUME_UP")
        val VOLUME_DOWN = WatchAction("VOLUME_DOWN")
        val FIND_PHONE = WatchAction("FIND_PHONE")
        val MUTE_PHONE = WatchAction("MUTE_PHONE")
        val QUIET_CALL = WatchAction("QUIET_CALL")
        val LOCATION_BOOKMARK = WatchAction("LOCATION_BOOKMARK")
        val HABIT_TRACKER = WatchAction("HABIT_TRACKER")
        val NEXT_DEPARTURE = WatchAction("NEXT_DEPARTURE")
        val MQTT = WatchAction("MQTT")
        val PHONE_DND = WatchAction("PHONE_DND")
        val INTENT_BROADCAST = WatchAction("INTENT_BROADCAST")
        val STOPWATCH = WatchAction("STOPWATCH")
        val TIMER = WatchAction("TIMER")
        val CYCLE_DIAL = WatchAction("CYCLE_DIAL")
        val FLASHLIGHT = WatchAction("FLASHLIGHT")
        val DICE = WatchAction("DICE")
        val EMERGENCY = WatchAction("EMERGENCY")
        val MACRO = WatchAction("MACRO")
        val OPEN_CAMERA = WatchAction("OPEN_CAMERA")
        val SLIDE_NEXT = WatchAction("SLIDE_NEXT")
        val SLIDE_PREVIOUS = WatchAction("SLIDE_PREVIOUS")
        val STOP_ALARM = WatchAction("STOP_ALARM")
        val HOME_ASSISTANT = WatchAction("HOME_ASSISTANT")
        val SNOOZE_ALARM = WatchAction("SNOOZE_ALARM")
        val MORSE_TIME = WatchAction("MORSE_TIME")
        val DECLINE_CALL = WatchAction("DECLINE_CALL")
        val SWITCH_PROFILE = WatchAction("SWITCH_PROFILE")
        val SWITCH_WATCH_PROFILE = WatchAction("SWITCH_WATCH_PROFILE")
        val PAUSE_NOTIFICATIONS = WatchAction("PAUSE_NOTIFICATIONS")
        val STOPWATCH_RESET = WatchAction("STOPWATCH_RESET")

        // Owner identity for automation requests from other apps; not a button module in the catalogue.
        val AUTOMATION = WatchAction("AUTOMATION")

        // Owner identity for notification hand positions; not a button module either.
        val NOTIFICATION = WatchAction("NOTIFICATION")

        // Owner identity for the hand position of drink and move reminders; not a button module either.
        val REMINDER = WatchAction("REMINDER")

        // Retired in-app camera identity, retained for safe upgrade cleanup; not installed in the catalogue.
        val CAMERA = WatchAction("CAMERA")
        val entries: List<WatchAction> = listOf(
            WEBHOOK, IFTTT, TALLY_COUNTER, MEDIA_PLAY_PAUSE, MEDIA_NEXT_TRACK, MEDIA_PLAY,
            TEMPORARY_DIAL, MEDIA_PREVIOUS_TRACK, VOLUME_UP, VOLUME_DOWN, FIND_PHONE, NEXT_DEPARTURE,
            CAMERA, MUTE_PHONE, LOCATION_BOOKMARK, HABIT_TRACKER, QUIET_CALL, MQTT, PHONE_DND, INTENT_BROADCAST,
            STOPWATCH, TIMER, CYCLE_DIAL, FLASHLIGHT, DICE, EMERGENCY, MACRO,
            OPEN_CAMERA, SLIDE_NEXT, SLIDE_PREVIOUS, STOP_ALARM, HOME_ASSISTANT,
            SNOOZE_ALARM, MORSE_TIME, DECLINE_CALL, SWITCH_PROFILE, SWITCH_WATCH_PROFILE, PAUSE_NOTIFICATIONS,
            STOPWATCH_RESET, AUTOMATION, NOTIFICATION, REMINDER,
        )

        fun valueOf(name: String): WatchAction {
            val parts = name.split('#')
            require(parts.size in 1..2)
            val base = entries.single { it.name == parts[0] }
            val value = base.instance(if (parts.size == 1) 1 else parts[1].toInt())
            require(value.name == name)
            return value
        }
    }
}

data class ActionAssignment(val trigger: ActionTrigger, val action: WatchAction)

fun nextModuleCopy(action: WatchAction, existing: Collection<WatchAction>): WatchAction {
    val used = existing.filter { it.base == action.base }.map { it.number }.toSet()
    var number = 2
    while (number in used) number++
    return action.instance(number)
}

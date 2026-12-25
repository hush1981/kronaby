package io.github.jonassjoh.kronaby.core.connection

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** What made the app send something to the watch. The names are stored in the sent history; never rename one. */
enum class SendSource {
    CONNECTION,
    DISCONNECT,
    WATCH_FACE,

    /** A button of the app itself, or a setting changed there. */
    APP,

    /** A pusher action; the detail is its identity. */
    ACTION,

    /** A notification, its repeated reminder or a test; the detail is the package of its app. */
    NOTIFICATION,
    NOTIFICATION_REMINDER,
    NOTIFICATION_TEST,
    CALL,
    LOW_PHONE_BATTERY,
    LOW_WATCH_BATTERY,
    HOURLY_CHIME,
    DRINK_REMINDER,
    MOVE_REMINDER,
    SCHEDULES,
    PHONE_ALARM,
    ACTIVITY,
    CALIBRATION,
    FIND_WATCH,
    AUTOMATION,
}

/**
 * Why something is sent, kept in the coroutine context: whoever starts the work names the reason once, and every
 * command written further down carries it.
 */
data class SendReason(val source: SendSource, val detail: String? = null) :
    AbstractCoroutineContextElement(SendReason) {
    companion object Key : CoroutineContext.Key<SendReason>
}

/** A command written to the watch. [completed] is the GATT write alone; what the watch did with it is not known. */
class SentCommand(val name: String, val packet: ByteArray, val completed: Boolean, val reason: SendReason?)

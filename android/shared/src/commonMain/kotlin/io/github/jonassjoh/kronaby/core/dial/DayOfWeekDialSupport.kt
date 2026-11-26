package io.github.jonassjoh.kronaby.core.dial

import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

/** Official DayOfWeek only supports explicitly marked weekday subdials, never main hands. */
fun dayOfWeekDialSlotAvailable(capabilities: DialCapabilities, index: Int): Boolean =
    index in 1 until capabilities.faceCount && index in capabilities.weekdayScaleDials

fun dayOfWeekDialAvailable(capabilities: DialCapabilities, hasCommand: (WatchCommand) -> Boolean, index: Int): Boolean =
    dayOfWeekDialSlotAvailable(capabilities, index) && nativeCalendarCommandsAvailable(hasCommand)

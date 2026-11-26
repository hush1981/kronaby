package io.github.jonassjoh.kronaby.core.dial

import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

fun dateDialSlotAvailable(capabilities: DialCapabilities, index: Int): Boolean =
    index in 0 until capabilities.faceCount && (index == 0 || index in capabilities.dateScaleDials)

fun dateDialAvailable(capabilities: DialCapabilities, hasCommand: (WatchCommand) -> Boolean, index: Int): Boolean =
    dateDialSlotAvailable(capabilities, index) && nativeCalendarCommandsAvailable(hasCommand)

internal fun nativeCalendarCommandsAvailable(hasCommand: (WatchCommand) -> Boolean): Boolean =
    hasCommand(WatchCommand.DEFAULT_COMPLICATIONS) && hasCommand(WatchCommand.DATETIME) &&
        !hasCommand(WatchCommand.SHOW_VIEW)

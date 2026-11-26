package io.github.jonassjoh.kronaby.core.dial

import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

fun percentageDialSlotAvailable(capabilities: DialCapabilities, index: Int): Boolean =
    index in 0 until capabilities.faceCount && (index == 0 || index in capabilities.hundredScaleDials)

fun phoneBatteryDialAvailable(
    capabilities: DialCapabilities,
    hasCommand: (WatchCommand) -> Boolean,
    index: Int,
): Boolean = percentageDialSlotAvailable(capabilities, index) && capabilities.remoteDataFix &&
    hasCommand(WatchCommand.DEFAULT_COMPLICATIONS) && hasCommand(WatchCommand.REMOTE_DATA) &&
    !hasCommand(WatchCommand.SHOW_VIEW)

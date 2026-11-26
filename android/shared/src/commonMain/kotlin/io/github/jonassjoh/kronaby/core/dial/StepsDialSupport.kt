package io.github.jonassjoh.kronaby.core.dial

import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

/** Main hands are supported slots; subdials must carry the official 0–100 progress scale. */
fun stepsDialAvailable(capabilities: DialCapabilities, hasCommand: (WatchCommand) -> Boolean, index: Int): Boolean =
    percentageDialSlotAvailable(capabilities, index) &&
        hasCommand(WatchCommand.DEFAULT_COMPLICATIONS) && hasCommand(WatchCommand.STEPS_DAY) &&
        !hasCommand(WatchCommand.SHOW_VIEW)

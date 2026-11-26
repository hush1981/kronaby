package io.github.jonassjoh.kronaby.core.actions

import kotlinx.coroutines.delay

/** Subsequent hold steps only; the caller performs the initial step and owns cleanup. */
suspend fun repeatHeldVolume(holding: () -> Boolean, step: () -> Boolean) {
    repeat(MAX_HOLD_STEPS) {
        delay(REPEAT_MS)
        if (!holding() || !step()) return
    }
}

private const val REPEAT_MS = 400L
private const val MAX_HOLD_STEPS = 25

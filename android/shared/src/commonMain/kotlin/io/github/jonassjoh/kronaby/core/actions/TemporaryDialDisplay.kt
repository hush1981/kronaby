package io.github.jonassjoh.kronaby.core.actions

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

object TemporaryDialDuration {
    const val DEFAULT_SECONDS = 10
    val range = 1..300
}

/** Cancellation (including disable/disconnect) always gives the owner a chance to restore its saved face. */
suspend fun displayTemporaryDial(seconds: Int, show: suspend () -> Boolean, restore: suspend () -> Unit) {
    require(seconds in TemporaryDialDuration.range)
    try {
        if (show()) delay(seconds * 1000L)
    } finally {
        withContext(NonCancellable) { restore() }
    }
}

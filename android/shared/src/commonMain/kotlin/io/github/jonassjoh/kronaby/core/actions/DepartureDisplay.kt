package io.github.jonassjoh.kronaby.core.actions

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

const val DEFAULT_DEPARTURE_DISPLAY_SECONDS = 15

/** Loading frames stop before result frames; every exit restores, including failed fetches and cancellation. */
suspend fun displayDepartures(
    seconds: Int = DEFAULT_DEPARTURE_DISPLAY_SECONDS,
    fetch: suspend () -> List<TransitDeparture>,
    loading: suspend (Int) -> Unit,
    show: suspend (List<TransitDeparture>) -> Boolean,
    restore: suspend () -> Unit,
) {
    displayTemporaryDial(seconds, show = {
        val departures = coroutineScope {
            val stopLoading = CompletableDeferred<Unit>()
            val animation = launch {
                var frame = 0
                while (isActive && !stopLoading.isCompleted) {
                    // Cancelling an in-flight GATT operation closes the transport. Finish this frame
                    // before yielding display ownership to the result or restoration.
                    withContext(NonCancellable) { loading(frame++) }
                    withTimeoutOrNull(750) { stopLoading.await() }
                }
            }
            try {
                fetch()
            } finally {
                withContext(NonCancellable) {
                    stopLoading.complete(Unit)
                    animation.join()
                }
            }
        }
        show(departures)
    }, restore = restore)
}

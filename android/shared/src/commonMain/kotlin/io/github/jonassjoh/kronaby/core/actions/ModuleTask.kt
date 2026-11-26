package io.github.jonassjoh.kronaby.core.actions

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** A mode remains active until its body and cancellation cleanup finish. Confined to the host dispatcher. */
class ModuleTask(private val scope: CoroutineScope, private val changed: () -> Unit) {
    private var job: Job? = null
    val active: Boolean get() = job?.isCompleted == false

    fun start(block: suspend () -> Unit): Boolean {
        if (active) return false
        val next = scope.launch(start = CoroutineStart.LAZY) { block() }
        job = next
        next.invokeOnCompletion {
            if (job === next) {
                job = null
                changed()
            }
        }
        changed()
        next.start()
        return true
    }

    fun cancel() {
        job?.cancel()
    }

    suspend fun cleanup() {
        val current = job
        current?.cancel()
        current?.join()
    }
}

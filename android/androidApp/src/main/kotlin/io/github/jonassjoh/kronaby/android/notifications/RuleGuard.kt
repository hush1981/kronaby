package io.github.jonassjoh.kronaby.android.notifications

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** What a search through an app's rules came to: the rule that fits (null: none), or given up on as too slow. */
data class RuleSearchResult(val rule: String?, val givenUp: Boolean = false)

/** Runs a search through rules of which some are regular expressions. */
fun interface RuleSearch {
    suspend fun search(find: () -> String?): RuleSearchResult
}

/**
 * A regular expression the user wrote can backtrack for seconds or without end, and the engine cannot be stopped.
 * So a search runs on a thread of its own, never on the caller's, and is given up on after [budgetMillis]. A search
 * given up on goes on in the background, at the lowest priority, until it ends by itself; the next search gets a
 * new thread. Searches take turns, so that one waiting behind a slow one still has its whole time.
 */
class RuleGuard(private val budgetMillis: Long = BUDGET_MILLIS) : RuleSearch {
    private class Worker {
        @Volatile
        var thread: Thread? = null
        val executor: ExecutorService = Executors.newSingleThreadExecutor { search ->
            Thread(search, "notification-rules").apply { isDaemon = true }.also { thread = it }
        }
    }

    private val turn = Mutex()
    private var worker: Worker? = null

    override suspend fun search(find: () -> String?): RuleSearchResult = turn.withLock {
        val current = worker ?: Worker().also { worker = it }
        val found = CompletableDeferred<RuleSearchResult>()
        current.executor.execute { found.complete(RuleSearchResult(runCatching(find).getOrNull())) }
        try {
            withTimeoutOrNull(budgetMillis) { found.await() } ?: RuleSearchResult(null, givenUp = true)
        } finally {
            // Given up on, or the caller went away: what still runs must not hold up the next search.
            if (!found.isCompleted) {
                worker = null
                current.thread?.priority = Thread.MIN_PRIORITY
                current.executor.shutdown()
            }
        }
    }

    companion object {
        const val BUDGET_MILLIS = 500L
    }
}

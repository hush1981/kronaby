package io.github.jonassjoh.kronaby.android.notifications

import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuleGuardTest {
    @Test
    fun aSearchReturnsItsRuleAndAFailedOneNone() = runBlocking<Unit> {
        val guard = RuleGuard()
        assertEquals(RuleSearchResult("Anna"), guard.search { "Anna" })
        assertEquals(RuleSearchResult(null), guard.search { null })
        assertEquals(RuleSearchResult(null), guard.search { error("engine") })
    }

    @Test
    fun aSearchThatTakesTooLongIsGivenUpOnAndTheNextOneStillRuns() = runBlocking<Unit> {
        val guard = RuleGuard(budgetMillis = 300)
        val release = CountDownLatch(1)
        try {
            val stuck = guard.search {
                release.await(30, TimeUnit.SECONDS)
                "late"
            }
            assertTrue(stuck.givenUp)
            // The search given up on still holds its thread; a new one takes the next search.
            assertEquals(RuleSearchResult("Bob"), guard.search { "Bob" })
        } finally {
            release.countDown()
        }
    }

    @Test
    fun aSearchWaitingBehindASlowOneStillHasItsWholeTime() = runBlocking<Unit> {
        val guard = RuleGuard(budgetMillis = 300)
        val release = CountDownLatch(1)
        try {
            val stuck = async {
                guard.search {
                    release.await(30, TimeUnit.SECONDS)
                    "late"
                }
            }
            val waiting = async { guard.search { "Bob" } }
            assertTrue(stuck.await().givenUp)
            assertEquals(RuleSearchResult("Bob"), waiting.await())
        } finally {
            release.countDown()
        }
    }

    @Test
    fun aSearchWhoseCallerWentAwayDoesNotHoldUpTheNextOne() = runBlocking<Unit> {
        val guard = RuleGuard(budgetMillis = 300)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        try {
            val left = launch {
                guard.search {
                    started.countDown()
                    release.await(30, TimeUnit.SECONDS)
                    "late"
                }
            }
            yield()
            assertTrue(started.await(5, TimeUnit.SECONDS))
            left.cancelAndJoin()
            assertEquals(RuleSearchResult("Bob"), guard.search { "Bob" })
        } finally {
            release.countDown()
        }
    }
}

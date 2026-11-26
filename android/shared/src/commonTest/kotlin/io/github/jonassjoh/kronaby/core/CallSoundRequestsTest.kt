package io.github.jonassjoh.kronaby.core

import io.github.jonassjoh.kronaby.core.actions.CallSoundRequests
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CallSoundRequestsTest {
    @Test
    fun copiesShareOurHintAndOnlyTheLastOwnerReleasesIt() {
        val hints = mutableListOf<Boolean>()
        val requests = CallSoundRequests()
        val first = Any()
        val second = Any()
        assertFalse(requests.acquire(first))
        requests.bind(Any(), hints::add)
        assertTrue(requests.acquire(first))
        assertTrue(requests.acquire(first))
        assertTrue(requests.acquire(second))
        assertEquals(listOf(true), hints)
        requests.release(first)
        assertEquals(listOf(true), hints)
        requests.release(second)
        requests.release(second)
        assertEquals(listOf(true, false), hints)
    }

    @Test
    fun callEndAndServiceReplacementInvalidateOldOwnersWithoutClearingTheNewService() {
        val requests = CallSoundRequests()
        val oldEndpoint = Any()
        val newEndpoint = Any()
        val oldHints = mutableListOf<Boolean>()
        val newHints = mutableListOf<Boolean>()
        val first = Any()
        val second = Any()
        requests.bind(oldEndpoint, oldHints::add)
        requests.acquire(first)
        val generation = requests.generation
        requests.callEnded()
        assertTrue(generation != requests.generation)
        assertEquals(listOf(true, false), oldHints)
        requests.bind(newEndpoint, newHints::add)
        requests.acquire(second)
        requests.unbind(oldEndpoint)
        requests.release(first)
        assertEquals(listOf(true), newHints)
        requests.unbind(newEndpoint)
        assertEquals(listOf(true, false), newHints)
        assertFalse(requests.acquire(first))
    }

    @Test
    fun failedAcquisitionRollbackAndReleaseRemainRecoverable() {
        val requests = CallSoundRequests()
        val owner = Any()
        var fail = true
        val hints = mutableListOf<Boolean>()
        requests.bind(Any()) {
            hints += it
            if (fail) error("Platform failure")
        }
        assertFalse(requests.acquire(owner))
        assertEquals(listOf(true, false), hints)
        assertFalse(requests.release(owner))
        fail = false
        assertTrue(requests.release(owner))
        assertEquals(false, hints.last())
        assertTrue(requests.acquire(owner))
        fail = true
        assertFalse(requests.callEnded())
        fail = false
        assertTrue(requests.clear())
    }
}

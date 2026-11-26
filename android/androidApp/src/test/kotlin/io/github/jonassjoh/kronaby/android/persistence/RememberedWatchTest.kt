package io.github.jonassjoh.kronaby.android.persistence

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class RememberedWatchTest {
    @Test
    fun selectionCanBePausedWithoutLosingItsTarget() {
        val saved = RememberedWatch("AA:BB:CC:DD:EE:FF")
        val paused = saved.copy(reconnectOnOpen = false)
        assertEquals(saved.address, paused.address)
        assertFalse(paused.reconnectOnOpen)
    }

    @Test
    fun malformedAddressesAreRejected() {
        for (value in listOf("", "unknown", "AA:BB:CC:DD:EE", "GG:BB:CC:DD:EE:FF")) {
            assertFailsWith<IllegalArgumentException> { RememberedWatch(value) }
        }
    }
}

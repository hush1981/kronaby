package io.github.jonassjoh.kronaby.android.modules.phone

import kotlin.test.Test
import kotlin.test.assertEquals

class AlarmVolumeOverrideTest {
    @Test
    fun restoresOriginalVolumeButPreservesAUserChange() {
        var current = 2
        val override = AlarmVolumeOverride({ current }, { 9 }, { current = it })
        override.start()
        override.start()
        assertEquals(9, current)
        override.restore()
        assertEquals(2, current)
        override.start()
        current = 5
        override.restore()
        assertEquals(5, current)
        override.restore()
        assertEquals(5, current)
    }
}

package io.github.jonassjoh.kronaby.android.modules

import io.github.jonassjoh.kronaby.android.modules.automation.defaultHaService
import io.github.jonassjoh.kronaby.android.modules.automation.orderedHaCall
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeAssistantCallTest {
    @Test
    fun serviceAndEntityEnteredTheWrongWayRoundAreSwapped() {
        assertEquals("scene.turn_on" to "scene.cozy", orderedHaCall("scene.cozy", "scene.turn_on"))
        assertEquals(
            "automation.trigger" to "automation.titelname_senden",
            orderedHaCall("automation.titelname_senden", "automation.trigger"),
        )
    }

    @Test
    fun correctOrderAndSpecialTargetsAreLeftAlone() {
        assertEquals("lock.open" to "lock.door", orderedHaCall("lock.open", "lock.door"))
        assertEquals("light.turn_off" to "all", orderedHaCall("light.turn_off", "all"))
        assertEquals("script.turn_on" to "", orderedHaCall("script.turn_on", ""))
        assertEquals("notify.phone" to "", orderedHaCall("notify.phone", ""))
    }

    @Test
    fun pickedEntityGetsAFittingService() {
        assertEquals("scene.turn_on", defaultHaService("scene.cozy"))
        assertEquals("automation.trigger", defaultHaService("automation.x"))
        assertEquals("light.toggle", defaultHaService("light.x"))
    }
}

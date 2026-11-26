package io.github.jonassjoh.kronaby.core.dial

enum class DisplayUpdate { UNCHANGED, SHOWN, RESTORED }

/** Persist before entering; restore the complete saved face before clearing the recovery marker. */
suspend fun syncModuleDisplay(
    active: () -> Boolean,
    eligible: () -> Boolean,
    restoreRequired: () -> Boolean,
    show: suspend () -> Unit,
    restore: suspend () -> Unit,
    markRestore: suspend (Boolean) -> Unit,
): DisplayUpdate {
    if (active() && eligible()) markRestore(true)
    return if (active() && eligible()) {
        show()
        DisplayUpdate.SHOWN
    } else if (restoreRequired()) {
        restore()
        markRestore(false)
        DisplayUpdate.RESTORED
    } else {
        DisplayUpdate.UNCHANGED
    }
}

/** A stepped rotation using the existing remote-hand protocol, not an unsupported motor command. */
fun rotatingHands(frame: Int, count: Int): List<HandAngles> {
    require(count in 1..3)
    val angle = ((frame % 4 + 4) % 4) * 90
    return List(count) { HandAngles(angle, angle) }
}

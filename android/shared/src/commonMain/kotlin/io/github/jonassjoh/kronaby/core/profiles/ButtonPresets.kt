package io.github.jonassjoh.kronaby.core.profiles

import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.protocol.WatchButton

/**
 * Twelve layouts per button, the only place gestures are saved. A button's active preset follows the gestures
 * currently on that button, so switching away and back restores them. A preset that was never used is empty.
 * A [ButtonProfile] names one preset per button.
 */
data class ButtonPresets(
    val saved: Map<WatchButton, Map<Int, List<ActionAssignment>>> = emptyMap(),
    val active: Map<WatchButton, Int> = emptyMap(),
) {
    fun active(button: WatchButton): Int = active[button]?.takeIf { it in NUMBERS } ?: 1

    /** Stores each button's current gestures in its active preset. */
    fun mirror(current: List<ActionAssignment>): ButtonPresets = copy(
        saved = WatchButton.entries.associateWith { button ->
            saved[button].orEmpty() + (active(button) to current.filter { it.trigger.button == button })
        },
    )

    /**
     * Makes [number] the active preset of [button]. Returns the presets and the complete new layout; the other
     * buttons keep their gestures. [switcher] is the gesture that asked: when it sits on [button] and the preset
     * leaves it free, it stays, so the same gesture can switch again.
     */
    fun switch(
        button: WatchButton,
        number: Int,
        current: List<ActionAssignment>,
        switcher: ActionAssignment? = null,
    ): Pair<ButtonPresets, List<ActionAssignment>> {
        require(number in NUMBERS)
        val mirrored = mirror(current)
        val layout = ProfileSwitch.layout(
            mirrored.saved[button]?.get(number).orEmpty(),
            switcher?.takeIf { it.trigger.button == button },
        )
        val presets = mirrored.copy(
            saved = mirrored.saved + (button to (mirrored.saved[button].orEmpty() + (number to layout))),
            active = mirrored.active + (button to number),
        )
        return presets to (current.filter { it.trigger.button != button } + layout)
    }

    /** Makes [numbers] the active presets, button by button: what applying a profile does. */
    fun select(
        numbers: Map<WatchButton, Int>,
        current: List<ActionAssignment>,
        switcher: ActionAssignment? = null,
    ): Pair<ButtonPresets, List<ActionAssignment>> = numbers.entries.fold(this to current) { (presets, layout), entry ->
        presets.switch(entry.key, entry.value, layout, switcher)
    }

    companion object {
        val NUMBERS = 1..12

        /** The preset after [active] when cycling through the first [count] presets. */
        fun next(active: Int, count: Int): Int = if (active >= count.coerceIn(NUMBERS)) 1 else active + 1

        /**
         * Confirmation on the main hands: the hour hand points to the button (2 top, 3 crown, 4 bottom, where the
         * pushers sit on the case), the minute hand to the preset's hour mark (12 for preset 12).
         */
        fun hands(button: WatchButton, number: Int): HandAngles {
            require(number in NUMBERS)
            val hour = when (button) {
                WatchButton.TOP -> 2
                WatchButton.CROWN -> 3
                WatchButton.BOTTOM -> 4
            }
            return HandAngles(hour * DEGREES_PER_HOUR, number % 12 * DEGREES_PER_HOUR)
        }

        private const val DEGREES_PER_HOUR = 30
    }
}

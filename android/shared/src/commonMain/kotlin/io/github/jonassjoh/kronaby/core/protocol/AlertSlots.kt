package io.github.jonassjoh.kronaby.core.protocol

/**
 * The vibration slot of each of the watch's own alerts: slot 1 buzzes once, slot 2 twice, slot 3 three times.
 * Observed on an Apex (firmware 20180911.01.03): the phone-out-of-range alert in slot 2 also turned the hands to 2.
 */
data class AlertSlots(
    val getMoving: Int = 1,
    val stepGoal: Int = 2,
    val phoneOutOfRange: Int = 2,
    val alarm: Int = 3,
) {
    init {
        require(getMoving in RANGE && stepGoal in RANGE && phoneOutOfRange in RANGE && alarm in RANGE)
    }

    companion object {
        val RANGE = 1..3
    }
}

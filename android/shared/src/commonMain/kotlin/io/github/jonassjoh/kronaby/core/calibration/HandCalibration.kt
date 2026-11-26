package io.github.jonassjoh.kronaby.core.calibration

import io.github.jonassjoh.kronaby.core.dial.DialCapabilities
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand

data class CalibrationHand(val face: Int, val hand: Int, val paired: Boolean = false)

object HandCalibration {
    val INCREMENTS = setOf(-10, -1, 1, 10)

    fun hands(capabilities: DialCapabilities): List<CalibrationHand> {
        val counts = capabilities.handCounts
        if (counts.size != capabilities.faceCount || counts.size !in 1..3 || counts.any { it !in 1..2 }) {
            return emptyList()
        }
        return counts.flatMapIndexed { face, count ->
            // Official calibration pager: minute (1) before hour (0); a single reported hand uses index zero.
            (0 until count).reversed().map { CalibrationHand(face, it, count == 2) }
        }
    }

    fun command(hasCommand: (WatchCommand) -> Boolean): WatchCommand? = when {
        !hasCommand(WatchCommand.RECALIBRATE) || hasCommand(WatchCommand.SHOW_VIEW) -> null
        hasCommand(WatchCommand.RECALIBRATE_HAND) -> WatchCommand.RECALIBRATE_HAND
        hasCommand(WatchCommand.RECALIBRATE_MOVE) -> WatchCommand.RECALIBRATE_MOVE
        else -> null
    }

    fun mode(commandId: Int, enabled: Boolean): ByteArray {
        require(commandId in 0..65535)
        return MessagePack.encode(mapOf(commandId to enabled))
    }

    fun move(commandId: Int, command: WatchCommand, hand: CalibrationHand, increment: Int): ByteArray {
        require(commandId in 0..65535 && hand.face in 0..2 && hand.hand in 0..1 && increment in INCREMENTS)
        val value = when (command) {
            WatchCommand.RECALIBRATE_HAND -> listOf(hand.face, hand.hand, increment)
            WatchCommand.RECALIBRATE_MOVE -> listOf(hand.face * 2 + hand.hand, increment)
            else -> throw IllegalArgumentException("Not a calibration movement command")
        }
        return MessagePack.encode(mapOf(commandId to value))
    }
}

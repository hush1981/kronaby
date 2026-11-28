package io.github.jonassjoh.kronaby.core.activity

import io.github.jonassjoh.kronaby.core.protocol.MessagePack

data class WatchSteps(val count: Int, val dayOfMonth: Int)

/** A consumed response with an unsupported or invalid activity payload, distinct from a transport failure. */
class InvalidStepsResponse : IllegalArgumentException("Invalid steps response")

object StepGoal {
    // Fork: finer than the official app (1,000 steps): 500-step increments from 500.
    const val DEFAULT = 10_000
    const val INTERVAL = 500
    val RANGE = 500..30_000

    fun valid(value: Int): Boolean = value in RANGE && value % INTERVAL == 0
}

object StepsProtocol {
    // Read request shape: [command, day offset]; offset 0 is today.
    fun today(commandId: Int): ByteArray = day(commandId, 0)

    // Previous days are offsets 1 through 7.
    fun day(commandId: Int, daysAgo: Int): ByteArray {
        require(commandId in 0..65535 && daysAgo in 0..HISTORY_DAYS)
        return MessagePack.encode(listOf(commandId, daysAgo))
    }

    const val HISTORY_DAYS = 7

    fun target(commandId: Int, goal: Int): ByteArray {
        require(commandId in 0..65535 && StepGoal.valid(goal))
        return MessagePack.encode(mapOf(commandId to goal))
    }

    fun decode(commandId: Int, bytes: ByteArray): WatchSteps = try {
        require(commandId in 0..65535)
        val envelope = MessagePack.decode(bytes) as? Map<*, *> ?: throw InvalidStepsResponse()
        require(envelope.size == 1 && envelope.containsKey(commandId.toLong()))
        val values = envelope[commandId.toLong()] as? List<*> ?: throw InvalidStepsResponse()
        require(values.size == 2 || values.size == 4)
        require(values.all { it is Long && it in 0..Int.MAX_VALUE.toLong() })
        val count = values.first() as Long
        val day = values.last() as Long
        require(day in 1..31)
        // Index 0 and either index 1 or 3 carry step totals; other fields do not.
        WatchSteps(count.toInt(), day.toInt())
    } catch (_: IllegalArgumentException) {
        throw InvalidStepsResponse()
    } catch (_: IllegalStateException) {
        throw InvalidStepsResponse()
    }
}

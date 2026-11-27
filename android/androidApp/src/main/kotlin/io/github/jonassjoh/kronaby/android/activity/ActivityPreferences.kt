package io.github.jonassjoh.kronaby.android.activity

import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.activity.StepGoal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class StepSnapshot(val date: LocalDate, val count: Int, val observedAt: Instant, val zoneId: String? = null)

/** Local observations, not a complete daily history imported from the watch. */
class ActivityPreferences(private val store: ModulePreferences) {
    fun goal(): Int? = store.integer(GOAL).takeIf(StepGoal::valid)

    fun observations(): List<StepSnapshot> = decode(store.string(OBSERVATIONS))

    // On unless the user turned it off; collection only reads, it never writes to the watch.
    fun automaticCollection(): Boolean = store.boolean(AUTOMATIC_COLLECTION, true)

    fun saveAutomaticCollection(enabled: Boolean) {
        store.edit(durable = true) { it.boolean(AUTOMATIC_COLLECTION, enabled) }
    }

    /** Off leaves goal and collection to another app, such as the official one. */
    fun managed(): Boolean = store.boolean(MANAGED, false)

    fun saveManaged(managed: Boolean) {
        store.edit(durable = true) { it.boolean(MANAGED, managed) }
    }

    fun saveGoal(goal: Int) {
        require(StepGoal.valid(goal))
        store.edit(durable = true) { it.integer(GOAL, goal) }
    }

    fun saveObservation(snapshot: StepSnapshot): List<StepSnapshot> = saveObservations(listOf(snapshot))

    fun saveObservations(snapshots: List<StepSnapshot>): List<StepSnapshot> {
        require(snapshots.size in 1..HISTORY_LIMIT && snapshots.map { it.date }.distinct().size == snapshots.size)
        require(snapshots.all { it.count >= 0 && it.observedAt.toEpochMilli() >= 0 })
        snapshots.forEach { it.zoneId?.let(ZoneId::of) }
        val dates = snapshots.map { it.date }.toSet()
        val updated = (observations().filterNot { it.date in dates } + snapshots)
            .sortedByDescending { it.date }.take(HISTORY_LIMIT)
        val encoded = "2;" + updated.joinToString(";") {
            "${it.date},${it.count},${it.observedAt.toEpochMilli()},${it.zoneId.orEmpty()}"
        }
        store.edit(durable = true) { it.string(OBSERVATIONS, encoded) }
        return updated
    }

    private fun decode(value: String): List<StepSnapshot> = try {
        if (value.isEmpty()) {
            emptyList()
        } else {
            val fields = value.split(';')
            val version = fields.first()
            require(version in setOf("1", "2") && fields.size in 2..HISTORY_LIMIT + 1)
            fields.drop(1).map { row ->
                val parts = row.split(',')
                require(parts.size == if (version == "1") 3 else 4)
                val count = parts[1].toInt()
                val millis = parts[2].toLong()
                require(count >= 0 && millis >= 0)
                val zone = if (version == "2") parts[3].takeIf { it.isNotEmpty() }?.also { ZoneId.of(it) } else null
                StepSnapshot(LocalDate.parse(parts[0]), count, Instant.ofEpochMilli(millis), zone)
            }.also { rows -> require(rows.map { it.date }.distinct().size == rows.size) }
                .sortedByDescending { it.date }
        }
    } catch (_: Exception) {
        emptyList()
    }

    companion object {
        const val HISTORY_LIMIT = 31
        private const val GOAL = "activity.goal"
        private const val OBSERVATIONS = "activity.observations.v1"
        private const val AUTOMATIC_COLLECTION = "activity.automatic"
        private const val MANAGED = "activity.managed"
    }
}

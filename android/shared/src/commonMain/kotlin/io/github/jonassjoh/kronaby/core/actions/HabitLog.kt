package io.github.jonassjoh.kronaby.core.actions

data class HabitDay(val epochDay: Long, val count: Int)

/** Local calendar-date counts; one recognized assignment records one completion, never a firmware press count. */
object HabitLog {
    const val DEFAULT_GOAL = 8
    val GOALS = 1..1000
    const val HISTORY_LIMIT = 31
    const val MAX_COUNT = 100_000
    private const val MAX_EPOCH_DAY = 2_932_896L

    private fun valid(rows: List<HabitDay>): Boolean = rows.size <= HISTORY_LIMIT &&
        rows.map { it.epochDay }.distinct().size == rows.size &&
        rows.all { it.epochDay in 0..MAX_EPOCH_DAY && it.count in 0..MAX_COUNT }

    fun record(rows: List<HabitDay>, epochDay: Long): List<HabitDay> {
        require(valid(rows) && epochDay in 0..MAX_EPOCH_DAY)
        val count = rows.singleOrNull { it.epochDay == epochDay }?.count ?: 0
        require(count < MAX_COUNT)
        return (rows.filterNot { it.epochDay == epochDay } + HabitDay(epochDay, count + 1))
            .sortedByDescending { it.epochDay }.take(HISTORY_LIMIT)
    }

    fun encode(rows: List<HabitDay>): String {
        require(valid(rows))
        return "1;" + rows.joinToString(";") { "${it.epochDay},${it.count}" }
    }

    fun decode(text: String): List<HabitDay>? = runCatching {
        require(text.startsWith("1;") && text.length <= 1024)
        val body = text.removePrefix("1;")
        val rows = if (body.isEmpty()) {
            emptyList()
        } else {
            body.split(';').map { row ->
                val fields = row.split(',')
                require(fields.size == 2)
                HabitDay(fields[0].toLong(), fields[1].toInt())
            }
        }
        require(valid(rows))
        rows.sortedByDescending { it.epochDay }
    }.getOrNull()
}

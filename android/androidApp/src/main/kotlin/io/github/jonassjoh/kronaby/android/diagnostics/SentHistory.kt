package io.github.jonassjoh.kronaby.android.diagnostics

import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.core.connection.SentCommand
import io.github.jonassjoh.kronaby.core.history.SentRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Everything sent to the watches, one file per watch and day in the app's private storage, kept for [KEEP_DAYS] days.
 * Like the diagnostic log, all file work runs on [io], one task after the other, so sending never waits for storage.
 */
class SentHistory internal constructor(
    private val directory: File,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val now: () -> Instant = Instant::now,
    private val io: Executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "sent-history").apply { isDaemon = true }
    },
) {
    private val mutableRevision = MutableStateFlow(0)

    /** Changes with every command added and when a history was deleted. */
    val revision = mutableRevision.asStateFlow()

    // Only touched on io.
    private var prunedOn: LocalDate? = null

    init {
        execute { prune(today()) }
    }

    fun today(): LocalDate = day(now().toEpochMilli())

    fun add(address: String, command: SentCommand) {
        val record = SentRecord(now().toEpochMilli(), command)
        execute {
            val day = day(record.atMillis)
            prune(day)
            val file = file(address, day)
            file.parentFile?.mkdirs()
            file.appendText(record.encode() + "\n")
            mutableRevision.update { it + 1 }
        }
    }

    /** What was sent on [day], oldest first, including everything added before this call. */
    suspend fun day(address: String, day: LocalDate): List<SentRecord> {
        val lines = withContext(io.asCoroutineDispatcher()) {
            runCatching { file(address, day).readLines() }.getOrDefault(emptyList())
        }
        return withContext(Dispatchers.Default) { lines.mapNotNull(SentRecord::decode) }
    }

    /** Deletes everything kept for the watch at [address]. */
    fun clear(address: String) = execute {
        dayFiles(watchDirectory(address)).forEach { it.delete() }
        mutableRevision.update { it + 1 }
    }

    /** The watch slot is gone: nothing more is added. What was sent stays until its days are over. */
    fun close() {
        (io as? ExecutorService)?.shutdown()
    }

    /** Storage problems and a closed history must never get in the way of sending. */
    private fun execute(task: () -> Unit) {
        try {
            io.execute { runCatching(task) }
        } catch (_: RejectedExecutionException) {
            // Closed.
        }
    }

    private fun prune(today: LocalDate) {
        if (prunedOn == today) return
        prunedOn = today
        val oldest = today.minusDays(KEEP_DAYS - 1L)
        directory.listFiles().orEmpty().flatMap(::dayFiles).forEach { file ->
            if (LocalDate.parse(file.name.removeSuffix(SUFFIX)).isBefore(oldest)) file.delete()
        }
    }

    private fun day(atMillis: Long): LocalDate = Instant.ofEpochMilli(atMillis).atZone(zone()).toLocalDate()

    private fun dayFiles(watch: File): List<File> = watch.listFiles().orEmpty().filter { file ->
        file.name.endsWith(SUFFIX) && runCatching { LocalDate.parse(file.name.removeSuffix(SUFFIX)) }.isSuccess
    }

    private fun watchDirectory(address: String) = directory.resolve(WatchActionStore.digest(address.uppercase()))

    private fun file(address: String, day: LocalDate) = watchDirectory(address).resolve("$day$SUFFIX")

    companion object {
        /** Also named in the page's introduction and in the privacy text. */
        const val KEEP_DAYS = 7
        private const val SUFFIX = ".log"

        fun directory(filesDirectory: File): File = filesDirectory.resolve("sent-history")
    }
}

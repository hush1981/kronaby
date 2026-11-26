package io.github.jonassjoh.kronaby.android.health

import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.activity.StepSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

data class HealthStepsPlan(
    val clientId: String,
    val version: Long,
    val start: Instant,
    val end: Instant,
    val startOffset: ZoneOffset,
    val endOffset: ZoneOffset,
    val count: Long,
) {
    override fun toString(): String = "HealthStepsPlan(<redacted>)"

    companion object {
        fun create(watchKey: String, snapshot: StepSnapshot, now: ZonedDateTime): HealthStepsPlan {
            require(watchKey.isNotBlank() && snapshot.count >= 0)
            val zone = ZoneId.of(requireNotNull(snapshot.zoneId))
            require(zone == now.zone && snapshot.date == now.toLocalDate())
            require(snapshot.observedAt.atZone(zone).toLocalDate() == snapshot.date)
            val start = snapshot.date.atStartOfDay(zone)
            require(snapshot.observedAt > start.toInstant() && snapshot.observedAt <= now.toInstant())
            val hash = MessageDigest.getInstance("SHA-256").digest(watchKey.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return HealthStepsPlan(
                "watch-steps:$hash:${snapshot.date}",
                snapshot.observedAt.toEpochMilli(),
                start.toInstant(),
                snapshot.observedAt,
                start.offset,
                snapshot.observedAt.atZone(zone).offset,
                snapshot.count.toLong(),
            )
        }
    }
}

data class HealthExportState(val selected: Boolean = false, val busy: Boolean = false, val message: Int? = null)

/** Explicit immutable snapshot export; no reads, automatic sync or retry. */
class HealthStepsExport(
    private val scope: CoroutineScope,
    private val permitted: () -> Boolean,
    private val write: suspend (HealthStepsPlan) -> Unit,
    private val now: () -> ZonedDateTime = ZonedDateTime::now,
) {
    private val mutableState = MutableStateFlow(HealthExportState())
    val state = mutableState.asStateFlow()
    private var key: String? = null
    private var generation = 0
    private var job: Job? = null

    fun load(watchKey: String?) {
        generation++
        job?.cancel()
        key = watchKey
        mutableState.value = HealthExportState(selected = watchKey != null)
    }

    fun export(snapshot: StepSnapshot?): Boolean {
        val watchKey = key ?: return false
        if (state.value.busy) return false
        if (!permitted()) {
            mutableState.value = state.value.copy(message = R.string.health_permission_needed)
            return false
        }
        val plan = runCatching { HealthStepsPlan.create(watchKey, requireNotNull(snapshot), now()) }.getOrNull()
        if (plan == null) {
            mutableState.value = state.value.copy(message = R.string.health_fresh_reading)
            return false
        }
        val token = generation
        mutableState.value = state.value.copy(busy = true, message = null)
        job = scope.launch {
            try {
                check(permitted())
                check(
                    withTimeoutOrNull(EXPORT_TIMEOUT_MILLIS) {
                        write(plan)
                        true
                    } == true,
                )
                if (token == generation) mutableState.value = state.value.copy(message = R.string.health_sent)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (token == generation) mutableState.value = state.value.copy(message = R.string.health_failed)
            } finally {
                if (token == generation) mutableState.value = state.value.copy(busy = false)
            }
        }
        return true
    }

    companion object {
        const val EXPORT_TIMEOUT_MILLIS = 30_000L
    }
}

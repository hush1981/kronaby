package io.github.jonassjoh.kronaby.android.activity

import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.persistence.ModulePreferences
import io.github.jonassjoh.kronaby.core.activity.InvalidStepsResponse
import io.github.jonassjoh.kronaby.core.activity.StepGoal
import io.github.jonassjoh.kronaby.core.activity.StepsProtocol
import io.github.jonassjoh.kronaby.core.connection.WatchCommandClient
import io.github.jonassjoh.kronaby.core.connection.WatchQueryClient
import io.github.jonassjoh.kronaby.core.protocol.WatchCommand
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

data class ActivityState(
    val generation: Int = 0,
    val goal: Int? = null,
    val observations: List<StepSnapshot> = emptyList(),
    val canRead: Boolean = false,
    val canSetGoal: Boolean = false,
    val busy: Boolean = false,
    val automaticCollection: Boolean = false,
    val managed: Boolean = false,
    val message: Int? = null,
)

/**
 * Optional read-only collection; goals are written only through explicit Save. Never clears watch steps.
 * When not managed, neither the goal is written nor steps are collected automatically.
 */
class ActivityController(
    private val scope: CoroutineScope,
    private val eligible: () -> Boolean,
    private val now: () -> ZonedDateTime = ZonedDateTime::now,
    private val failed: (WatchCommandClient) -> Unit,
) {
    private val mutableState = MutableStateFlow(ActivityState())
    val state = mutableState.asStateFlow()
    val working get() = state.value.busy
    private var watch: WatchQueryClient? = null
    private var preferences: ActivityPreferences? = null
    private var watchKey: String? = null
    private var ready = false
    private var operation = 0
    private var job: Job? = null
    private var collectionJob: Job? = null
    private var automaticRead = false

    fun load(store: ModulePreferences?, deviceKey: String?) {
        if (watchKey == deviceKey && (preferences == null) == (store == null)) return
        disconnected()
        watch = null
        watchKey = deviceKey
        preferences = store?.let(::ActivityPreferences)
        mutableState.value = ActivityState(
            generation = state.value.generation + 1,
            goal = preferences?.goal(),
            observations = preferences?.observations().orEmpty(),
            automaticCollection = preferences?.automaticCollection() == true,
            managed = preferences?.managed() == true,
        )
    }

    fun bind(target: WatchQueryClient) {
        disconnected()
        watch = target
    }

    fun ready() {
        val target = watch ?: return
        ready = true
        mutableState.value = state.value.copy(
            canRead = supports(target, WatchCommand.STEPS_DAY),
            canSetGoal = supports(target, WatchCommand.STEPS_TARGET),
        )
        startCollection()
    }

    fun disconnected() {
        operation++
        ready = false
        collectionJob?.cancel()
        job?.cancel()
        automaticRead = false
        mutableState.value = state.value.copy(busy = false, canRead = false, canSetGoal = false)
    }

    fun clearMessage() {
        mutableState.value = state.value.copy(message = null)
    }

    fun setAutomaticCollection(enabled: Boolean): Boolean {
        val store = preferences ?: return false
        try {
            store.saveAutomaticCollection(enabled)
        } catch (_: Exception) {
            mutableState.value = state.value.copy(message = R.string.activity_storage_failed)
            return false
        }
        mutableState.value = state.value.copy(automaticCollection = enabled)
        if (!enabled) stopAutomaticRead()
        startCollection()
        return true
    }

    fun setManaged(managed: Boolean): Boolean {
        val store = preferences ?: return false
        if (managed == state.value.managed) return true
        try {
            store.saveManaged(managed)
        } catch (_: Exception) {
            mutableState.value = state.value.copy(message = R.string.activity_storage_failed)
            return false
        }
        mutableState.value = state.value.copy(managed = managed)
        if (!managed) stopAutomaticRead()
        startCollection()
        return true
    }

    private fun stopAutomaticRead() {
        collectionJob?.cancel()
        if (automaticRead) {
            operation++
            job?.cancel()
            automaticRead = false
            mutableState.value = state.value.copy(busy = false)
        }
    }

    private fun startCollection() {
        collectionJob?.cancel()
        if (!ready || !state.value.managed || !state.value.automaticCollection || !state.value.canRead) return
        collectionJob = scope.launch {
            delay(INITIAL_COLLECTION_DELAY_MILLIS)
            while (isActive) {
                if (refresh(automatic = true)) {
                    job?.join()
                    delay(COLLECTION_INTERVAL_MILLIS)
                } else {
                    delay(BUSY_CHECK_INTERVAL_MILLIS)
                }
            }
        }
    }

    fun refresh(): Boolean = refresh(automatic = false)

    fun importHistory(): Boolean = launch(WatchCommand.STEPS_DAY) { target, store, current ->
        val started = now()
        val snapshots = mutableListOf<StepSnapshot>()
        for (offset in 0..StepsProtocol.HISTORY_DAYS) {
            val steps = target.query(WatchCommand.STEPS_DAY, { StepsProtocol.day(it, offset) }, StepsProtocol::decode)
            if (!current()) return@launch
            val finished = now()
            val date = started.toLocalDate().minusDays(offset.toLong())
            if (started.toLocalDate() != finished.toLocalDate() || started.zone != finished.zone ||
                steps.dayOfMonth != date.dayOfMonth
            ) {
                mutableState.value = state.value.copy(message = R.string.activity_date_mismatch)
                return@launch
            }
            snapshots += StepSnapshot(date, steps.count, finished.toInstant(), started.zone.id)
        }
        try {
            val observations = store.saveObservations(snapshots)
            if (current()) {
                mutableState.value = state.value.copy(
                    observations = observations,
                    message = R.string.activity_history_imported,
                )
            }
        } catch (_: Exception) {
            mutableState.value = state.value.copy(message = R.string.activity_storage_failed)
        }
    }

    private fun refresh(automatic: Boolean): Boolean = launch(
        WatchCommand.STEPS_DAY,
        automatic = automatic,
    ) { target, store, current ->
        val started = now()
        val steps = target.query(WatchCommand.STEPS_DAY, StepsProtocol::today, StepsProtocol::decode)
        if (!current()) return@launch
        val finished = now()
        if (started.toLocalDate() != finished.toLocalDate() || started.zone != finished.zone ||
            steps.dayOfMonth != finished.dayOfMonth
        ) {
            if (!automatic) mutableState.value = state.value.copy(message = R.string.activity_date_mismatch)
            return@launch
        }
        val snapshot = StepSnapshot(finished.toLocalDate(), steps.count, finished.toInstant(), finished.zone.id)
        val observations = try {
            store.saveObservation(snapshot)
        } catch (_: Exception) {
            if (!automatic) mutableState.value = state.value.copy(message = R.string.activity_storage_failed)
            return@launch
        }
        if (current()) mutableState.value = state.value.copy(observations = observations)
    }

    fun saveGoal(goal: Int): Boolean {
        if (!state.value.managed) return false
        if (!StepGoal.valid(goal)) {
            mutableState.value = state.value.copy(message = R.string.activity_invalid_goal)
            return false
        }
        return launch(WatchCommand.STEPS_TARGET) { target, store, current ->
            target.send(WatchCommand.STEPS_TARGET) { StepsProtocol.target(it, goal) }
            if (!current()) return@launch
            try {
                store.saveGoal(goal)
                mutableState.value = state.value.copy(goal = goal, message = R.string.schedule_sent)
            } catch (_: Exception) {
                mutableState.value = state.value.copy(message = R.string.activity_storage_failed)
            }
        }
    }

    private fun launch(
        command: WatchCommand,
        automatic: Boolean = false,
        action: suspend (WatchQueryClient, ActivityPreferences, () -> Boolean) -> Unit,
    ): Boolean {
        val target = watch ?: return false
        val store = preferences ?: return false
        if (!ready || working || !eligible() || !supports(target, command)) return false
        val token = ++operation
        fun current() = token == operation && watch === target && preferences === store && ready
        automaticRead = automatic
        mutableState.value = state.value.copy(busy = true, message = if (automatic) state.value.message else null)
        job = scope.launch {
            try {
                if (current() && eligible()) action(target, store, ::current)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: InvalidStepsResponse) {
                if (current() && !automatic) {
                    mutableState.value = state.value.copy(message = R.string.activity_invalid_response)
                }
            } catch (_: Exception) {
                if (current()) {
                    if (!automatic) mutableState.value = state.value.copy(message = R.string.activity_transfer_failed)
                    collectionJob?.cancel()
                    failed(target)
                }
            } finally {
                if (token == operation) {
                    automaticRead = false
                    mutableState.value = state.value.copy(busy = false)
                }
            }
        }
        return true
    }

    private fun supports(target: WatchCommandClient, command: WatchCommand): Boolean =
        target.hasCommand(command) && !target.hasCommand(WatchCommand.SHOW_VIEW)

    companion object {
        internal const val INITIAL_COLLECTION_DELAY_MILLIS = 5_000L
        internal const val COLLECTION_INTERVAL_MILLIS = 30 * 60_000L
        internal const val BUSY_CHECK_INTERVAL_MILLIS = 60_000L
    }
}

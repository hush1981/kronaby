package io.github.jonassjoh.kronaby.android.modules.transit

import android.content.Context
import android.os.SystemClock
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.dial.DialController
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.modules.feedback.sendWatchFeedback
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ModuleTask
import io.github.jonassjoh.kronaby.core.actions.NextDepartureFeature
import io.github.jonassjoh.kronaby.core.actions.TemporaryDialDuration
import io.github.jonassjoh.kronaby.core.actions.TransitMode
import io.github.jonassjoh.kronaby.core.actions.TransitService
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.actions.departureHands
import io.github.jonassjoh.kronaby.core.actions.displayDepartures
import io.github.jonassjoh.kronaby.core.actions.upcomingDepartures
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.dial.rotatingHands
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class NextDepartureModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    private val dials: DialController,
    private val service: TransitService = SlTransitService(context),
    override val action: WatchAction = WatchAction.NEXT_DEPARTURE,
) : WatchModule {
    override val title = R.string.action_next_departure
    override val description = R.string.transit_description
    private var trigger: NextDepartureFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var target: WatchSession? = null
    private var settings by mutableStateOf(TransitSettings())
    private var result by mutableStateOf("")
    private val mode = ModuleTask(environment.scope) {
        environment.changed()
        if (result.isNotEmpty()) environment.report(result)
    }
    private val engaged get() = mode.active
    override val active get() = engaged
    override val working get() = mode.active

    override fun load(store: WatchActionStore?) {
        settings = TransitSettings.load(store)
        result = ""
    }
    override fun bind(session: WatchSession) {
        target = session
        trigger = NextDepartureFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (!engaged && trigger?.requested(event, assignment) == true) request()
    }

    private fun request() {
        if (engaged || environment.busy() || environment.disconnecting()) return
        val session = target ?: return
        val route = settings.route()
        if (route == null || !dials.state.value.configuration.active || !dials.state.value.canSetWeather ||
            trigger?.availability()?.available != true
        ) {
            environment.report(context.getString(R.string.transit_prerequisite))
            return
        }
        val displaySeconds = settings.displaySeconds
        environment.execute(action) {
            result = ""
            mode.start {
                val startedAt = SystemClock.elapsedRealtime()
                val startedUptime = SystemClock.uptimeMillis()
                fun timing(stage: String) {
                    environment.log(
                        "Next departure timing: module=${action.name}, displaySeconds=$displaySeconds, " +
                            "elapsedMs=${SystemClock.elapsedRealtime() - startedAt}, " +
                            "awakeMs=${SystemClock.uptimeMillis() - startedUptime}, " +
                            "foreground=${environment.foreground()}, $stage",
                    )
                }
                timing("request started")
                try {
                    val count = if (settings.multipleDials) dials.state.value.capabilities.faceCount else 1
                    displayDepartures(
                        seconds = displaySeconds,
                        fetch = { service.departures(route, Instant.now().epochSecond) },
                        loading = { frame ->
                            if (eligible(session)) {
                                dials.showTemporaryHands(rotatingHands(frame, count), action)
                            }
                        },
                        show = { fetched ->
                            val departures = upcomingDepartures(fetched, Instant.now().epochSecond).take(count)
                            if (departures.isEmpty()) {
                                result = context.getString(R.string.transit_no_departure)
                                vibrate(session, settings.errorVibrations)
                                false
                            } else if (!eligible(session)) {
                                false
                            } else {
                                result = departures.joinToString("\n") { departure ->
                                    val time = Instant.ofEpochSecond(departure.epochSeconds).atZone(STOCKHOLM)
                                    context.getString(
                                        R.string.transit_result,
                                        time.format(DateTimeFormatter.ofPattern("HH:mm")),
                                        departure.line,
                                        departure.boardingStop,
                                        context.getString(
                                            if (departure.realtime) {
                                                R.string.transit_realtime
                                            } else {
                                                R.string.transit_scheduled
                                            },
                                        ),
                                    )
                                }
                                val hands = departures.map { departure ->
                                    val time = Instant.ofEpochSecond(departure.epochSeconds).atZone(STOCKHOLM)
                                    departureHands(time.hour, time.minute)
                                }
                                timing("result write requested")
                                val displayed = dials.showTemporaryHands(hands, action)
                                timing("result write finished; displayed=$displayed")
                                if (displayed) {
                                    val awake = dials.keepTemporaryDisplayAwake(action, displaySeconds)
                                    timing("display CPU lease acquired=$awake")
                                }
                                if (displayed && settings.warnDelay && departures.any { it.delaySeconds >= 60 }) {
                                    vibrate(session, 1)
                                }
                                if (displayed) timing("countdown started")
                                displayed
                            }
                        },
                        restore = {
                            timing("restoration requested")
                            if (target === session) {
                                val restored = dials.restore(action, cleanup = true)
                                timing("restoration finished; restored=$restored")
                            } else {
                                timing("restoration skipped; session changed")
                            }
                        },
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    result = context.getString(R.string.transit_request_failed)
                    vibrate(session, settings.errorVibrations)
                }
            }
        }
    }

    private fun eligible(session: WatchSession): Boolean {
        if (target !== session || !engaged || environment.busy() || environment.disconnecting()) return false
        var allowed = false
        environment.execute(action) { allowed = true }
        return allowed
    }

    private suspend fun vibrate(session: WatchSession, count: Int) {
        sendWatchFeedback(session, count, { eligible(session) }, environment.failConnection)
    }

    override fun deactivate() {
        mode.cancel()
    }
    override suspend fun cleanup() {
        mode.cleanup()
    }
    override fun onDisconnected() {
        mode.cancel()
    }

    @Composable
    override fun Recovery() {
        if (engaged) CompanionRow(stringResource(R.string.transit_stop), onClick = ::deactivate)
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var originId by rememberSaveable { mutableStateOf(settings.originId) }
        var originName by rememberSaveable { mutableStateOf(settings.originName) }
        var destinationId by rememberSaveable { mutableStateOf(settings.destinationId) }
        var destinationName by rememberSaveable { mutableStateOf(settings.destinationName) }
        var modesText by rememberSaveable { mutableStateOf(settings.modes.joinToString(",") { it.name }) }
        var multiple by rememberSaveable { mutableStateOf(settings.multipleDials) }
        var warnDelay by rememberSaveable { mutableStateOf(settings.warnDelay) }
        var errorVibrations by rememberSaveable { mutableStateOf(settings.errorVibrations) }
        var displaySeconds by rememberSaveable { mutableStateOf(settings.displaySeconds) }
        val modes = TransitMode.entries.filter { it.name in modesText.split(',') }.toSet()
        val draft = TransitSettings(
            originId,
            originName,
            destinationId,
            destinationName,
            modes,
            multiple,
            warnDelay,
            errorVibrations,
            displaySeconds,
        )
        return object : ModuleEditor {
            override val dirty = draft != settings
            override val valid = draft.route() != null && displaySeconds in TemporaryDialDuration.range
            override val validationError = R.string.transit_choose_route
            override val configuration = draft.configuration()
            override fun saved() {
                settings = draft
                result = ""
            }

            @Composable
            override fun Settings(editable: Boolean) {
                NumberStepper(
                    stringResource(R.string.dial_duration),
                    displaySeconds,
                    TemporaryDialDuration.range,
                    editable,
                ) { displaySeconds = it }
                StopSetting(
                    stringResource(R.string.transit_from),
                    originId,
                    originName,
                    emptyList(),
                    editable,
                    search = service::searchStops,
                ) {
                    originId = it.id
                    originName = it.displayName
                }
                StopSetting(
                    stringResource(R.string.transit_to),
                    destinationId,
                    destinationName,
                    emptyList(),
                    editable,
                    search = service::searchStops,
                ) {
                    destinationId = it.id
                    destinationName = it.displayName
                }
                CompanionSwitchRow(
                    stringResource(R.string.transit_multiple_dials),
                    stringResource(R.string.transit_multiple_dials_description),
                    multiple,
                    editable,
                ) { multiple = it }
                CompanionSwitchRow(
                    stringResource(R.string.transit_warn_delay),
                    stringResource(R.string.transit_warn_delay_description),
                    warnDelay,
                    editable,
                ) { warnDelay = it }
                NumberStepper(stringResource(R.string.transit_error_vibrations), errorVibrations, 0..5, editable) {
                    errorVibrations = it
                }
                TransitMode.entries.forEach { mode ->
                    CompanionSwitchRow(stringResource(modeLabel(mode)), "", mode in modes, editable) { enabled ->
                        val selected = if (enabled) modes + mode else modes - mode
                        modesText = selected.joinToString(",") { it.name }
                    }
                }
                CompanionRow(
                    stringResource(R.string.transit_check),
                    enabled = editable && !engaged && !dirty && valid,
                    onClick = ::request,
                )
                if (result.isNotEmpty()) Text(result)
            }

            @Composable
            override fun Guide() {
                Text(stringResource(R.string.transit_guide))
                Text(stringResource(R.string.transit_loading_guide))
                Text(stringResource(R.string.transit_attribution))
            }
        }
    }

    private companion object {
        val STOCKHOLM: ZoneId = ZoneId.of("Europe/Stockholm")
    }
}

private fun modeLabel(mode: TransitMode): Int = when (mode) {
    TransitMode.TRAIN -> R.string.transit_train
    TransitMode.METRO -> R.string.transit_metro
    TransitMode.TRAM -> R.string.transit_tram
    TransitMode.BUS -> R.string.transit_bus
    TransitMode.FERRY -> R.string.transit_ferry
    TransitMode.ON_DEMAND -> R.string.transit_on_demand
    TransitMode.NATIONAL_TRAIN -> R.string.transit_national_train
    TransitMode.ACCESSIBLE_BUS -> R.string.transit_accessible_bus
}

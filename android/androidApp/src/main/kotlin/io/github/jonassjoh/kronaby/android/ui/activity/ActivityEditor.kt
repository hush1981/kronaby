package io.github.jonassjoh.kronaby.android.ui.activity

import android.widget.Toast
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.activity.ActivityController
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageEditor
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.core.activity.StepGoal
import io.github.jonassjoh.kronaby.core.connection.SessionState
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun rememberActivityEditor(controller: ActivityController, host: LabState): PageEditor {
    val state by controller.state.collectAsStateWithLifecycle()
    var goal by rememberSaveable(state.generation) { mutableStateOf(state.goal ?: StepGoal.DEFAULT) }
    var edited by rememberSaveable(state.generation) { mutableStateOf(false) }
    val available = host.hasSelectedWatch && host.connection == SessionState.READY &&
        !host.busy && host.activeAction == null && !state.busy
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            controller.clearMessage()
        }
    }
    return object : PageEditor {
        override val dirty = goal != state.goal && (edited || state.goal != null)
        override val canSend = available && state.canSetGoal
        override fun save(): Boolean = controller.saveGoal(goal)

        @Composable
        override fun Content() {
            PageTitle(stringResource(R.string.menu_activity))
            when {
                !host.hasSelectedWatch -> Text(stringResource(R.string.select_watch_to_assign))
                host.connection != SessionState.READY -> Text(stringResource(R.string.schedule_connect))
                !state.canRead -> Text(stringResource(R.string.activity_unsupported))
            }
            CompanionSwitchRow(
                stringResource(R.string.activity_automatic),
                stringResource(R.string.activity_automatic_description),
                state.automaticCollection,
                enabled = host.hasSelectedWatch,
                onChange = { controller.setAutomaticCollection(it) },
            )
            CompanionSection(stringResource(R.string.activity_manual)) {
                CompanionRow(
                    stringResource(R.string.activity_refresh),
                    enabled = available && state.canRead,
                    onClick = { controller.refresh() },
                )
                CompanionRow(
                    stringResource(R.string.activity_import_history),
                    enabled = available && state.canRead,
                    onClick = { controller.importHistory() },
                )
            }
            if (state.busy) LinearProgressIndicator()
            val latest = state.observations.maxByOrNull { it.date }
            if (latest == null) {
                Text(stringResource(R.string.activity_no_readings))
            } else {
                CompanionSection(stringResource(R.string.activity_latest)) {
                    Text(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(latest.date))
                    Text(stringResource(R.string.activity_steps, latest.count))
                    Text(
                        stringResource(
                            R.string.activity_observed_at,
                            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                                .withLocale(locale).format(latest.observedAt.atZone(ZoneId.systemDefault())),
                        ),
                    )
                    state.goal?.let { savedGoal ->
                        Text(stringResource(R.string.activity_progress, latest.count, savedGoal))
                        LinearProgressIndicator(progress = { (latest.count.toFloat() / savedGoal).coerceIn(0f, 1f) })
                    }
                }
            }
            CompanionSection(stringResource(R.string.activity_goal)) {
                NumberStepper(
                    label = stringResource(R.string.activity_goal),
                    value = goal,
                    range = StepGoal.RANGE,
                    step = StepGoal.INTERVAL,
                    enabled = host.hasSelectedWatch && !state.busy,
                ) {
                    goal = it
                    edited = true
                }
                // An untouched default is not a saved goal; explicitly accept it using this action.
                if (!dirty) {
                    val label = if (state.goal == null) R.string.activity_send_goal else R.string.activity_resend_goal
                    CompanionRow(
                        stringResource(label),
                        enabled = canSend,
                        onClick = { save() },
                    )
                }
                if (host.connection == SessionState.READY && !state.canSetGoal) {
                    Text(stringResource(R.string.activity_goal_unsupported))
                }
            }
            if (state.observations.size > 1) {
                CompanionSection(stringResource(R.string.activity_history)) {
                    state.observations.filterNot { it == latest }.forEach { reading ->
                        CompanionRow(
                            DateTimeFormatter.ofLocalizedDate(
                                FormatStyle.MEDIUM,
                            ).withLocale(locale).format(reading.date),
                            subtitle = stringResource(R.string.activity_steps, reading.count),
                        )
                    }
                }
            }
        }
    }
}

package io.github.jonassjoh.kronaby.android.modules.habit

import android.content.Context
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.modules.ModuleEditor
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.HabitDay
import io.github.jonassjoh.kronaby.core.actions.HabitLog
import io.github.jonassjoh.kronaby.core.actions.PhoneActionFeature
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.actions.WatchFeature
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class HabitTrackerModule(
    private val context: Context,
    private val environment: ModuleEnvironment,
    override val action: WatchAction = WatchAction.HABIT_TRACKER,
) : WatchModule {
    override val title = R.string.habit_title
    override val description = R.string.habit_description
    private var trigger: PhoneActionFeature? = null
    override val feature: WatchFeature? get() = trigger
    private var preferences: HabitPreferences? = null
    private var name by mutableStateOf("")
    private var goal by mutableStateOf(HabitLog.DEFAULT_GOAL)
    private var history by mutableStateOf<List<HabitDay>>(emptyList())

    override fun load(store: WatchActionStore?) {
        preferences = store?.let(::HabitPreferences)
        name = preferences?.name().orEmpty()
        goal = preferences?.goal() ?: HabitLog.DEFAULT_GOAL
        history = preferences?.history().orEmpty()
    }

    override fun bind(session: WatchSession) {
        trigger = PhoneActionFeature(session, action)
    }

    override fun onEvent(event: WatchButtonEvent, assignment: ActionAssignment?) {
        if (trigger?.requested(event, assignment) != true || environment.busy() || environment.disconnecting()) return
        environment.execute(action, ::record)
    }

    private fun record() {
        val preferences = preferences ?: return
        try {
            history = preferences.record(LocalDate.now().toEpochDay())
        } catch (_: Exception) {
            environment.report(context.getString(R.string.habit_save_failed))
        }
    }

    @Composable
    override fun rememberEditor(): ModuleEditor {
        var draftName by rememberSaveable { mutableStateOf(name) }
        var draftGoal by rememberSaveable { mutableStateOf(goal) }
        return object : ModuleEditor {
            override val valid = draftName.length <= 60 && draftGoal in HabitLog.GOALS
            override val dirty = draftName != name || draftGoal != goal
            override val configuration = ModuleConfiguration {
                it.string(HabitPreferences.NAME, draftName.trim())
                it.integer(HabitPreferences.GOAL, draftGoal)
            }
            override fun saved() {
                name = draftName.trim()
                draftName = name
                goal = draftGoal
            }

            @Composable
            override fun Settings(editable: Boolean) {
                OutlinedTextField(
                    draftName,
                    { draftName = it },
                    label = { Text(stringResource(R.string.habit_name)) },
                    singleLine = true,
                    enabled = editable,
                )
                NumberStepper(stringResource(R.string.habit_goal), draftGoal, HabitLog.GOALS, enabled = editable) {
                    draftGoal = it
                }
            }

            @Composable
            override fun Guide() {
                var today by remember { mutableStateOf(LocalDate.now()) }
                LaunchedEffect(history) {
                    while (true) {
                        today = LocalDate.now()
                        delay(30_000)
                    }
                }
                val count = history.singleOrNull { it.epochDay == today.toEpochDay() }?.count ?: 0
                Text(
                    stringResource(
                        R.string.habit_progress,
                        name.ifBlank {
                            stringResource(R.string.habit_title)
                        },
                        count,
                        goal,
                    ),
                )
                CompanionRow(stringResource(R.string.habit_record), onClick = {
                    if (!environment.busy() && !environment.disconnecting()) environment.execute(action, ::record)
                })
                history.forEach { day ->
                    CompanionRow(
                        LocalDate.ofEpochDay(
                            day.epochDay,
                        ).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                        subtitle = stringResource(R.string.habit_count, day.count),
                    )
                }
            }
        }
    }
}

package io.github.jonassjoh.kronaby.android.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.ui.actions.ModuleDraft
import io.github.jonassjoh.kronaby.android.ui.actions.ModuleDraftSaver
import io.github.jonassjoh.kronaby.android.ui.actions.ModuleScreen
import io.github.jonassjoh.kronaby.android.ui.actions.PushersScreen
import io.github.jonassjoh.kronaby.android.ui.activity.HealthStepsScreen
import io.github.jonassjoh.kronaby.android.ui.activity.rememberActivityEditor
import io.github.jonassjoh.kronaby.android.ui.calibration.CalibrationScreen
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionPage
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionTheme
import io.github.jonassjoh.kronaby.android.ui.diagnostics.ButtonTestScreen
import io.github.jonassjoh.kronaby.android.ui.diagnostics.DiagnosticsScreen
import io.github.jonassjoh.kronaby.android.ui.diagnostics.WatchConnectionScreen
import io.github.jonassjoh.kronaby.android.ui.dial.rememberWatchFaceEditor
import io.github.jonassjoh.kronaby.android.ui.notifications.NotificationsScreen
import io.github.jonassjoh.kronaby.android.ui.schedules.rememberAlarmEditor
import io.github.jonassjoh.kronaby.android.ui.schedules.rememberMovingEditor
import io.github.jonassjoh.kronaby.android.ui.schedules.rememberWatchQuietEditor
import io.github.jonassjoh.kronaby.android.ui.settings.HelpScreen
import io.github.jonassjoh.kronaby.android.ui.settings.LicencesScreen
import io.github.jonassjoh.kronaby.android.ui.settings.LostWatchScreen
import io.github.jonassjoh.kronaby.android.ui.settings.NoticeDocument
import io.github.jonassjoh.kronaby.android.ui.settings.NoticeScreen
import io.github.jonassjoh.kronaby.android.ui.settings.PrivacyScreen
import io.github.jonassjoh.kronaby.android.ui.settings.SavedWatchesScreen
import io.github.jonassjoh.kronaby.android.ui.settings.SettingsScreen
import io.github.jonassjoh.kronaby.android.ui.shell.CompanionShell
import io.github.jonassjoh.kronaby.android.ui.shell.MainMenu
import io.github.jonassjoh.kronaby.android.ui.shell.PageSaveAction
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture

private enum class Destination {
    MENU,
    WATCH_FACE,
    PUSHERS,
    MODULE,
    MODE,
    NOTIFICATIONS,
    SETTINGS,
    DIAGNOSTICS,
    DIAGNOSTIC_DETAILS,
    BUTTON_TEST,
    ALARMS,
    GET_MOVING,
    ACTIVITY,
    CALIBRATION,
    WATCH_QUIET_HOURS,
    HELP,
    PRIVACY,
    LICENCES,
    NOTICE,
    SAVED_WATCHES,
    LOST_WATCH,
    HEALTH_STEPS,
}

@Composable
fun KronabyScreen(
    model: WatchRuntime,
    onBackgroundChange: (Boolean) -> Unit,
    onReconnect: () -> Unit,
    onScan: () -> Unit,
    onKnownDevices: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(Destination.MENU) }
    var helpOrigin by rememberSaveable { mutableStateOf(Destination.MENU) }
    var diagnosticsOrigin by rememberSaveable { mutableStateOf(Destination.SETTINGS) }
    var privacyOrigin by rememberSaveable { mutableStateOf(Destination.SETTINGS) }
    var notice by rememberSaveable { mutableStateOf(NoticeDocument.ANDROIDX) }
    var selectedActionName by rememberSaveable { mutableStateOf(model.modules.first().action.name) }
    val requestedAction = runCatching {
        WatchAction.valueOf(selectedActionName)
    }.getOrDefault(model.modules.first().action)
    val context = LocalContext.current
    var originalButton by rememberSaveable { mutableStateOf<WatchButton?>(null) }
    var originalGesture by rememberSaveable { mutableStateOf<WatchGesture?>(null) }
    var draft by rememberSaveable(stateSaver = ModuleDraftSaver) {
        mutableStateOf(ModuleDraft(null, WatchGesture.PRESS))
    }
    var editorGeneration by rememberSaveable { mutableStateOf(0) }
    val module = model.modules.singleOrNull { it.action == requestedAction } ?: model.modules.first()
    val selectedAction = module.action
    val editor = key(module, editorGeneration, model.moduleDataGeneration) { module.rememberEditor() }
    val state by model.state.collectAsStateWithLifecycle()
    val faceEditor = if (destination ==
        Destination.WATCH_FACE
    ) {
        rememberWatchFaceEditor(model.watchFace, state)
    } else {
        null
    }
    val faceState by model.watchFace.state.collectAsStateWithLifecycle()
    val pageEditor = when (destination) {
        Destination.ALARMS -> rememberAlarmEditor(model.schedules, state)
        Destination.GET_MOVING -> rememberMovingEditor(model.schedules, state)
        Destination.ACTIVITY -> rememberActivityEditor(model.activity, state)
        Destination.WATCH_QUIET_HOURS -> rememberWatchQuietEditor(model.schedules, state)
        else -> null
    }
    val previous = originalGesture?.let { gesture -> originalButton?.let { ActionTrigger(it, gesture) } }
    val moduleEnabled = state.moduleEnablement.isEnabled(selectedAction)
    val dirty = draft.isDirty(previous, moduleEnabled) || editor.dirty

    fun back() {
        destination = when (destination) {
            Destination.HELP -> helpOrigin
            Destination.DIAGNOSTIC_DETAILS -> diagnosticsOrigin
            Destination.PRIVACY -> privacyOrigin
            Destination.LICENCES -> Destination.SETTINGS
            Destination.NOTICE -> Destination.LICENCES
            Destination.MODE -> Destination.MODULE
            Destination.MODULE -> Destination.PUSHERS
            Destination.DIAGNOSTICS, Destination.BUTTON_TEST, Destination.GET_MOVING,
            Destination.CALIBRATION,
            Destination.WATCH_QUIET_HOURS,
            Destination.SAVED_WATCHES,
            Destination.LOST_WATCH,
            Destination.HEALTH_STEPS,
            -> Destination.SETTINGS
            else -> Destination.MENU
        }
    }
    fun openModule(action: WatchAction, button: WatchButton?, gesture: WatchGesture? = null) {
        selectedActionName = action.name
        originalButton = button
        originalGesture = gesture
        val used = state.assignments.filter { it.trigger.button == button }.map { it.trigger.gesture }.toSet()
        val initialGesture = gesture ?: WatchGesture.entries.firstOrNull {
            it != WatchGesture.LONG_PRESS_RELEASE && it !in used
        } ?: WatchGesture.PRESS
        draft = ModuleDraft(button, initialGesture, state.moduleEnablement.isEnabled(action))
        editorGeneration++
        destination = Destination.MODULE
    }
    BackHandler(enabled = destination != Destination.MENU, onBack = ::back)
    CompanionTheme {
        val saveAction = if (destination == Destination.MODULE && dirty) {
            PageSaveAction(
                enabled =
                state.hasSelectedWatch &&
                    (state.activeAction == null || (selectedAction == state.activeAction && !draft.enabled)) &&
                    !state.busy,
                onSave = save@{
                    val error = when {
                        draft.conflicts(state.assignments, previous) -> R.string.assignment_conflict
                        !editor.canSave && (draft.enabled || editor.dirty) -> editor.validationError
                        else -> null
                    }
                    if (error != null) {
                        Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
                        return@save
                    }
                    val saved = model.saveModuleConfiguration(
                        selectedAction,
                        draft.trigger,
                        previous,
                        draft.enabled,
                        if (editor.dirty) editor.configuration else ModuleConfiguration {},
                    )
                    if (saved) {
                        if (editor.dirty) editor.saved()
                        originalButton = draft.button
                        originalGesture = draft.trigger?.gesture
                    }
                },
            )
        } else if (faceEditor?.dirty == true) {
            PageSaveAction(
                enabled = state.hasSelectedWatch && state.activeAction == null && !state.busy && !faceState.busy,
                onSave = { faceEditor.save() },
            )
        } else if (pageEditor?.dirty == true) {
            PageSaveAction(enabled = pageEditor.canSend, onSave = { pageEditor.save() })
        } else {
            null
        }
        CompanionShell(saveAction = saveAction) { header ->
            when (destination) {
                Destination.MENU -> MainMenu(
                    header = header,
                    onPushers = { destination = Destination.PUSHERS },
                    onNotifications = { destination = Destination.NOTIFICATIONS },
                    onSettings = { destination = Destination.SETTINGS },
                    onWatchFace = { destination = Destination.WATCH_FACE },
                    onAlarms = { destination = Destination.ALARMS },
                    onActivity = { destination = Destination.ACTIVITY },
                    onHelp = {
                        helpOrigin = Destination.MENU
                        destination = Destination.HELP
                    },
                )
                Destination.NOTIFICATIONS -> NotificationsScreen(model.notifications, header)
                else -> key(destination) {
                    CompanionPage(header) {
                        when (destination) {
                            Destination.HELP -> HelpScreen(
                                state,
                                onDiagnostics = { destination = Destination.DIAGNOSTICS },
                                onPushers = { destination = Destination.PUSHERS },
                                onWatchFace = { destination = Destination.WATCH_FACE },
                                onNotifications = { destination = Destination.NOTIFICATIONS },
                                onButtonTest = { destination = Destination.BUTTON_TEST },
                                onPrivacy = {
                                    privacyOrigin = Destination.HELP
                                    destination = Destination.PRIVACY
                                },
                            )
                            Destination.PRIVACY -> PrivacyScreen()
                            Destination.LICENCES -> LicencesScreen {
                                notice = it
                                destination = Destination.NOTICE
                            }
                            Destination.NOTICE -> NoticeScreen(notice)
                            Destination.LOST_WATCH -> LostWatchScreen(model.lostWatch)
                            Destination.HEALTH_STEPS -> HealthStepsScreen(model) {
                                privacyOrigin = Destination.HEALTH_STEPS
                                destination = Destination.PRIVACY
                            }
                            Destination.SAVED_WATCHES -> SavedWatchesScreen(
                                model,
                                state,
                                onReconnect,
                                onAdd = { destination = Destination.DIAGNOSTICS },
                            )
                            Destination.WATCH_FACE -> faceEditor?.Content()
                            Destination.CALIBRATION -> CalibrationScreen(model.calibration)
                            Destination.ALARMS, Destination.GET_MOVING, Destination.ACTIVITY,
                            Destination.WATCH_QUIET_HOURS,
                            -> pageEditor?.Content()
                            Destination.PUSHERS -> PushersScreen(
                                state,
                                model.modules,
                                onAssignment = { button, gesture ->
                                    state.assignments.firstOrNull {
                                        it.trigger == ActionTrigger(button, gesture)
                                    }?.let { openModule(it.action, button, gesture) }
                                },
                                onModule = { action ->
                                    val assignment = state.assignments.firstOrNull {
                                        it.action == action
                                    }
                                    openModule(action, assignment?.trigger?.button, assignment?.trigger?.gesture)
                                },
                            )
                            Destination.MODULE -> ModuleScreen(
                                module,
                                editor,
                                draft,
                                previous,
                                state,
                                onChange = { draft = it },
                                onOpenMode = { destination = Destination.MODE },
                                needsSave = dirty,
                                onDuplicate = {
                                    model.duplicateModule(selectedAction)?.let { openModule(it, null) }
                                },
                                onRemove = {
                                    if (model.removeModule(selectedAction)) {
                                        selectedActionName = selectedAction.base.name
                                        editorGeneration++
                                        destination = Destination.PUSHERS
                                    }
                                },
                            )
                            Destination.MODE -> module.Mode()
                            Destination.BUTTON_TEST -> ButtonTestScreen(model, state)
                            Destination.DIAGNOSTICS -> WatchConnectionScreen(
                                model,
                                state,
                                onScan,
                                onKnownDevices,
                                onDiagnostics = {
                                    diagnosticsOrigin = Destination.DIAGNOSTICS
                                    destination = Destination.DIAGNOSTIC_DETAILS
                                },
                            )
                            Destination.DIAGNOSTIC_DETAILS -> DiagnosticsScreen(model, state, onShare, onSave)
                            Destination.SETTINGS -> SettingsScreen(
                                model,
                                state,
                                onBackgroundChange,
                                onReconnect,
                                onDiagnostics = { destination = Destination.DIAGNOSTICS },
                                onButtonTest = { destination = Destination.BUTTON_TEST },
                                onDiagnosticDetails = {
                                    diagnosticsOrigin = Destination.SETTINGS
                                    destination = Destination.DIAGNOSTIC_DETAILS
                                },
                                onGetMoving = { destination = Destination.GET_MOVING },
                                onCalibration = { destination = Destination.CALIBRATION },
                                onWatchQuietHours = { destination = Destination.WATCH_QUIET_HOURS },
                                onHelp = {
                                    helpOrigin = Destination.SETTINGS
                                    destination = Destination.HELP
                                },
                                onPrivacy = {
                                    privacyOrigin = Destination.SETTINGS
                                    destination = Destination.PRIVACY
                                },
                                onLicences = { destination = Destination.LICENCES },
                                onSavedWatches = { destination = Destination.SAVED_WATCHES },
                                onLostWatch = { destination = Destination.LOST_WATCH },
                                onHealth = { destination = Destination.HEALTH_STEPS },
                            )
                            else -> Unit
                        }
                        if (destination != Destination.DIAGNOSTICS) {
                            state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
}

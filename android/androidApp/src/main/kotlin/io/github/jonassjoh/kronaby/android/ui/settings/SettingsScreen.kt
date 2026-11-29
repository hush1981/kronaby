package io.github.jonassjoh.kronaby.android.ui.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.BuildConfig
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.alerts.ChimeAlarm
import io.github.jonassjoh.kronaby.android.alerts.PhoneAlerts
import io.github.jonassjoh.kronaby.android.app.KronabyApplication
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.automation.AutomationPreferences
import io.github.jonassjoh.kronaby.android.persistence.SettingsBackup
import io.github.jonassjoh.kronaby.android.presentation.PresentationRemote
import io.github.jonassjoh.kronaby.android.ui.designsystem.AppDesign
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.DesignPreference
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.watch.connectionLabel
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.protocol.BatteryLevel
import kotlinx.coroutines.launch

@Composable
internal fun SettingsScreen(
    model: WatchRuntime,
    state: LabState,
    onBackgroundChange: (Boolean) -> Unit,
    onWatch: (String) -> Unit,
    onAddWatch: () -> Unit,
    onDiagnostics: () -> Unit,
    onButtonTest: () -> Unit,
    onDiagnosticDetails: () -> Unit,
    onGetMoving: () -> Unit,
    onCalibration: () -> Unit,
    onWatchQuietHours: () -> Unit,
    onPrivacy: () -> Unit,
    onLicences: () -> Unit,
    onLostWatch: () -> Unit,
    onProfiles: () -> Unit = {},
    onHealth: () -> Unit,
) {
    val recovery by model.backgroundRecovery.state.collectAsStateWithLifecycle()
    PageTitle(stringResource(R.string.section_settings))
    WatchSlotsSection(model)
    CompanionSection(stringResource(R.string.saved_watches_title)) {
        state.savedWatches.forEach { watch ->
            CompanionRow(
                savedWatchName(watch),
                subtitle = savedWatchStatus(watch, state),
                onClick = { onWatch(watch.address) },
                trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
            )
        }
        if (state.savedWatches.isEmpty()) {
            CompanionRow(
                stringResource(R.string.add_watch),
                onClick = onAddWatch,
                trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
            )
        }
    }
    CompanionSection(stringResource(R.string.section_features)) {
        CompanionRow(stringResource(R.string.profiles_title), onClick = onProfiles, trailing = {
            CompanionIcon(CompanionSymbol.CHEVRON)
        })
        CompanionRow(stringResource(R.string.lost_watch_title), onClick = onLostWatch, trailing = {
            CompanionIcon(CompanionSymbol.CHEVRON)
        })
        CompanionRow(stringResource(R.string.health_title), onClick = onHealth, trailing = {
            CompanionIcon(CompanionSymbol.CHEVRON)
        })
        CompanionRow(stringResource(R.string.moving_heading), onClick = onGetMoving, trailing = {
            CompanionIcon(CompanionSymbol.CHEVRON)
        })
        // Hidden once a connected watch has shown it lacks the dnd command.
        val schedules by model.schedules.state.collectAsStateWithLifecycle()
        if (state.connection != SessionState.READY || schedules.canSetQuietHours) {
            CompanionRow(stringResource(R.string.watch_quiet_title), onClick = onWatchQuietHours, trailing = {
                CompanionIcon(CompanionSymbol.CHEVRON)
            })
        }
    }
    model.modules.forEach { it.Recovery() }
    CompanionSection(stringResource(R.string.background_heading)) {
        CompanionSwitchRow(
            stringResource(R.string.background_title),
            stringResource(R.string.background_description),
            checked = state.backgroundEnabled,
            enabled = state.backgroundSupported && state.hasRememberedWatch && !state.busy,
            onChange = onBackgroundChange,
        )
        val explanation = when {
            !state.backgroundSupported -> R.string.background_unsupported
            !state.hasRememberedWatch -> R.string.background_connect_first
            state.backgroundEnabled && !state.reconnectOnOpen -> R.string.background_paused
            state.backgroundEnabled && state.backgroundAssociated && !state.backgroundObserving ->
                R.string.background_restore_needed
            recovery.exhausted -> R.string.background_retries_exhausted
            state.backgroundReady -> null
            // Android binds the companion service (which keeps this app awake in the background) only when the
            // watch connects or appears. Approving while the official app holds the link means no such event yet.
            state.backgroundEnabled && state.backgroundAssociated &&
                state.connection != SessionState.DISCONNECTED -> R.string.background_starts_on_reconnect
            state.backgroundEnabled && state.backgroundAssociated -> R.string.background_waiting
            else -> null
        }
        explanation?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
        if (state.backgroundEnabled && !state.backgroundAssociated) {
            val setupHint = if (state.companionOffered) {
                R.string.background_setup_declined
            } else {
                R.string.background_setup_description
            }
            CompanionRow(
                stringResource(R.string.background_setup),
                subtitle = stringResource(setupHint),
                onClick = { onBackgroundChange(true) },
                trailing = { CompanionIcon(CompanionSymbol.CHEVRON_DOWN) },
            )
        }
        if (state.backgroundEnabled && state.backgroundAssociated && !state.backgroundObserving) {
            CompanionRow(stringResource(R.string.background_restore), onClick = { onBackgroundChange(true) })
        }
        if (explanation == R.string.background_starts_on_reconnect) BluetoothSettingsRow()
    }
    DesignSection()
    VibrationSection(model)
    PhoneAlertsSection(model)
    PresentationSection()
    HomeAssistantSection()
    AutomationSection()
    BackupSection()
    CompanionSection(stringResource(R.string.settings_tools)) {
        CompanionRow(
            stringResource(R.string.diagnostics),
            onClick = onDiagnostics,
            trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
        )
        CompanionRow(
            stringResource(R.string.calibration_title),
            onClick = onCalibration,
            trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
        )
        CompanionRow(
            stringResource(R.string.button_test),
            onClick = onButtonTest,
            trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
        )
        CompanionRow(
            stringResource(R.string.diagnostics_title),
            onClick = onDiagnosticDetails,
            trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
        )
    }
    CompanionSection(stringResource(R.string.about_heading)) {
        CompanionRow(
            stringResource(R.string.app_name),
            subtitle = stringResource(R.string.app_version, BuildConfig.VERSION_NAME),
        )
        CompanionRow(stringResource(R.string.privacy_title), onClick = onPrivacy, trailing = {
            CompanionIcon(CompanionSymbol.CHEVRON)
        })
        CompanionRow(stringResource(R.string.notices_title), onClick = onLicences, trailing = {
            CompanionIcon(CompanionSymbol.CHEVRON)
        })
        SourceCodeRow()
    }
}

@Composable
private fun AutomationSection() {
    val context = LocalContext.current
    val preferences = remember { AutomationPreferences(context) }
    var enabled by remember { mutableStateOf(preferences.enabled) }
    var token by remember { mutableStateOf(preferences.token) }
    val tokenLabel = stringResource(R.string.automation_token)
    CompanionSection(stringResource(R.string.automation_heading)) {
        CompanionSwitchRow(
            stringResource(R.string.automation_enabled),
            stringResource(R.string.automation_enabled_description),
            enabled,
        ) {
            preferences.setEnabled(it)
            enabled = it
        }
        if (enabled) {
            CompanionRow(stringResource(R.string.automation_token), subtitle = token)
            CompanionRow(stringResource(R.string.automation_token_copy), onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText(tokenLabel, token))
                Toast.makeText(context, R.string.automation_token_copied, Toast.LENGTH_SHORT).show()
            })
            CompanionRow(
                stringResource(R.string.automation_token_new),
                subtitle = stringResource(R.string.automation_token_new_description),
                onClick = { token = preferences.regenerate() },
            )
        }
    }
}

/** Fork: several watches at once. Each slot is its own connection with its own buttons and dials. */
@Composable
private fun WatchSlotsSection(current: WatchRuntime) {
    val context = LocalContext.current
    val app = context.applicationContext as KronabyApplication
    fun reopen() {
        (context as? android.app.Activity)?.recreate()
    }
    CompanionSection(stringResource(R.string.multi_watch_heading)) {
        app.runtimes.forEachIndexed { position, runtime ->
            val slotState by runtime.state.collectAsStateWithLifecycle()
            val name = slotState.savedWatches.firstOrNull { it.address == runtime.currentAddress }?.name
                ?.takeIf { it.isNotBlank() } ?: stringResource(R.string.multi_watch_slot, position + 1)
            CompanionRow(
                name,
                subtitle = connectionLabel(slotState.connection) +
                    if (runtime === current) " · " + stringResource(R.string.multi_watch_shown) else "",
                onClick = {
                    if (runtime !== current) {
                        app.selectSlot(runtime.slot)
                        reopen()
                    }
                },
                trailing = {
                    if (runtime === current) CompanionIcon(CompanionSymbol.CHECK)
                    if (app.runtimes.size > 1) {
                        androidx.compose.material3.IconButton(onClick = {
                            if (app.removeSlot(runtime.slot)) reopen()
                        }) { CompanionIcon(CompanionSymbol.CLOSE) }
                    }
                },
            )
        }
        if (app.runtimes.size >
            1
        ) {
            Text(stringResource(R.string.multi_watch_remove_hint), style = MaterialTheme.typography.bodySmall)
        }
        CompanionRow(
            stringResource(R.string.multi_watch_add),
            subtitle = stringResource(R.string.multi_watch_add_description),
            onClick = {
                app.addSlot()
                reopen()
            },
            trailing = { CompanionIcon(CompanionSymbol.PLUS) },
        )
    }
}

@Composable
private fun HomeAssistantSection() {
    val context = LocalContext.current
    val ha = remember { io.github.jonassjoh.kronaby.android.ha.HomeAssistant(context) }
    var url by remember { mutableStateOf(ha.url) }
    var token by remember { mutableStateOf(ha.token) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    CompanionSection(stringResource(R.string.ha_heading)) {
        androidx.compose.material3.OutlinedTextField(
            value = url,
            onValueChange = { url = it.take(200) },
            label = { Text(stringResource(R.string.ha_url)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        androidx.compose.material3.OutlinedTextField(
            value = token,
            onValueChange = { token = it.take(400) },
            label = { Text(stringResource(R.string.ha_token)) },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        CompanionRow(stringResource(R.string.ha_save_test), onClick = {
            ha.save(url, token)
            scope.launch {
                val ok = ha.test()
                Toast.makeText(context, if (ok) R.string.ha_test_ok else R.string.ha_test_failed, Toast.LENGTH_LONG)
                    .show()
            }
        })
        Text(stringResource(R.string.ha_guide), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PresentationSection() {
    val context = LocalContext.current
    val remote = remember { PresentationRemote.get(context) }
    val state by remote.state.collectAsStateWithLifecycle()
    var showHosts by remember { mutableStateOf(false) }
    CompanionSection(stringResource(R.string.presentation_heading)) {
        if (!state.supported) {
            Text(stringResource(R.string.presentation_unsupported))
            return@CompanionSection
        }
        CompanionSwitchRow(
            stringResource(R.string.presentation_enable),
            stringResource(R.string.presentation_enable_description),
            state.registered,
        ) { if (it) remote.start() else remote.stop() }
        if (state.registered) {
            Text(
                if (state.connected) {
                    stringResource(R.string.presentation_connected, state.host.orEmpty())
                } else {
                    stringResource(R.string.presentation_waiting)
                },
            )
            CompanionRow(stringResource(R.string.presentation_discoverable), onClick = {
                runCatching {
                    context.startActivity(
                        Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                            .putExtra(android.bluetooth.BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120),
                    )
                }
            })
            CompanionRow(stringResource(R.string.presentation_connect), onClick = { showHosts = !showHosts })
            if (showHosts) {
                remote.pairedHosts().forEach { device ->
                    @android.annotation.SuppressLint("MissingPermission")
                    val name = runCatching { device.name }.getOrNull() ?: device.address
                    CompanionRow(name, onClick = {
                        if (!remote.connect(device)) {
                            Toast.makeText(context, R.string.presentation_connect_failed, Toast.LENGTH_SHORT).show()
                        }
                        showHosts = false
                    })
                }
            }
        }
    }
}

@Composable
private fun PhoneAlertsSection(model: WatchRuntime) {
    val alerts by model.phoneAlerts.settings.collectAsStateWithLifecycle()
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    CompanionSection(stringResource(R.string.alerts_heading)) {
        CompanionSwitchRow(
            stringResource(R.string.alerts_left_behind),
            stringResource(R.string.alerts_left_behind_description),
            alerts.leftBehind,
        ) {
            if (it && android.os.Build.VERSION.SDK_INT >= 33) {
                notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            model.phoneAlerts.configure(alerts.copy(leftBehind = it))
        }
        CompanionSwitchRow(
            stringResource(R.string.alerts_phone_out_of_range),
            stringResource(R.string.alerts_phone_out_of_range_description),
            alerts.phoneOutOfRange,
        ) { model.phoneAlerts.configure(alerts.copy(phoneOutOfRange = it)) }
        CompanionSwitchRow(
            stringResource(R.string.alerts_low_battery),
            stringResource(R.string.alerts_low_battery_description),
            alerts.lowBattery,
        ) { model.phoneAlerts.configure(alerts.copy(lowBattery = it)) }
        CompanionSwitchRow(
            stringResource(R.string.alerts_chime),
            stringResource(R.string.alerts_chime_description),
            alerts.hourlyChime,
        ) { model.phoneAlerts.configure(alerts.copy(hourlyChime = it)) }
        ChimeConsentRow(model, alerts.hourlyChime)
        if (alerts.lowBattery) {
            NumberStepper(
                stringResource(R.string.alerts_low_battery_threshold),
                alerts.batteryThreshold,
                PhoneAlerts.THRESHOLDS,
                step = 5,
            ) { model.phoneAlerts.configure(alerts.copy(batteryThreshold = it)) }
            Text(
                stringResource(R.string.alerts_low_battery_explained, alerts.batteryThreshold),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun VibrationSection(model: WatchRuntime) {
    val stronger by model.strongerVibrations.collectAsStateWithLifecycle()
    CompanionSection(stringResource(R.string.vibration_heading)) {
        CompanionSwitchRow(
            stringResource(R.string.vibration_stronger),
            stringResource(R.string.vibration_stronger_description),
            stronger,
        ) { model.setStrongerVibrations(it) }
    }
}

@Composable
private fun BackupSection() {
    val context = LocalContext.current
    val exporter =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri, "wt").use { out ->
                    checkNotNull(out).write(SettingsBackup.export(context).toByteArray())
                }
            }.isSuccess
            Toast.makeText(
                context,
                if (ok) R.string.backup_exported else R.string.backup_failed,
                Toast.LENGTH_LONG,
            ).show()
        }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            val text = context.contentResolver.openInputStream(uri).use {
                checkNotNull(it).readBytes().decodeToString()
            }
            SettingsBackup.import(context, text)
        }.isSuccess
        if (!ok) {
            Toast.makeText(context, R.string.backup_invalid, Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        Toast.makeText(context, R.string.backup_imported, Toast.LENGTH_LONG).show()
        // Every controller loaded its settings at start-up; restart the app so they all read the imported ones.
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
            context.startActivity(Intent.makeRestartActivityTask(launch.component))
        }
        Runtime.getRuntime().exit(0)
    }
    CompanionSection(stringResource(R.string.backup_heading)) {
        CompanionRow(
            stringResource(R.string.backup_export),
            subtitle = stringResource(R.string.backup_export_description),
            onClick = { exporter.launch("kronaby-unofficial-settings.json") },
        )
        CompanionRow(
            stringResource(R.string.backup_import),
            subtitle = stringResource(R.string.backup_import_description),
            onClick = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
        )
    }
}

@Composable
private fun DesignSection() {
    val context = LocalContext.current
    val current = DesignPreference.current
    CompanionSection(stringResource(R.string.design_heading)) {
        AppDesign.entries.forEach { design ->
            val label = stringResource(
                when (design) {
                    AppDesign.AMOLED -> R.string.design_amoled
                    AppDesign.ORIGINAL -> R.string.design_original
                    AppDesign.WHITE -> R.string.design_white
                },
            )
            CompanionRow(
                label,
                modifier = Modifier.semantics { selected = design == current },
                onClick = { DesignPreference.set(context, design) },
                trailing = { if (design == current) CompanionIcon(CompanionSymbol.CHECK) },
            )
        }
    }
}

@Composable
private fun SourceCodeRow() {
    val context = LocalContext.current
    CompanionRow(
        stringResource(R.string.source_code_title),
        subtitle = stringResource(R.string.source_code_description),
        onClick = {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_CODE_URL)))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.source_code_open_failed, Toast.LENGTH_SHORT).show()
            }
        },
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
    )
}

@Composable
private fun BluetoothSettingsRow() {
    val context = LocalContext.current
    CompanionRow(
        stringResource(R.string.bluetooth_settings),
        onClick = {
            try {
                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.bluetooth_settings_unavailable, Toast.LENGTH_SHORT).show()
            }
        },
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
    )
}

private const val SOURCE_CODE_URL = "https://github.com/jonassjoh/kronaby"

/** Fork: the chime is on time while the phone sleeps only with Android's "Alarms & reminders" consent. */
@Composable
private fun ChimeConsentRow(model: WatchRuntime, chime: Boolean) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ChimeAlarm.exactAllowed(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        // Coming back from Android's settings: read the consent again and arm the alarm.
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allowed = ChimeAlarm.exactAllowed(context)
                model.phoneAlerts.refreshChime()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    if (!chime || allowed || Build.VERSION.SDK_INT < 31) return
    CompanionRow(
        stringResource(R.string.alerts_chime_exact),
        subtitle = stringResource(R.string.alerts_chime_exact_description),
        onClick = {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                )
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, R.string.alerts_chime_exact_unavailable, Toast.LENGTH_SHORT).show()
            }
        },
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
    )
}

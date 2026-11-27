package io.github.jonassjoh.kronaby.android.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.BuildConfig
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.watch.connectionLabel
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.protocol.BatteryLevel

@Composable
internal fun SettingsScreen(
    model: WatchRuntime,
    state: LabState,
    onBackgroundChange: (Boolean) -> Unit,
    onReconnect: () -> Unit,
    onDiagnostics: () -> Unit,
    onButtonTest: () -> Unit,
    onDiagnosticDetails: () -> Unit,
    onGetMoving: () -> Unit,
    onCalibration: () -> Unit,
    onWatchQuietHours: () -> Unit,
    onHelp: () -> Unit,
    onPrivacy: () -> Unit,
    onLicences: () -> Unit,
    onSavedWatches: () -> Unit,
    onLostWatch: () -> Unit,
    onHealth: () -> Unit,
) {
    val recovery by model.backgroundRecovery.state.collectAsStateWithLifecycle()
    PageTitle(stringResource(R.string.section_settings))
    CompanionSection(stringResource(R.string.section_watch)) {
        CompanionRow(stringResource(R.string.saved_watches_title), onClick = onSavedWatches)
        CompanionRow(stringResource(R.string.lost_watch_title), onClick = onLostWatch)
        CompanionRow(stringResource(R.string.health_title), onClick = onHealth)
        CompanionRow(stringResource(R.string.moving_heading), onClick = onGetMoving)
        CompanionRow(stringResource(R.string.calibration_title), onClick = onCalibration)
        CompanionRow(stringResource(R.string.watch_quiet_title), onClick = onWatchQuietHours)
        CompanionRow(connectionLabel(state.connection))
        state.compatibility?.information?.let { information ->
            val unknown = stringResource(R.string.identity_unknown)
            CompanionRow(
                stringResource(R.string.identity_model, information.model ?: unknown),
            )
            CompanionRow(stringResource(R.string.identity_firmware, information.firmware ?: unknown))
        }
        val battery = state.battery
        val batteryValue = battery.percent?.let { stringResource(R.string.watch_battery_percent, it) }
            ?: stringResource(
                when (battery.level) {
                    BatteryLevel.NORMAL -> R.string.watch_battery_normal
                    BatteryLevel.LOW -> R.string.watch_battery_low
                    BatteryLevel.CRITICAL -> R.string.watch_battery_critical
                    null -> R.string.watch_battery_unknown
                },
            )
        CompanionRow(stringResource(R.string.watch_battery_title), subtitle = batteryValue)
        battery.level?.takeIf { battery.percent != null }?.let { level ->
            Text(
                stringResource(
                    when (level) {
                        BatteryLevel.NORMAL -> R.string.watch_battery_normal
                        BatteryLevel.LOW -> R.string.watch_battery_low
                        BatteryLevel.CRITICAL -> R.string.watch_battery_critical
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (battery.charging == true) Text(stringResource(R.string.watch_battery_charging))
        Text(
            stringResource(
                when {
                    state.connection != SessionState.READY -> R.string.watch_battery_connect
                    state.reportsBatteryPercent -> R.string.watch_battery_waiting
                    else -> R.string.watch_battery_level_only
                },
            ),
            style = MaterialTheme.typography.bodySmall,
        )
        if (state.hasRememberedWatch && state.connection == SessionState.DISCONNECTED) {
            CompanionRow(
                stringResource(R.string.reconnect_saved_watch),
                onClick = onReconnect,
                enabled = !state.busy,
                trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
            )
        }
        if (state.connection == SessionState.READY) {
            CompanionRow(stringResource(R.string.disconnect), onClick = model::disconnect)
        }
    }
    model.modules.forEach { it.Recovery() }
    CompanionSection(stringResource(R.string.background_heading)) {
        CompanionSwitchRow(
            stringResource(R.string.foreground_only_title),
            stringResource(R.string.foreground_only_description),
            checked = !state.backgroundEnabled,
            enabled = state.backgroundSupported && state.hasRememberedWatch && !state.busy,
            onChange = { onBackgroundChange(!it) },
        )
        val explanation = when {
            !state.backgroundSupported -> R.string.background_unsupported
            !state.hasRememberedWatch -> R.string.background_connect_first
            state.backgroundEnabled && !state.reconnectOnOpen -> R.string.background_paused
            state.backgroundEnabled && state.backgroundAssociated && !state.backgroundObserving ->
                R.string.background_restore_needed
            recovery.exhausted -> R.string.background_retries_exhausted
            state.backgroundReady -> null
            state.backgroundEnabled && state.backgroundAssociated && state.connection != SessionState.DISCONNECTED ->
                R.string.background_connected
            state.backgroundEnabled && state.backgroundAssociated -> R.string.background_waiting
            else -> null
        }
        explanation?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
        if (state.backgroundEnabled && !state.backgroundAssociated) {
            CompanionRow(stringResource(R.string.background_setup), onClick = { onBackgroundChange(true) })
        }
        if (state.backgroundEnabled && state.backgroundAssociated && !state.backgroundObserving) {
            CompanionRow(stringResource(R.string.background_restore), onClick = { onBackgroundChange(true) })
        }
    }
    CompanionSection(stringResource(R.string.settings_tools)) {
        CompanionRow(
            stringResource(R.string.button_test),
            onClick = onButtonTest,
            trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
        )
        CompanionRow(
            stringResource(R.string.diagnostics),
            onClick = onDiagnostics,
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
        Text(stringResource(R.string.unofficial_notice), style = MaterialTheme.typography.bodySmall)
        CompanionRow(stringResource(R.string.help_title), onClick = onHelp)
        CompanionRow(stringResource(R.string.privacy_title), onClick = onPrivacy)
        CompanionRow(stringResource(R.string.notices_title), onClick = onLicences)
        SourceCodeRow()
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

private const val SOURCE_CODE_URL = "https://github.com/jonassjoh/kronaby"

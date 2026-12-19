package io.github.jonassjoh.kronaby.android.ui.diagnostics

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.designsystem.copyOnLongPress
import io.github.jonassjoh.kronaby.core.compatibility.CompatibilityReport
import io.github.jonassjoh.kronaby.core.compatibility.DiagnosticFeature
import io.github.jonassjoh.kronaby.core.compatibility.IdentificationStatus
import io.github.jonassjoh.kronaby.core.compatibility.WatchProfile
import io.github.jonassjoh.kronaby.core.connection.SessionState

/** Protocol details, cached metadata and the log, for troubleshooting and bug reports. */
@Composable
internal fun DiagnosticsScreen(model: WatchRuntime, state: LabState, onShare: () -> Unit, onSave: () -> Unit) {
    PageTitle(stringResource(R.string.diagnostics_title))
    // Only this page follows the log; the text is rebuilt once per new line, not on every redraw.
    val logRevision by model.logRevision.collectAsStateWithLifecycle()
    val log = remember(model, logRevision) { model.logSnapshot().joinToString("\n") }

    if (state.connection == SessionState.READY) {
        CompanionSection(stringResource(R.string.section_watch)) {
            Text(pluralStringResource(R.plurals.command_count, state.commandCount, state.commandCount))
            Text(stringResource(if (state.usedCachedCommands) R.string.commands_cached else R.string.commands_live))
            state.compatibility?.let { CompatibilitySummary(it) }
            CompanionRow(
                stringResource(R.string.stop_vibration),
                subtitle = stringResource(R.string.stop_unverified),
                onClick = model::stopVibration,
                enabled = state.canStop && !state.busy,
            )
        }
    }

    val logSettings by model.logSettings.collectAsStateWithLifecycle()
    CompanionSection(stringResource(R.string.log_heading)) {
        CompanionSwitchRow(
            stringResource(R.string.log_keep_day),
            stringResource(R.string.log_keep_day_description),
            logSettings.keepDay,
        ) { model.configureLog(logSettings.copy(keepDay = it)) }
        CompanionSwitchRow(
            stringResource(R.string.log_watch_traffic),
            stringResource(R.string.log_watch_traffic_description),
            logSettings.watchTraffic,
        ) { model.configureLog(logSettings.copy(watchTraffic = it)) }
        CompanionRow(
            stringResource(if (state.exporting) R.string.saving_log else R.string.save_log),
            subtitle = stringResource(R.string.share_review),
            onClick = onSave,
            enabled = !state.exporting,
        )
        CompanionRow(stringResource(R.string.share_log), onClick = onShare, enabled = !state.exporting)
        CompanionRow(
            stringResource(R.string.clear_metadata_cache),
            onClick = model::clearMetadataCache,
            enabled = state.connection == SessionState.DISCONNECTED && !state.busy && !state.scanning,
        )
        state.exportMessage?.let { Text(it) }
        SelectionContainer {
            Text(
                log,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun CompatibilitySummary(report: CompatibilityReport) {
    val unknown = stringResource(R.string.identity_unknown)
    Text(stringResource(R.string.compatibility_title), style = MaterialTheme.typography.titleMedium)
    Text(
        stringResource(R.string.identity_model, report.information.model ?: unknown),
        Modifier.copyOnLongPress(report.information.model),
    )
    Text(
        stringResource(R.string.identity_firmware, report.information.firmware ?: unknown),
        Modifier.copyOnLongPress(report.information.firmware),
    )
    Text(stringResource(R.string.identity_type, report.identification.deviceType?.toString() ?: unknown))
    Text(stringResource(R.string.identity_variant, report.identification.firmwareVariant?.toString() ?: unknown))

    val status = when (report.identification.status) {
        IdentificationStatus.REPORTED -> R.string.identity_reported
        IdentificationStatus.PARTIAL -> R.string.identity_partial
        IdentificationStatus.MISSING_COMMANDS -> R.string.identity_missing_commands
        IdentificationStatus.INVALID_RESPONSE -> R.string.identity_invalid
    }
    Text(stringResource(status))
    val profile = when (report.profile) {
        WatchProfile.LEGACY_BT001 -> R.string.profile_bt001
        WatchProfile.LEGACY_BT002 -> R.string.profile_bt002
        WatchProfile.LEGACY_BT003 -> R.string.profile_bt003
        WatchProfile.CAPABILITIES_NOT_READ -> R.string.profile_capabilities_unread
        WatchProfile.CAPABILITIES_DIALS_READ -> R.string.profile_capabilities_dials_read
        WatchProfile.UNKNOWN -> R.string.profile_unknown
    }
    Text(stringResource(profile))
    Text(stringResource(R.string.support_unknown), style = MaterialTheme.typography.bodySmall)

    for (feature in DiagnosticFeature.entries) {
        val label = when (feature) {
            DiagnosticFeature.VIBRATION -> R.string.vibrate
            DiagnosticFeature.STOP_VIBRATION -> R.string.stop_vibration
            DiagnosticFeature.BUTTON_EVENTS -> R.string.button_events
        }
        val availability = if (feature in report.availableCommands) {
            R.string.command_available
        } else {
            R.string.command_missing
        }
        Text(stringResource(R.string.feature_availability, stringResource(label), stringResource(availability)))
    }
}

package io.github.jonassjoh.kronaby.android.ui.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.designsystem.pageItem
import io.github.jonassjoh.kronaby.android.ui.designsystem.pageItems
import io.github.jonassjoh.kronaby.core.compatibility.CompatibilityReport
import io.github.jonassjoh.kronaby.core.compatibility.DiagnosticFeature
import io.github.jonassjoh.kronaby.core.compatibility.IdentificationStatus
import io.github.jonassjoh.kronaby.core.compatibility.WatchProfile
import io.github.jonassjoh.kronaby.core.connection.SessionState

@Composable
fun LabScreen(
    model: WatchRuntime,
    onScan: () -> Unit,
    onKnownDevices: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    header: @Composable () -> Unit = {},
) {
    val state by model.state.collectAsStateWithLifecycle()
    val disconnected = state.connection == SessionState.DISCONNECTED

    MaterialTheme {
        Scaffold { insets ->
            LazyColumn(
                modifier = Modifier.padding(insets),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "watch-header") { header() }
                pageItem {
                    PageTitle(stringResource(R.string.diagnostics))
                }
                pageItem {
                    val status = when (state.connection) {
                        SessionState.DISCONNECTED -> R.string.state_disconnected
                        SessionState.CONNECTING -> R.string.state_connecting
                        SessionState.DISCOVERING_COMMANDS -> R.string.state_discovering
                        SessionState.READING_IDENTIFICATION -> R.string.state_identifying
                        SessionState.READY -> R.string.state_ready
                    }
                    Text(stringResource(status), style = MaterialTheme.typography.titleLarge)
                    state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
                pageItem {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onKnownDevices, enabled = disconnected && !state.busy) {
                            Text(stringResource(R.string.known_devices))
                        }
                        Button(onClick = onScan, enabled = disconnected && !state.busy && !state.scanning) {
                            Text(stringResource(if (state.scanning) R.string.scanning else R.string.scan))
                        }
                        OutlinedButton(
                            onClick = model::clearMetadataCache,
                            enabled = disconnected && !state.busy && !state.scanning,
                        ) {
                            Text(stringResource(R.string.clear_metadata_cache))
                        }
                        if (state.scanning) {
                            OutlinedButton(onClick = model::stopScan) { Text(stringResource(R.string.stop_scan)) }
                        }
                        if (!disconnected || state.busy) {
                            OutlinedButton(onClick = model::disconnect) { Text(stringResource(R.string.disconnect)) }
                        }
                    }
                    Text(stringResource(R.string.discovery_help), style = MaterialTheme.typography.bodySmall)
                }
                if (disconnected && !state.busy) {
                    if (state.devices.isEmpty()) pageItem { Text(stringResource(R.string.empty_devices)) }
                    pageItems(state.devices, key = { it.id }) { device ->
                        OutlinedButton(onClick = { model.connect(device.id) }, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text(device.name ?: stringResource(R.string.unnamed_device))
                                Text(device.id, style = MaterialTheme.typography.bodySmall)
                                val details = buildList {
                                    if (device.paired) add(stringResource(R.string.device_paired))
                                    if (device.connectedToPhone) add(stringResource(R.string.device_phone_connected))
                                    if (device.watchCandidate) add(stringResource(R.string.device_watch_candidate))
                                    device.signal?.let { add(stringResource(R.string.device_signal, it)) }
                                }
                                Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                if (state.connection == SessionState.READY) {
                    pageItem {
                        Text(pluralStringResource(R.plurals.command_count, state.commandCount, state.commandCount))
                        Text(
                            stringResource(
                                if (state.usedCachedCommands) R.string.commands_cached else R.string.commands_live,
                            ),
                        )
                        state.compatibility?.let { CompatibilitySummary(it) }
                        Button(onClick = model::vibrate, enabled = state.canVibrate && !state.busy) {
                            Text(stringResource(R.string.vibrate))
                        }
                        OutlinedButton(onClick = model::stopVibration, enabled = state.canStop && !state.busy) {
                            Text(stringResource(R.string.stop_vibration))
                        }
                        Text(stringResource(R.string.stop_unverified), style = MaterialTheme.typography.bodySmall)
                    }
                }
                pageItem {
                    Text(stringResource(R.string.share_review))
                    OutlinedButton(onClick = onSave, enabled = !state.exporting) {
                        Text(stringResource(if (state.exporting) R.string.saving_log else R.string.save_log))
                    }
                    OutlinedButton(onClick = onShare, enabled = !state.exporting) {
                        Text(stringResource(R.string.share_log))
                    }
                    state.exportMessage?.let { Text(it) }
                }
                pageItem {
                    SelectionContainer {
                        Text(
                            state.log.joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompatibilitySummary(report: CompatibilityReport) {
    val unknown = stringResource(R.string.identity_unknown)
    Text(stringResource(R.string.compatibility_title), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.identity_model, report.information.model ?: unknown))
    Text(stringResource(R.string.identity_firmware, report.information.firmware ?: unknown))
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

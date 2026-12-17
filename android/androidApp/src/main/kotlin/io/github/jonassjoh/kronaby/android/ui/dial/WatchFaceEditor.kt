package io.github.jonassjoh.kronaby.android.ui.dial

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.dial.DialController
import io.github.jonassjoh.kronaby.android.dial.DialSettingsCodec
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.dial.DialConfiguration
import io.github.jonassjoh.kronaby.core.dial.DialSettings
import io.github.jonassjoh.kronaby.core.dial.WatchFaceMode
import io.github.jonassjoh.kronaby.core.dial.dialFeature
import io.github.jonassjoh.kronaby.core.dial.dialSlotPossible
import io.github.jonassjoh.kronaby.core.dial.returnToContent

internal interface WatchFaceEditor {
    val dirty: Boolean
    fun save(): Boolean

    @Composable fun Content()
}

/** Only edits count: an untouched, never-saved face is not an unsaved change. */
internal fun watchFaceDirty(draft: DialConfiguration, saved: DialConfiguration): Boolean =
    draft.copy(configured = saved.configured) != saved

@Composable
internal fun rememberWatchFaceEditor(
    controller: DialController,
    host: LabState,
    note: String? = null,
): WatchFaceEditor {
    val state by controller.state.collectAsStateWithLifecycle()
    var mode by rememberSaveable { mutableStateOf(state.configuration.mode) }
    var access by rememberSaveable { mutableStateOf(state.configuration.access) }
    var followPhone by rememberSaveable { mutableStateOf(state.configuration.followPhone) }
    var restoreSetsTime by rememberSaveable { mutableStateOf(state.configuration.restoreSetsTime) }
    var zone by rememberSaveable { mutableStateOf(state.configuration.timeZone) }
    // Started over when edits go to another watch profile (see [note]).
    var dials by rememberSaveable(note) {
        mutableStateOf(state.configuration.dials.map(DialSettingsCodec::encode))
    }
    var cityQuery by rememberSaveable { mutableStateOf("") }
    val settings = dials.map { requireNotNull(DialSettingsCodec.decode(it)) }
    val configuration = DialConfiguration(true, followPhone, zone, settings, mode, access, restoreSetsTime)
    val editable = host.hasSelectedWatch && host.activeAction == null && !host.busy && !state.busy
    return object : WatchFaceEditor {
        override val dirty = watchFaceDirty(configuration, state.configuration)
        override fun save(): Boolean = controller.save(configuration)

        @Composable
        override fun Content() {
            PageTitle(stringResource(R.string.menu_watch_face))
            note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (!host.hasSelectedWatch) Text(stringResource(R.string.select_watch_to_assign))
            if (host.connection != SessionState.READY) Text(stringResource(R.string.dial_connect))
            if (host.activeAction != null) Text(stringResource(R.string.exit_to_edit))
            WatchFaceModeSetting(mode, editable) { mode = it }
            DialAccessSetting(access, state.capabilities.faceCount, editable) { access = it }
            if (mode == WatchFaceMode.OFF) {
                state.message?.let { Text(stringResource(it)) }
                return
            }
            val ready = host.connection == SessionState.READY
            // Locked dials are never written, so their settings are hidden rather than offered.
            val writable = access.writableFaces(state.capabilities.faceCount.coerceAtLeast(1))
            fun update(index: Int, changed: DialSettings) {
                dials = dials.toMutableList().apply { this[index] = DialSettingsCodec.encode(changed) }
            }
            if (mode == WatchFaceMode.RESTORE_ONLY) {
                if (writable > 0) {
                    CompanionSection(stringResource(R.string.dial_return_to)) {
                        val returnTo = configuration.writtenDials()
                        repeat(writable) { index ->
                            DialCard(dialTitle(index), null) {
                                DialSettingsEditor(
                                    returnTo[index],
                                    editable && (index == 0 || state.canSetDials || !ready),
                                    supports = { content ->
                                        returnToContent(content) &&
                                            (!ready || controller.supports(content, index, WatchFaceMode.RESTORE_ONLY))
                                    },
                                ) { update(index, it) }
                            }
                        }
                        Text(stringResource(R.string.dial_return_to_limit))
                    }
                }
                CompanionSection(stringResource(R.string.dial_clock_settings)) {
                    CompanionSwitchRow(
                        stringResource(R.string.dial_restore_time),
                        stringResource(R.string.dial_restore_time_description),
                        checked = restoreSetsTime,
                        enabled = editable,
                        onChange = { restoreSetsTime = it },
                    )
                    if (restoreSetsTime) {
                        ClockZoneSettings(followPhone, zone, editable, { followPhone = it }) {
                            zone =
                                it
                        }
                    }
                }
                if (!state.canSetDials && ready) Text(stringResource(R.string.dial_legacy_limit))
            } else {
                CompanionSection(stringResource(R.string.dial_clock_settings)) {
                    ClockZoneSettings(followPhone, zone, editable, { followPhone = it }) { zone = it }
                }
                if (writable > 0) {
                    CompanionSection(stringResource(R.string.dial_dials)) {
                        repeat(writable) { index ->
                            DialCard(dialTitle(index), state.previews.getOrNull(index)) {
                                DialSettingsEditor(
                                    settings[index],
                                    editable && (index == 0 || state.canSetDials || !ready),
                                    supports = { content ->
                                        dialSlotPossible(content, index) &&
                                            (!ready || controller.supports(content, index, WatchFaceMode.MANAGED))
                                    },
                                ) { update(index, it) }
                            }
                        }
                    }
                }
                if (!state.canSetDials && ready) {
                    Text(stringResource(R.string.dial_legacy_limit))
                } else if (!state.canSetWeather && ready) {
                    Text(stringResource(R.string.dial_remote_limit))
                }
            }
            // Temporary dial's weather and sun use this city in either mode.
            val weatherCity = if (mode == WatchFaceMode.MANAGED) {
                settings.take(writable).any { dialFeature(it.content).usesWeather }
            } else {
                state.canSetWeather || state.location != null
            }
            if (weatherCity) {
                CompanionSection(stringResource(R.string.dial_weather_location)) {
                    Text(stringResource(R.string.dial_weather_privacy))
                    state.location?.let { Text(it.name) }
                    OutlinedTextField(
                        cityQuery,
                        { cityQuery = it.take(120) },
                        label = { Text(stringResource(R.string.dial_city)) },
                        singleLine = true,
                        enabled = editable && !state.searching,
                    )
                    CompanionRow(
                        stringResource(if (state.searching) R.string.dial_searching else R.string.dial_search),
                        enabled = editable && !state.searching && cityQuery.trim().length >= 2,
                        onClick = { controller.search(cityQuery) },
                    )
                    state.results.forEach { result ->
                        CompanionRow(result.name, onClick = { controller.selectLocation(result) }, enabled = editable)
                    }
                }
            }
            state.message?.let { Text(stringResource(it)) }
        }
    }
}

@Composable
internal fun dialTitle(index: Int): String = stringResource(
    when (index) {
        0 -> R.string.dial_main
        1 -> R.string.dial_sub_one
        else -> R.string.dial_sub_two
    },
)

@Composable
private fun ClockZoneSettings(
    followPhone: Boolean,
    zone: String,
    editable: Boolean,
    onFollowPhone: (Boolean) -> Unit,
    onZone: (String) -> Unit,
) {
    CompanionSwitchRow(
        stringResource(R.string.dial_follow_phone),
        stringResource(R.string.dial_follow_description),
        checked = followPhone,
        enabled = editable,
        onChange = onFollowPhone,
    )
    if (!followPhone) ZoneSetting(stringResource(R.string.dial_zone), zone, editable, onZone)
}

/** One bordered block per dial, so the settings of different dials cannot run into each other. */
@Composable
private fun DialCard(title: String, preview: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            preview?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        }
        content()
    }
}

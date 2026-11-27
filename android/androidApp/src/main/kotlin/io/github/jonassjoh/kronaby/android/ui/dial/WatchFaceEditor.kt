package io.github.jonassjoh.kronaby.android.ui.dial

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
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
import io.github.jonassjoh.kronaby.core.dial.DialContent
import io.github.jonassjoh.kronaby.core.dial.dialFeature

internal interface WatchFaceEditor {
    val dirty: Boolean
    fun save(): Boolean

    @Composable fun Content()
}

/** Only edits count: an untouched, never-saved face is not an unsaved change. */
internal fun watchFaceDirty(draft: DialConfiguration, saved: DialConfiguration): Boolean =
    draft.copy(configured = saved.configured) != saved

@Composable
internal fun rememberWatchFaceEditor(controller: DialController, host: LabState): WatchFaceEditor {
    val state by controller.state.collectAsStateWithLifecycle()
    var controlled by rememberSaveable { mutableStateOf(state.configuration.controlled) }
    var followPhone by rememberSaveable { mutableStateOf(state.configuration.followPhone) }
    var zone by rememberSaveable { mutableStateOf(state.configuration.timeZone) }
    var dials by rememberSaveable { mutableStateOf(state.configuration.dials.map(DialSettingsCodec::encode)) }
    var cityQuery by rememberSaveable { mutableStateOf("") }
    val settings = dials.map { requireNotNull(DialSettingsCodec.decode(it)) }
    val configuration = DialConfiguration(true, followPhone, zone, settings, controlled)
    val editable = host.hasSelectedWatch && host.activeAction == null && !host.busy && !state.busy
    return object : WatchFaceEditor {
        override val dirty = watchFaceDirty(configuration, state.configuration)
        override fun save(): Boolean = controller.save(configuration)

        @Composable
        override fun Content() {
            PageTitle(stringResource(R.string.menu_watch_face))
            if (!host.hasSelectedWatch) Text(stringResource(R.string.select_watch_to_assign))
            if (host.connection != SessionState.READY) Text(stringResource(R.string.dial_connect))
            if (host.activeAction != null) Text(stringResource(R.string.exit_to_edit))
            CompanionSwitchRow(
                stringResource(R.string.dial_controlled),
                stringResource(R.string.dial_controlled_description),
                checked = controlled,
                enabled = editable,
                onChange = { controlled = it },
            )
            if (!controlled) {
                state.message?.let { Text(stringResource(it)) }
                return
            }
            CompanionSection(stringResource(R.string.dial_clock_settings)) {
                CompanionSwitchRow(
                    stringResource(R.string.dial_follow_phone),
                    stringResource(R.string.dial_follow_description),
                    checked = followPhone,
                    enabled = editable,
                    onChange = { followPhone = it },
                )
                if (!followPhone) ZoneSetting(stringResource(R.string.dial_zone), zone, editable) { zone = it }
            }
            val count = state.capabilities.faceCount.coerceAtLeast(1)
            CompanionSection(stringResource(R.string.dial_dials)) {
                repeat(count) { index ->
                    DialSettingsEditor(
                        settings[index],
                        editable && (index == 0 || state.canSetDials || host.connection != SessionState.READY),
                        supports = { content ->
                            if (host.connection != SessionState.READY) true else controller.supports(content, index)
                        },
                        title = stringResource(if (index == 0) R.string.dial_main else R.string.dial_sub, index),
                    ) { changed ->
                        dials =
                            dials.toMutableList().apply { this[index] = DialSettingsCodec.encode(changed) }
                    }
                    state.previews.getOrNull(index)?.let { Text(it) }
                }
            }
            if (!state.canSetDials && host.connection == SessionState.READY) {
                Text(stringResource(R.string.dial_legacy_limit))
            } else if (!state.canSetWeather && host.connection == SessionState.READY) {
                Text(stringResource(R.string.dial_remote_limit))
            }
            if (settings.any { dialFeature(it.content).usesWeather }) {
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
            CompanionRow(
                stringResource(R.string.dial_sync_now),
                enabled = editable && host.connection == SessionState.READY && state.configuration.configured && !dirty,
                onClick = controller::syncNow,
            )
            state.message?.let { Text(stringResource(it)) }
            Text(stringResource(R.string.dial_sync_limits))
        }
    }
}

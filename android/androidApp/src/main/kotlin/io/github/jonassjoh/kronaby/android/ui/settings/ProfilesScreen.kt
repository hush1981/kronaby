package io.github.jonassjoh.kronaby.android.ui.settings

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSwitchRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.NumberStepper
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.designsystem.TimeSetting
import io.github.jonassjoh.kronaby.android.ui.designsystem.WeekdaySetting
import io.github.jonassjoh.kronaby.android.ui.diagnostics.buttonLabel
import io.github.jonassjoh.kronaby.android.ui.dial.DialChoice
import io.github.jonassjoh.kronaby.core.profiles.ButtonProfile
import io.github.jonassjoh.kronaby.core.profiles.ProfileNotifications
import io.github.jonassjoh.kronaby.core.profiles.ProfilePart
import io.github.jonassjoh.kronaby.core.profiles.ProfilePlace
import io.github.jonassjoh.kronaby.core.protocol.WatchButton

/** Button profiles per watch, applied by hand or automatically by time and place. */
@Composable
internal fun ProfilesScreen(model: WatchRuntime) {
    val profiles by model.profiles.collectAsStateWithLifecycle()
    val active by model.activeProfiles.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf<WatchButton?>(null) }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    PageTitle(stringResource(R.string.profiles_title))
    Text(stringResource(R.string.profiles_description), style = MaterialTheme.typography.bodySmall)
    CompanionSection(stringResource(R.string.profiles_save_heading)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text(stringResource(R.string.profiles_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        DialChoice(
            stringResource(R.string.profiles_scope),
            scope,
            listOf<WatchButton?>(null) + WatchButton.entries,
            { scopeLabel(it) },
            true,
            { scope = it },
        )
        CompanionRow(stringResource(R.string.profiles_save_current), enabled = name.isNotBlank(), onClick = {
            model.saveCurrentAsProfile(name, scope)
            name = ""
        })
    }
    val shared by model.sharedParts.collectAsStateWithLifecycle()
    CompanionSection(stringResource(R.string.profiles_shared_heading)) {
        ProfilePart.entries.forEach { part ->
            val button = part.button
            CompanionSwitchRow(
                when {
                    button != null -> stringResource(R.string.pusher_name, buttonLabel(button))
                    part == ProfilePart.WATCH_FACE -> stringResource(R.string.menu_watch_face)
                    else -> stringResource(R.string.menu_alarms)
                },
                "",
                part in shared,
            ) { model.setPartShared(part, it) }
        }
        Text(stringResource(R.string.profiles_shared_guide), style = MaterialTheme.typography.bodySmall)
    }
    profiles.forEach { profile ->
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                profile.name + if (active.uses(profile)) " · " + stringResource(R.string.profiles_active) else "",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                scopeLabel(profile.button) + " · " +
                    stringResource(R.string.profiles_buttons, profile.assignments.size),
                style = MaterialTheme.typography.bodySmall,
            )
            CompanionRow(stringResource(R.string.profiles_apply), onClick = {
                if (!model.applyProfile(profile.name)) {
                    Toast.makeText(context, R.string.profiles_apply_failed, Toast.LENGTH_SHORT).show()
                }
            })
            // Time, place and the notification limit belong to a profile for all buttons.
            if (profile.button == null) {
                DialChoice(
                    stringResource(R.string.profiles_notifications),
                    profile.notifications,
                    ProfileNotifications.entries,
                    {
                        stringResource(
                            when (it) {
                                ProfileNotifications.ALL -> R.string.profiles_notifications_all
                                ProfileNotifications.CALLS_ONLY -> R.string.profiles_notifications_calls
                                ProfileNotifications.NONE -> R.string.profiles_notifications_none
                            },
                        )
                    },
                    true,
                    { model.updateProfile(profile.copy(notifications = it)) },
                )
                CompanionSwitchRow(
                    stringResource(R.string.profiles_by_time),
                    "",
                    profile.days != 0,
                ) { model.updateProfile(profile.copy(days = if (it) 0b0111110 else 0)) }
                if (profile.days != 0) {
                    WeekdaySetting(profile.days) { model.updateProfile(profile.copy(days = it)) }
                    TimeSetting(stringResource(R.string.notification_quiet_start), profile.startMinute) {
                        model.updateProfile(profile.copy(startMinute = it))
                    }
                    TimeSetting(stringResource(R.string.notification_quiet_end), profile.endMinute) {
                        model.updateProfile(profile.copy(endMinute = it))
                    }
                }
                CompanionSwitchRow(
                    stringResource(R.string.profiles_by_place),
                    profile.place?.let { stringResource(R.string.bookmark_coordinates, it.latitude, it.longitude) }
                        ?: "",
                    profile.place != null,
                ) { on ->
                    if (!on) {
                        model.updateProfile(profile.copy(place = null))
                    } else {
                        val here = model.currentPlace()
                        if (here == null) {
                            location.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                ),
                            )
                            Toast.makeText(context, R.string.profiles_no_place, Toast.LENGTH_LONG).show()
                        } else {
                            model.updateProfile(profile.copy(place = ProfilePlace(here.first, here.second)))
                        }
                    }
                }
                profile.place?.let { place ->
                    NumberStepper(stringResource(R.string.profiles_radius), place.radiusMeters, 50..5000, step = 50) {
                        model.updateProfile(profile.copy(place = place.copy(radiusMeters = it)))
                    }
                    CompanionRow(stringResource(R.string.profiles_use_here), onClick = {
                        model.currentPlace()?.let { here ->
                            model.updateProfile(
                                profile.copy(place = place.copy(latitude = here.first, longitude = here.second)),
                            )
                        }
                    })
                }
            }
            CompanionRow(stringResource(R.string.profiles_delete), onClick = { model.deleteProfile(profile.name) })
        }
    }
    Text(stringResource(R.string.profiles_guide), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun scopeLabel(button: WatchButton?): String = if (button == null) {
    stringResource(R.string.profiles_scope_all)
} else {
    stringResource(R.string.pusher_name, buttonLabel(button))
}

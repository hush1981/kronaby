package io.github.jonassjoh.kronaby.android.ui.settings

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.notifications.NotificationAccess
import io.github.jonassjoh.kronaby.android.permissions.BluetoothPermissions
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle

/** A permission Android asks for in a dialog: what it is called here, what it is for, and since which Android. */
private data class RuntimePermission(val title: Int, val purpose: Int, val name: String, val sinceSdk: Int = 1)

private val RUNTIME_PERMISSIONS = listOf(
    RuntimePermission(
        R.string.permission_phone,
        R.string.permission_phone_purpose,
        Manifest.permission.READ_PHONE_STATE,
    ),
    RuntimePermission(
        R.string.permission_answer_calls,
        R.string.permission_answer_calls_purpose,
        Manifest.permission.ANSWER_PHONE_CALLS,
    ),
    RuntimePermission(
        R.string.permission_call_log,
        R.string.permission_call_log_purpose,
        Manifest.permission.READ_CALL_LOG,
    ),
    RuntimePermission(R.string.permission_sms, R.string.permission_sms_purpose, Manifest.permission.SEND_SMS),
    RuntimePermission(R.string.permission_call, R.string.permission_call_purpose, Manifest.permission.CALL_PHONE),
    RuntimePermission(
        R.string.permission_location,
        R.string.permission_location_purpose,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ),
    RuntimePermission(
        R.string.permission_location_background,
        R.string.permission_location_background_purpose,
        Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        sinceSdk = 29,
    ),
    RuntimePermission(
        R.string.permission_calendar,
        R.string.permission_calendar_purpose,
        Manifest.permission.READ_CALENDAR,
    ),
    RuntimePermission(
        R.string.permission_post_notifications,
        R.string.permission_post_notifications_purpose,
        Manifest.permission.POST_NOTIFICATIONS,
        sinceSdk = 33,
    ),
)

/**
 * Every permission and special access the app can use, with its state. A row asks for a missing permission or
 * opens the Android screen where it is given. Nothing here is required; each belongs to the features named.
 */
@Composable
internal fun PermissionsScreen(state: LabState, onBackgroundSetup: () -> Unit) {
    val context = LocalContext.current
    // Counted up when the app comes back from an Android settings screen or a permission dialog closes.
    var checked by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) checked++ }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        checked++
        // Android shows no dialog any more after a second refusal; the app's settings page still can.
        if (result.values.any { !it }) open(context, appSettings(context))
    }
    PageTitle(stringResource(R.string.permissions_title))

    // Read again on every count; the states themselves live in Android.
    val granted: (String) -> Boolean = remember(checked) {
        { name -> context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED }
    }
    CompanionSection(stringResource(R.string.permissions_connection)) {
        PermissionRow(
            R.string.permission_bluetooth,
            R.string.permission_bluetooth_purpose,
            remember(checked) { BluetoothPermissions.canScan(context) },
        ) { request.launch(BluetoothPermissions.scanPermissions()) }
        if (state.backgroundSupported) {
            PermissionRow(
                R.string.permission_background,
                R.string.permission_background_purpose,
                state.backgroundEnabled && state.backgroundAssociated,
                onClick = onBackgroundSetup,
            )
        }
        PermissionRow(
            R.string.permission_battery,
            R.string.permission_battery_purpose,
            remember(checked) {
                context.getSystemService(PowerManager::class.java)
                    ?.isIgnoringBatteryOptimizations(context.packageName) == true
            },
        ) { open(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
    CompanionSection(stringResource(R.string.permissions_access)) {
        PermissionRow(
            R.string.permission_notification_access,
            R.string.permission_notification_access_purpose,
            remember(checked) { NotificationAccess.granted(context) },
        ) { open(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        PermissionRow(
            R.string.permission_dnd,
            R.string.permission_dnd_purpose,
            remember(checked) {
                context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
            },
        ) { open(context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
        if (Build.VERSION.SDK_INT >= 31) {
            PermissionRow(
                R.string.permission_exact_alarms,
                R.string.permission_exact_alarms_purpose,
                remember(checked) {
                    context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
                },
            ) {
                open(
                    context,
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")),
                )
            }
        }
    }
    CompanionSection(stringResource(R.string.permissions_runtime)) {
        RUNTIME_PERMISSIONS.filter { Build.VERSION.SDK_INT >= it.sinceSdk }.forEach { permission ->
            PermissionRow(permission.title, permission.purpose, granted(permission.name)) {
                if (granted(permission.name)) {
                    open(context, appSettings(context))
                } else {
                    request.launch(arrayOf(permission.name))
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(title: Int, purpose: Int, allowed: Boolean, onClick: () -> Unit) {
    CompanionRow(
        stringResource(title),
        subtitle = stringResource(
            if (allowed) R.string.permission_allowed else R.string.permission_missing,
            stringResource(purpose),
        ),
        muted = !allowed,
        onClick = onClick,
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
    )
}

private fun appSettings(context: Context): Intent =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

private fun open(context: Context, intent: Intent) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.permission_screen_unavailable, Toast.LENGTH_SHORT).show()
    }
}

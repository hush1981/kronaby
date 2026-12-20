package io.github.jonassjoh.kronaby.android.ui.activity

import android.content.ActivityNotFoundException
import android.content.Intent
import android.health.connect.HealthConnectManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.health.AndroidHealthSteps
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle

@Composable
internal fun HealthStepsScreen(model: WatchRuntime) {
    val activity by model.activity.state.collectAsStateWithLifecycle()
    val state by model.healthSteps.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun openManage() {
        if (Build.VERSION.SDK_INT < 34) return
        // Android 17 keeps the per-app page to the system (SecurityException); Health Connect's own page stays open.
        val pages = listOf(
            Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS)
                .putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName),
            Intent(HEALTH_CONNECT_HOME_ACTION),
        )
        for (page in pages) {
            try {
                context.startActivity(page)
                return
            } catch (_: ActivityNotFoundException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
        }
        Toast.makeText(context, R.string.health_unavailable, Toast.LENGTH_SHORT).show()
    }
    // Android 17's permission dialog can crash for Health Connect; fall back to its access page when not granted.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (!model.healthAccess.permitted()) {
            Toast.makeText(context, R.string.health_grant_manually, Toast.LENGTH_LONG).show()
            openManage()
        }
    }
    PageTitle(stringResource(R.string.health_title))
    Text(stringResource(R.string.health_description))
    if (!model.healthAccess.available()) {
        Text(stringResource(R.string.health_unavailable))
        return
    }
    CompanionRow(stringResource(R.string.health_allow), onClick = {
        try {
            permission.launch(arrayOf(AndroidHealthSteps.WRITE_STEPS))
        } catch (_: RuntimeException) {
            Toast.makeText(context, R.string.health_unavailable, Toast.LENGTH_SHORT).show()
        }
    })
    CompanionRow(
        stringResource(R.string.health_manage),
        onClick = ::openManage,
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON) },
    )
    val snapshot = activity.observations.maxByOrNull { it.date }
    snapshot?.let { Text(stringResource(R.string.health_reading, it.date.toString(), it.count)) }
    CompanionRow(
        stringResource(R.string.health_export),
        enabled = state.selected && !state.busy,
        onClick = { model.healthSteps.export(snapshot) },
    )
    if (state.busy) Text(stringResource(R.string.health_sending))
    state.message?.let { Text(stringResource(it)) }
}

// Health Connect's main page; the platform SDK has no constant for it.
private const val HEALTH_CONNECT_HOME_ACTION = "android.health.connect.action.HEALTH_HOME_SETTINGS"

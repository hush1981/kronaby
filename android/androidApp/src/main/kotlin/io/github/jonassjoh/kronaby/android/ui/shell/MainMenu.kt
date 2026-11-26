package io.github.jonassjoh.kronaby.android.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionPage
import io.github.jonassjoh.kronaby.android.ui.designsystem.NavigationFont
import io.github.jonassjoh.kronaby.android.ui.designsystem.NavigationTitleStyle

private val MenuMuted = Color(0xFF9E978D)

@Composable
internal fun MainMenu(
    header: @Composable () -> Unit,
    onPushers: () -> Unit,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
    onWatchFace: () -> Unit,
    onAlarms: () -> Unit,
    onActivity: () -> Unit,
    onHelp: () -> Unit,
) {
    CompanionPage(header) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MenuBrand()
            Spacer(Modifier.height(48.dp))
            Column(
                Modifier.widthIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MenuLink(stringResource(R.string.menu_watch_face), onClick = onWatchFace)
                MenuLink(stringResource(R.string.menu_pushers), onClick = onPushers)
                MenuLink(stringResource(R.string.menu_notifications), onClick = onNotifications)
                MenuLink(stringResource(R.string.menu_alarms), onClick = onAlarms)
                MenuLink(stringResource(R.string.menu_activity), onClick = onActivity)
                MenuLink(stringResource(R.string.section_settings), onClick = onSettings)
                MenuLink(stringResource(R.string.help_title), onClick = onHelp)
            }
        }
    }
}

@Composable
private fun MenuBrand() {
    Text(
        stringResource(R.string.app_name).uppercase(),
        fontFamily = NavigationFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.5.sp,
        letterSpacing = 3.3.sp,
        color = MaterialTheme.colorScheme.outline,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        stringResource(R.string.menu_unofficial).uppercase(),
        fontFamily = NavigationFont,
        fontWeight = FontWeight.Light,
        fontSize = 9.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 2.375.sp,
        color = MenuMuted,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(14.dp))
    HorizontalDivider(Modifier.width(24.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
}

@Composable
private fun MenuLink(title: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, color = MaterialTheme.colorScheme.background) {
        Box(
            Modifier.fillMaxWidth().sizeIn(minHeight = 48.dp).padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                title.uppercase(),
                style = NavigationTitleStyle,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

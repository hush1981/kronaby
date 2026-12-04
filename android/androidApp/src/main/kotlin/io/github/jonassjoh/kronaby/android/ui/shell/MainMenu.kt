package io.github.jonassjoh.kronaby.android.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionPage
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.NavigationFont
import io.github.jonassjoh.kronaby.android.ui.designsystem.NavigationTitleStyle

@Composable
internal fun MainMenu(
    header: @Composable () -> Unit,
    onPushers: () -> Unit,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
    onWatchFace: () -> Unit,
    onAlarms: () -> Unit,
    onActivity: () -> Unit,
    preview: (@Composable () -> Unit)? = null,
    watchProfile: (@Composable () -> Unit)? = null,
) {
    CompanionPage(header) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MenuBrand()
            Spacer(Modifier.height(24.dp))
            preview?.invoke()
            watchProfile?.let {
                Spacer(Modifier.height(16.dp))
                it()
            }
            Spacer(Modifier.height(32.dp))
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
            }
        }
    }
}

/** The watch profile in use, and a menu to put another one (or none) in use. */
@Composable
internal fun WatchProfilePicker(names: List<String>, active: String?, enabled: Boolean, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expanded = true },
            enabled = enabled,
            color = MaterialTheme.colorScheme.background,
        ) {
            Row(
                Modifier.sizeIn(minHeight = 48.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(
                        R.string.menu_watch_profile,
                        active ?: stringResource(R.string.profiles_none),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CompanionIcon(CompanionSymbol.CHEVRON_DOWN)
            }
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            (names + listOf<String?>(null)).forEach { name ->
                DropdownMenuItem(
                    text = { Text(name ?: stringResource(R.string.profiles_none)) },
                    onClick = {
                        expanded = false
                        if (name != active) onSelect(name)
                    },
                )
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

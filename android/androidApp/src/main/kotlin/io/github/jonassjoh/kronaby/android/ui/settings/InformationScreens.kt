package io.github.jonassjoh.kronaby.android.ui.settings

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.watch.connectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun HelpScreen(
    state: LabState,
    onDiagnostics: () -> Unit,
    onPushers: () -> Unit,
    onWatchFace: () -> Unit,
    onNotifications: () -> Unit,
    onButtonTest: () -> Unit,
    onPrivacy: () -> Unit,
) {
    PageTitle(stringResource(R.string.help_title))
    InformationSection(R.string.help_connect_title, R.string.help_connect_body) {
        CompanionRow(connectionLabel(state.connection))
        CompanionRow(stringResource(R.string.diagnostics), onClick = onDiagnostics)
    }
    InformationSection(R.string.help_configure_title, R.string.help_configure_body) {
        CompanionRow(stringResource(R.string.menu_pushers), onClick = onPushers)
        CompanionRow(stringResource(R.string.menu_watch_face), onClick = onWatchFace)
    }
    InformationSection(R.string.help_notifications_title, R.string.help_notifications_body) {
        CompanionRow(stringResource(R.string.menu_notifications), onClick = onNotifications)
    }
    InformationSection(R.string.help_recovery_title, R.string.help_recovery_body) {
        CompanionRow(stringResource(R.string.button_test), onClick = onButtonTest)
    }
    InformationSection(R.string.help_support_title, R.string.help_support_body) {
        CompanionRow(stringResource(R.string.privacy_title), onClick = onPrivacy)
    }
}

@Composable
internal fun PrivacyScreen() {
    PageTitle(stringResource(R.string.privacy_title))
    InformationSection(R.string.privacy_local_title, R.string.privacy_local_body)
    InformationSection(R.string.privacy_permissions_title, R.string.privacy_permissions_body)
    InformationSection(R.string.privacy_network_title, R.string.privacy_network_body)
    InformationSection(R.string.privacy_diagnostics_title, R.string.privacy_diagnostics_body)
    InformationSection(R.string.privacy_delete_title, R.string.privacy_delete_body)
}

internal enum class NoticeDocument(val title: Int, val fileName: String) {
    ANDROIDX(R.string.notices_androidx, "androidx.txt"),
    KOTLIN(R.string.notices_kotlin, "kotlin.txt"),
    SQUARE(R.string.notices_square, "square.txt"),
    MESSAGEPACK(R.string.notices_msgpack, "msgpack.txt"),
    GUAVA(R.string.notices_guava, "guava.txt"),
    ANNOTATIONS(R.string.notices_annotations, "annotations.txt"),
    PUBLIC_SUFFIX(R.string.notices_public_suffix, "public-suffix.txt"),
    HANKEN_GROTESK(R.string.notices_hanken, "hanken-grotesk.txt"),
    NEWSREADER(R.string.notices_newsreader, "newsreader.txt"),
}

@Composable
internal fun LicencesScreen(onDocument: (NoticeDocument) -> Unit) {
    PageTitle(stringResource(R.string.notices_title))
    Text(stringResource(R.string.notices_intro), style = MaterialTheme.typography.bodyMedium)
    NoticeDocument.entries.forEach { document ->
        CompanionRow(stringResource(document.title), onClick = { onDocument(document) })
    }
}

@Composable
internal fun NoticeScreen(document: NoticeDocument) {
    PageTitle(stringResource(document.title))
    val context = LocalContext.current
    var content by remember(document) { mutableStateOf<String?>(null) }
    var failed by remember(document) { mutableStateOf(false) }
    LaunchedEffect(document) {
        val result = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("notices/${document.fileName}").bufferedReader().use { it.readText() } }
        }
        content = result.getOrNull()
        failed = result.isFailure
    }
    SelectionContainer {
        Text(
            content ?: stringResource(if (failed) R.string.notices_unavailable else R.string.notices_loading),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun InformationSection(title: Int, body: Int, links: @Composable () -> Unit = {}) {
    CompanionSection(stringResource(title)) {
        Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
        links()
    }
}

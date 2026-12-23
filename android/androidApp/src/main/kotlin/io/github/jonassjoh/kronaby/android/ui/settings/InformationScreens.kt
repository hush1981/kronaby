package io.github.jonassjoh.kronaby.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSection
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.watch.connectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PrivacyScreen() {
    PageTitle(stringResource(R.string.privacy_title))
    InformationSection(R.string.privacy_local_title, R.array.privacy_local_points)
    InformationSection(R.string.privacy_permissions_title, R.array.privacy_permissions_points)
    InformationSection(R.string.privacy_network_title, R.array.privacy_network_points)
    InformationSection(R.string.privacy_diagnostics_title, R.array.privacy_diagnostics_points)
    InformationSection(R.string.privacy_delete_title, R.array.privacy_delete_points)
}

internal enum class NoticeDocument(val title: Int, val fileName: String) {
    ANDROIDX(R.string.notices_androidx, "androidx.txt"),
    KOTLIN(R.string.notices_kotlin, "kotlin.txt"),
    SQUARE(R.string.notices_square, "square.txt"),
    MESSAGEPACK(R.string.notices_msgpack, "msgpack.txt"),
    GUAVA(R.string.notices_guava, "guava.txt"),
    RE2J(R.string.notices_re2j, "re-two-j.txt"),
    ANNOTATIONS(R.string.notices_annotations, "annotations.txt"),
    PUBLIC_SUFFIX(R.string.notices_public_suffix, "public-suffix.txt"),
    HANKEN_GROTESK(R.string.notices_hanken, "hanken-grotesk.txt"),
    NEWSREADER(R.string.notices_newsreader, "newsreader.txt"),
}

@Composable
internal fun LicencesScreen(onDocument: (NoticeDocument) -> Unit) {
    PageTitle(stringResource(R.string.notices_title))
    NoticeDocument.entries.forEach { document ->
        CompanionRow(stringResource(document.title), onClick = {
            onDocument(document)
        }, trailing = { CompanionIcon(CompanionSymbol.CHEVRON) })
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
private fun InformationSection(title: Int, points: Int) {
    CompanionSection(stringResource(title)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            stringArrayResource(points).forEach { point ->
                Row {
                    Text("•", Modifier.width(18.dp), style = MaterialTheme.typography.bodyMedium)
                    Text(point, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

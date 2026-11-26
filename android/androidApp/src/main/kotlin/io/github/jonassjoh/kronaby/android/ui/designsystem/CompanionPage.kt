package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Header and body share one scroll owner. Feature content never owns watch placement. */
@Composable
internal fun CompanionPage(header: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        header()
        Column(
            Modifier.fillMaxWidth().padding(CompanionStyle.pageInset),
            verticalArrangement = Arrangement.spacedBy(CompanionStyle.sectionGap),
            content = content,
        )
    }
}

/** Keep sections as siblings in the page so each receives the shared section gap. */
@Composable
internal fun CompanionSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SectionLabel(title)
        content()
    }
}

internal fun LazyListScope.pageItem(content: @Composable ColumnScope.() -> Unit) {
    item {
        Column(Modifier.fillMaxWidth().padding(horizontal = CompanionStyle.pageInset), content = content)
    }
}

internal fun <T> LazyListScope.pageItems(values: List<T>, key: (T) -> Any, content: @Composable (T) -> Unit) {
    items(values, key = key) { value ->
        Column(Modifier.fillMaxWidth().padding(horizontal = CompanionStyle.pageInset)) { content(value) }
    }
}

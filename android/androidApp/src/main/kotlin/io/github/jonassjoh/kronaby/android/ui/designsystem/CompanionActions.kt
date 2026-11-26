package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

@Composable
internal fun PageTitle(title: String) {
    Text(
        title.uppercase(),
        modifier = Modifier.fillMaxWidth().semantics { heading() },
        style = NavigationTitleStyle,
    )
}

@Composable
internal fun CompanionActionButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier) { Text(label) }
}

package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Fork: one bordered block per item (a dial, an app, a person), so settings of different items never run together. */
@Composable
internal fun OutlinedBlock(
    modifier: Modifier = Modifier,
    nested: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = if (nested) 4.dp else 8.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(if (nested) 8.dp else 12.dp))
            .padding(horizontal = if (nested) 12.dp else 16.dp, vertical = if (nested) 6.dp else 10.dp),
        content = content,
    )
}

/** A small bold heading inside a block. */
@Composable
internal fun BlockHeading(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

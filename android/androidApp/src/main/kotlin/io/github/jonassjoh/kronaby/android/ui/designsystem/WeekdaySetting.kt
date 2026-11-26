package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.format.TextStyle

/** ISO weekday bits shared by recurring schedule editors. */
@Composable
internal fun WeekdaySetting(mask: Int, enabled: Boolean = true, onChange: (Int) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { day ->
            val bit = 1 shl day.value
            val description = day.getDisplayName(TextStyle.FULL, locale)
            FilterChip(
                selected = mask and bit != 0,
                onClick = { onChange(mask xor bit) },
                enabled = enabled,
                label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                modifier = Modifier.semantics { contentDescription = description },
            )
        }
    }
}

package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.jonassjoh.kronaby.android.R

@Composable
fun NumberStepper(
    label: String,
    value: Int,
    range: IntRange,
    enabled: Boolean = true,
    description: String = label,
    step: Int = 1,
    onChange: (Int) -> Unit,
) {
    require(step > 0)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val decrease = stringResource(R.string.number_decrease, label)
            IconButton(
                onClick = { onChange((value.toLong() - step).coerceAtLeast(range.first.toLong()).toInt()) },
                enabled = enabled && value > range.first,
                modifier = Modifier.semantics { contentDescription = decrease },
            ) { CompanionIcon(CompanionSymbol.MINUS) }
            Text(value.toString(), style = MaterialTheme.typography.bodyMedium)
            val increase = stringResource(R.string.number_increase, label)
            IconButton(
                onClick = { onChange((value.toLong() + step).coerceAtMost(range.last.toLong()).toInt()) },
                enabled = enabled && value < range.last,
                modifier = Modifier.semantics { contentDescription = increase },
            ) { CompanionIcon(CompanionSymbol.PLUS) }
        }
    }
}

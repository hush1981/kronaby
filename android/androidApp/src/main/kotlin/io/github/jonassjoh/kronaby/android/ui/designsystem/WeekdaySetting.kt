package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import java.time.DayOfWeek

/** ISO weekday bits shared by recurring schedule editors. */
@Composable
internal fun WeekdaySetting(mask: Int, enabled: Boolean = true, onChange: (Int) -> Unit) {
    // Seven equal-width chips keep the whole week on one line on a normal phone width.
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEach { day ->
            val bit = 1 shl day.value
            val description = stringResource(day.fullName)
            DayChip(
                label = stringResource(day.shortName),
                description = description,
                selected = mask and bit != 0,
                enabled = enabled,
                onChange = { onChange(mask xor bit) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Selected days are filled in the theme's ink colour; unselected days are outlined. */
@Composable
private fun DayChip(
    label: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val alpha = if (enabled) 1f else DISABLED_ALPHA
    Surface(
        checked = selected,
        onCheckedChange = onChange,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) colors.primary.copy(alpha = alpha) else Color.Transparent,
        contentColor = if (selected) colors.onPrimary else colors.onSurface.copy(alpha = alpha),
        border = if (selected) null else BorderStroke(1.dp, colors.outline.copy(alpha = alpha)),
        modifier = modifier.semantics { contentDescription = description },
    ) {
        Box(Modifier.heightIn(min = 36.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        }
    }
}

private const val DISABLED_ALPHA = 0.38f

// Day names come from app resources, so they match the app's language rather than the phone's locale.
@get:StringRes
private val DayOfWeek.shortName: Int
    get() = when (this) {
        DayOfWeek.MONDAY -> R.string.weekday_mon
        DayOfWeek.TUESDAY -> R.string.weekday_tue
        DayOfWeek.WEDNESDAY -> R.string.weekday_wed
        DayOfWeek.THURSDAY -> R.string.weekday_thu
        DayOfWeek.FRIDAY -> R.string.weekday_fri
        DayOfWeek.SATURDAY -> R.string.weekday_sat
        DayOfWeek.SUNDAY -> R.string.weekday_sun
    }

@get:StringRes
private val DayOfWeek.fullName: Int
    get() = when (this) {
        DayOfWeek.MONDAY -> R.string.weekday_monday
        DayOfWeek.TUESDAY -> R.string.weekday_tuesday
        DayOfWeek.WEDNESDAY -> R.string.weekday_wednesday
        DayOfWeek.THURSDAY -> R.string.weekday_thursday
        DayOfWeek.FRIDAY -> R.string.weekday_friday
        DayOfWeek.SATURDAY -> R.string.weekday_saturday
        DayOfWeek.SUNDAY -> R.string.weekday_sunday
    }

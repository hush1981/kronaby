package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import java.time.DayOfWeek

/** ISO weekday bits shared by recurring schedule editors. */
@Composable
internal fun WeekdaySetting(mask: Int, enabled: Boolean = true, onChange: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { day ->
            val bit = 1 shl day.value
            val description = stringResource(day.fullName)
            FilterChip(
                selected = mask and bit != 0,
                onClick = { onChange(mask xor bit) },
                enabled = enabled,
                label = { Text(stringResource(day.shortName)) },
                modifier = Modifier.semantics { contentDescription = description },
            )
        }
    }
}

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

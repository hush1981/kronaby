package io.github.jonassjoh.kronaby.android.ui.designsystem

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import java.util.Calendar

/** A shared local-time setting using Android's accessible, locale-aware picker. */
@Composable
internal fun TimeSetting(title: String, minuteOfDay: Int, enabled: Boolean = true, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
        set(Calendar.MINUTE, minuteOfDay % 60)
    }
    CompanionRow(
        title,
        subtitle = DateFormat.getTimeFormat(context).format(time.time),
        enabled = enabled,
        onClick = {
            TimePickerDialog(
                context,
                { _, hour, minute -> onChange(hour * 60 + minute) },
                minuteOfDay / 60,
                minuteOfDay % 60,
                DateFormat.is24HourFormat(context),
            ).show()
        },
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON_DOWN) },
    )
}

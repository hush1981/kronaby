package io.github.jonassjoh.kronaby.android.ui.designsystem

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import io.github.jonassjoh.kronaby.android.R

/** Fork: a long press puts [text] on the clipboard (model, firmware). Nothing happens for a null text. */
@Composable
internal fun Modifier.copyOnLongPress(text: String?): Modifier {
    if (text.isNullOrBlank()) return this
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    return pointerInput(text) {
        detectTapGestures(onLongPress = {
            val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return@detectTapGestures
            clipboard.setPrimaryClip(ClipData.newPlainText(text, text))
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            // Android 13+ shows its own confirmation.
            if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
        })
    }
}

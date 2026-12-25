package io.github.jonassjoh.kronaby.android.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.jonassjoh.kronaby.android.dial.DialState
import io.github.jonassjoh.kronaby.android.dial.previewHands
import io.github.jonassjoh.kronaby.android.ui.dial.contentLabel
import io.github.jonassjoh.kronaby.android.ui.watch.DialWeight
import io.github.jonassjoh.kronaby.android.ui.watch.dialHands
import io.github.jonassjoh.kronaby.android.ui.watch.dialMarks
import kotlinx.coroutines.delay
import java.time.Instant

/**
 * A digital twin of the watch on the home screen. Main hands follow the time; subdials show what this app
 * last wrote (remote hands, kept per watch) or what the watch computes itself (weekday, date, time, world time).
 */
@Composable
internal fun WatchPreview(face: DialState, title: String, status: String) {
    var now by remember { mutableStateOf(Instant.now()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // Only while the screen is in front, and exactly on each full minute, when the watch's own hands move.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = Instant.now()
                delay(MILLIS_PER_MINUTE - now.toEpochMilli() % MILLIS_PER_MINUTE + TICK_MARGIN_MILLIS)
            }
        }
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.outline
    val faces = face.shown.faces.takeIf { it > 0 } ?: DEFAULT_FACES
    val dials = face.configuration.dials
    Column(Modifier.widthIn(max = 280.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
            dialMarks(faces, DialWeight.LARGE, ink, faint)
            val hands = List(faces.coerceAtMost(DEFAULT_FACES)) { face.previewHands(it, now) }
            dialHands(faces, DialWeight.LARGE, hands, ink, accent)
        }
        Spacer(Modifier.height(8.dp))
        if (faces > 1) {
            Row(Modifier.fillMaxWidth()) {
                listOf(2, 1).filter { it < faces }.forEach { index ->
                    val label = dials.getOrNull(index)?.content?.let { contentLabel(it) }.orEmpty()
                    val preview = face.previews.getOrNull(index)?.let { " · $it" }.orEmpty()
                    Text(
                        label + preview,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(status, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

// Main dial plus two subdials; assumed until the watch has reported its own layout once.
private const val DEFAULT_FACES = 3
private const val MILLIS_PER_MINUTE = 60_000L
private const val TICK_MARGIN_MILLIS = 50L

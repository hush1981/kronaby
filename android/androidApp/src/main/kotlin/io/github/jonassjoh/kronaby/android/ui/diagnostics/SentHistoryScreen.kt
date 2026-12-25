package io.github.jonassjoh.kronaby.android.ui.diagnostics

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.app.WatchRuntime
import io.github.jonassjoh.kronaby.android.diagnostics.SentHistory
import io.github.jonassjoh.kronaby.android.dial.DialClock
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionStyle
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.android.ui.designsystem.PageTitle
import io.github.jonassjoh.kronaby.android.ui.designsystem.pageItem
import io.github.jonassjoh.kronaby.android.ui.designsystem.pageItems
import io.github.jonassjoh.kronaby.android.ui.dial.DialChoice
import io.github.jonassjoh.kronaby.android.ui.watch.DialWeight
import io.github.jonassjoh.kronaby.core.connection.SendSource
import io.github.jonassjoh.kronaby.core.dial.DialWriter
import io.github.jonassjoh.kronaby.core.history.SentEntry
import io.github.jonassjoh.kronaby.core.history.SentKind
import io.github.jonassjoh.kronaby.core.history.SentSubject
import io.github.jonassjoh.kronaby.core.history.collapsed
import io.github.jonassjoh.kronaby.core.history.sentEntries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

/** One day as the page shows it, the newest entries first. */
internal class SentDay(
    val date: LocalDate,
    private val all: List<SentEntry>,
    private val byKind: Map<SentKind, List<SentEntry>>,
    val appLabels: Map<String, String>,
) {
    /** The entries of one kind, or everything. Another kind in between ends a run only where it is shown too. */
    fun entries(kind: SentKind?): List<SentEntry> = if (kind == null) all else byKind[kind].orEmpty()
}

/** Reads a day and works out what to show of it. A day can hold thousands of commands, so not on the main thread. */
private class SentDayLoader(context: Context, private val history: SentHistory, private val address: String) {
    private val packages = context.packageManager
    private val labels = ConcurrentHashMap<String, String>()

    suspend fun load(daysBack: Int): SentDay {
        val date = history.today().minusDays(daysBack.toLong())
        val records = history.day(address, date)
        return withContext(Dispatchers.Default) {
            val entries = sentEntries(records)
            val apps = entries.mapNotNull { entry ->
                entry.reason?.takeIf { it.source in APP_SOURCES }?.detail
            }.toSet()
            SentDay(
                date,
                entries.collapsed().asReversed(),
                SentKind.entries.associateWith { kind ->
                    entries.filter { it.kind == kind }.collapsed().asReversed()
                },
                apps.associateWith(::label),
            )
        }
    }

    private fun label(packageName: String): String = labels.getOrPut(packageName) {
        try {
            packages.getApplicationLabel(packages.getApplicationInfo(packageName, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }
}

/**
 * Everything this app sent to the watch, day by day: hands on a dial, vibrations as pulses over time, and the rest
 * by name, each with what made the app send it.
 */
@Composable
internal fun SentHistoryScreen(model: WatchRuntime, address: String?, header: @Composable () -> Unit) {
    val context = LocalContext.current
    val history = model.sentHistory
    var daysBack by rememberSaveable { mutableIntStateOf(0) }
    var kind by rememberSaveable { mutableStateOf<SentKind?>(null) }
    var expanded by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var day by remember(address) { mutableStateOf<SentDay?>(null) }
    val loader = remember(address) { address?.let { SentDayLoader(context, history, it) } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(loader, daysBack) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // More can be sent while the page is open, with a stopwatch every second; a look now and then is enough.
            history.revision.collect {
                day = loader?.load(daysBack)
                delay(RELOAD_MILLIS)
            }
        }
    }

    val face by model.watchFace.state.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()
    val watch = remember(face.shown.faces, face.shown.twentyFourHourDials, face.configuration, zone) {
        DrawnWatch(
            face.shown.faces.takeIf { it > 0 } ?: DialWriter.MAX_FACES,
            face.shown.twentyFourHourDials,
            DialClock.watchZone(face.configuration, zone),
        )
    }
    val times = remember(context, LocalConfiguration.current) { SentTimes(context) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val shown = day
    val entries = shown?.entries(kind).orEmpty()

    LazyColumn(
        Modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(bottom = CompanionStyle.pageInset),
    ) {
        item(key = "watch-header") { header() }
        pageItem {
            Column(Modifier.padding(top = CompanionStyle.pageInset, bottom = 12.dp)) {
                PageTitle(stringResource(R.string.sent_history_title))
            }
            Text(stringResource(R.string.sent_history_intro), style = MaterialTheme.typography.bodySmall)
            DialChoice(
                stringResource(R.string.sent_day),
                daysBack,
                (0 until SentHistory.KEEP_DAYS).toList(),
                { dayLabel(history.today(), it) },
                enabled = true,
            ) {
                daysBack = it
                expanded = emptyList()
            }
            if (shown != null) {
                SentDayStrip(shown, zone, System.currentTimeMillis()) { lane, atMillis, reachMillis ->
                    // A list of one kind changes to the kind that was tapped.
                    val listed = if (kind == null) null else lane
                    val list = shown.entries(listed)
                    entryNear(list.filter { it.kind == lane }, atMillis, reachMillis)?.let { entry ->
                        kind = listed
                        expanded = listOf(entry.position)
                        scope.launch { listState.animateScrollToItem(LEADING_ITEMS + list.indexOf(entry)) }
                    }
                }
            }
            DialChoice(
                stringResource(R.string.sent_show),
                kind,
                listOf(null) + SentKind.entries,
                { chosen -> chosen?.let { kindLabel(it) } ?: stringResource(R.string.sent_everything) },
                enabled = true,
            ) { kind = it }
        }
        if (entries.isEmpty() && (shown != null || address == null)) {
            pageItem { Text(stringResource(R.string.sent_nothing), Modifier.padding(vertical = 16.dp)) }
        }
        pageItems(entries, key = { "${shown?.date} ${it.position}" }) { entry ->
            val open = entry.position in expanded
            EntryRow(entry, open, watch, times, model.modules, shown?.appLabels.orEmpty()) {
                expanded = if (open) expanded - entry.position else expanded + entry.position
            }
        }
        if (address != null) pageItem { DeleteRow { history.clear(address) } }
    }
}

@Composable
private fun dayLabel(today: LocalDate, daysBack: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateTimeFormatter.ofPattern("EEE d MMM", locale) }
    return when (daysBack) {
        0 -> stringResource(R.string.sent_today)
        1 -> stringResource(R.string.sent_yesterday)
        else -> format.format(today.minusDays(daysBack.toLong()))
    }
}

@Composable
private fun EntryRow(
    entry: SentEntry,
    open: Boolean,
    watch: DrawnWatch,
    times: SentTimes,
    modules: List<WatchModule>,
    appLabels: Map<String, String>,
    onToggle: () -> Unit,
) {
    val time = times.time(entry.atMillis)
    val run = entry.times > 1
    CompanionRow(
        entryTitle(entry, times),
        subtitle = listOfNotNull(
            if (run) "$time – ${times.time(entry.lastMillis)}" else time,
            "${entry.times}×".takeIf { run },
            triggerText(entry.reason, modules, appLabels),
        ).joinToString(" · "),
        onClick = onToggle,
        leading = { SentThumbnail(entry, watch) },
        divider = !open,
        trailing = {
            if (entry.failed) {
                Text(
                    stringResource(R.string.sent_not_confirmed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            CompanionIcon(if (open) CompanionSymbol.CLOSE else CompanionSymbol.CHEVRON_DOWN)
        },
    )
    if (open) {
        EntryDetails(entry, watch, times)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    }
}

@Composable
private fun EntryDetails(entry: SentEntry, watch: DrawnWatch, times: SentTimes) {
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (entry.subject) {
            SentSubject.FACES -> {
                SentDial(entry, watch, DialWeight.MEDIUM, Modifier.size(168.dp))
                BeforeAfterLegend()
                faceLines(entry, watch).forEach { DetailText(it) }
            }

            SentSubject.VIBRATION -> PulseDetails(entry, times)

            else -> Unit
        }
        if (entry.times > 1) {
            DetailText(stringResource(R.string.sent_longest_interval, durationText(entry.longestGapMillis)))
        }
        RawCommands(entry, times)
    }
}

/** The commands themselves, a few at first. */
@Composable
private fun RawCommands(entry: SentEntry, times: SentTimes) {
    val commands = remember(entry) { entry.commands }
    var all by rememberSaveable { mutableStateOf(false) }
    val lines = rawLines(
        commands,
        if (all) ALL_COMMANDS else FEW_COMMANDS,
        stringResource(R.string.sent_not_confirmed),
        times::exactly,
    )
    SelectionContainer(Modifier.fillMaxWidth()) {
        Text(
            lines.joinToString("\n"),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    if (commands.size > FEW_COMMANDS && !all) {
        TextButton(onClick = { all = true }) { Text(stringResource(R.string.sent_all_commands, commands.size)) }
    }
}

/** The pulses on their real time scale. */
@Composable
private fun PulseDetails(entry: SentEntry, times: SentTimes) {
    val spans = remember(entry) { entry.pulseSpans }
    val seconds = (spans.lastOrNull()?.untilMillis ?: 0) / MILLIS_PER_SECOND
    Column(Modifier.fillMaxWidth()) {
        PulseTimeline(spans, 28.dp, Modifier.fillMaxWidth().height(40.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0", style = MaterialTheme.typography.labelSmall)
            Text(String.format(times.locale, "%.2f s", seconds), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DetailText(text: String) {
    Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun DeleteRow(onDelete: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    CompanionRow(stringResource(R.string.sent_delete), onClick = { asking = true }, divider = false)
    if (!asking) return
    AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.sent_delete)) },
        text = { Text(stringResource(R.string.sent_delete_body)) },
        confirmButton = {
            TextButton(onClick = {
                asking = false
                onDelete()
            }) { Text(stringResource(R.string.sent_delete_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = { asking = false }) { Text(stringResource(R.string.saved_watches_cancel)) }
        },
    )
}

private val APP_SOURCES =
    setOf(SendSource.NOTIFICATION, SendSource.NOTIFICATION_REMINDER, SendSource.NOTIFICATION_TEST)

// The watch header and the page's own controls stand above the entries.
private const val LEADING_ITEMS = 2
private const val RELOAD_MILLIS = 2_000L
private const val FEW_COMMANDS = 6

// More lines would be higher than a single text may get.
private const val ALL_COMMANDS = 1_000
private const val MILLIS_PER_SECOND = 1000.0

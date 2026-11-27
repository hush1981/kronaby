package io.github.jonassjoh.kronaby.android.modules.transit

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.jonassjoh.kronaby.android.R
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionIcon
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionRow
import io.github.jonassjoh.kronaby.android.ui.designsystem.CompanionSymbol
import io.github.jonassjoh.kronaby.core.actions.TransitStop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
internal fun StopSetting(
    title: String,
    selectedId: String,
    selectedName: String,
    stops: List<TransitStop>,
    editable: Boolean,
    search: suspend (String) -> List<TransitStop>,
    onSelect: (TransitStop) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(stops) }
    var searching by remember { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(query, open, stops) {
        if (!open) return@LaunchedEffect
        if (query.trim().length < 2) {
            results = stops
            searching = false
            return@LaunchedEffect
        }
        results = emptyList()
        searching = true
        delay(300)
        try {
            results = search(query.trim())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Toast.makeText(context, R.string.transit_stations_failed, Toast.LENGTH_SHORT).show()
        } finally {
            searching = false
        }
    }
    CompanionRow(
        title,
        subtitle = selectedName.takeIf { selectedId.isNotEmpty() }
            ?: stringResource(R.string.transit_select_station),
        enabled = editable,
        onClick = {
            query = ""
            open = true
        },
        trailing = { CompanionIcon(CompanionSymbol.CHEVRON_DOWN) },
    )
    if (open && editable) {
        AlertDialog(onDismissRequest = { open = false }, title = { Text(title) }, text = {
            Column {
                OutlinedTextField(
                    query,
                    { query = it.take(100) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.transit_search_station)) },
                )
                if (searching) Text(stringResource(R.string.transit_loading_stations))
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(results, key = { it.id }) { stop ->
                        TextButton(onClick = {
                            onSelect(stop)
                            open = false
                        }) { Text(stop.displayName) }
                    }
                }
            }
        }, confirmButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(R.string.dial_close)) }
        })
    }
}

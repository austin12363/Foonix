package org.foonix.feature.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.foonix.core.model.AutoPlaylist
import org.foonix.core.model.Track
import org.foonix.core.scripting.QueryEvaluator

private val QueryHelpers = listOf(
    "artist HAS ",
    "genre HAS ",
    "codec IS FLAC",
    "rating >= 4",
    "playcount > 0",
    "year >= 2020",
    "DURING LAST 30 DAYS",
    "AND",
    "OR",
    "NOT",
    "PRESENT",
    "MISSING",
)

@Composable
fun AutoPlaylistEditorDialog(
    libraryTracks: List<Track>,
    initial: AutoPlaylist? = null,
    onSave: (AutoPlaylist) -> Unit,
    onDismiss: () -> Unit,
    queryEvaluator: QueryEvaluator = remember { QueryEvaluator() },
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var query by remember(initial) { mutableStateOf(initial?.query.orEmpty()) }
    var sortQuery by remember(initial) { mutableStateOf(initial?.sortQuery.orEmpty()) }
    var limitText by remember(initial) { mutableStateOf(initial?.limit?.toString().orEmpty()) }
    var forceSorted by remember(initial) { mutableStateOf(initial?.forceSorted ?: true) }
    var showSyntaxHelp by remember { mutableStateOf(false) }

    val fullQuery = remember(query, sortQuery, limitText) {
        buildString {
            append(query.trim())
            if (sortQuery.isNotBlank() && !query.contains("SORT BY", ignoreCase = true)) {
                append(" SORT BY ").append(sortQuery.trim())
            }
            val lim = limitText.trim().toIntOrNull()
            if (lim != null && lim > 0 && !query.contains("LIMIT", ignoreCase = true)) {
                append(" LIMIT ").append(lim)
            }
        }.trim()
    }

    val matchPreview = remember(fullQuery, libraryTracks) {
        if (fullQuery.isBlank()) {
            Result.success(libraryTracks.size)
        } else {
            runCatching { queryEvaluator.evaluate(fullQuery, libraryTracks).size }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Autoplaylist" else "Edit Autoplaylist") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    placeholder = { Text("High-Res Favorites") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Fooyin Query") },
                    placeholder = { Text("codec IS FLAC AND rating >= 4") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(QueryHelpers) { token ->
                        AssistChip(
                            onClick = {
                                query = if (query.isBlank() || query.endsWith(" ")) {
                                    "$query$token"
                                } else {
                                    "$query $token"
                                }
                            },
                            label = { Text(token, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sortQuery,
                        onValueChange = { sortQuery = it },
                        label = { Text("SORT BY") },
                        placeholder = { Text("%artist% ASC") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("LIMIT") },
                        placeholder = { Text("100") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Force Sorted", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = forceSorted, onCheckedChange = { forceSorted = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val statusText = matchPreview.fold(
                        onSuccess = { "$it matching tracks" },
                        onFailure = { "Invalid query: ${it.message}" },
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (matchPreview.isSuccess) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    FilterChip(
                        selected = showSyntaxHelp,
                        onClick = { showSyntaxHelp = !showSyntaxHelp },
                        label = { Text("Syntax") },
                    )
                }

                if (showSyntaxHelp) {
                    Text(
                        text = "Operators: HAS, IS, =, !=, >, >=, <, <=, BEFORE, AFTER, DURING, PRESENT, MISSING\n" +
                            "Boolean: AND, OR, NOT, parentheses ( )\n" +
                            "Clauses: SORT BY %field% ASC|DESC, LIMIT N",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && matchPreview.isSuccess,
                onClick = {
                    onSave(
                        AutoPlaylist(
                            playlistId = initial?.playlistId ?: 0L,
                            name = name.trim(),
                            query = query.trim(),
                            sortQuery = sortQuery.trim(),
                            limit = limitText.toIntOrNull()?.takeIf { it > 0 },
                            forceSorted = forceSorted,
                            lastEvaluatedMs = System.currentTimeMillis(),
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

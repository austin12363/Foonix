package org.foonix.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.Track
import org.foonix.core.scripting.TitleFormatter

data class FilterColumnSpec(
    val id: String,
    val title: String,
    val script: String,
)

private val DefaultFilterColumns = listOf(
    FilterColumnSpec("genre", "Genre", "%genre%"),
    FilterColumnSpec("artist", "Artist", "%album artist%"),
    FilterColumnSpec("album", "Album", "%album%"),
)

@Composable
fun FilterPanelsScreen(
    tracks: List<Track>,
    onPlayTracks: (List<Track>, Int) -> Unit,
    modifier: Modifier = Modifier,
    initialColumns: List<FilterColumnSpec> = DefaultFilterColumns,
    titleFormatter: TitleFormatter = remember { TitleFormatter() },
) {
    val columns = remember { mutableStateListOf<FilterColumnSpec>().apply { addAll(initialColumns) } }
    val selections = remember { mutableStateMapOf<String, String>() }
    var showAddDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newScript by remember { mutableStateOf("%date%") }

    // Precompute cascading filtered tracks per column
    val stageTracks = remember(tracks, columns.toList(), selections.toMap()) {
        val stages = mutableListOf<List<Track>>()
        var current = tracks
        columns.forEach { col ->
            stages.add(current)
            val sel = selections[col.id]
            if (!sel.isNullOrEmpty()) {
                current = current.filter { t ->
                    titleFormatter.format(col.script, t).ifBlank { "(Unknown)" } == sel
                }
            }
        }
        stages.add(current)
        stages
    }

    val matchingTracks = stageTracks.lastOrNull().orEmpty()

    Surface(modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Filters • ${matchingTracks.size} tracks",
                    style = MaterialTheme.typography.titleSmall,
                )
                Row {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add column")
                    }
                    IconButton(onClick = { selections.clear() }) {
                        Icon(Icons.Default.ClearAll, contentDescription = "Clear filters")
                    }
                }
            }
            HorizontalDivider()

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val totalCols = columns.size + 1
                val useEqualWidth = maxWidth >= (totalCols * 180).dp
                val scrollModifier = if (useEqualWidth) Modifier else Modifier.horizontalScroll(rememberScrollState())
                val colWidth = if (useEqualWidth) maxWidth / totalCols else 196.dp

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(scrollModifier),
                ) {
                    columns.forEachIndexed { colIndex, col ->
                        val options = remember(stageTracks, colIndex, col.script) {
                            stageTracks[colIndex]
                                .map { titleFormatter.format(col.script, it).ifBlank { "(Unknown)" } }
                                .groupingBy { it }
                                .eachCount()
                                .entries
                                .sortedBy { it.key.lowercase() }
                        }
                        val activeSel = selections[col.id]

                        Column(
                            modifier = Modifier
                                .width(colWidth)
                                .fillMaxHeight(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = col.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (columns.size > 1) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove ${col.title}",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable {
                                                selections.remove(col.id)
                                                columns.removeAt(colIndex)
                                            },
                                    )
                                }
                            }
                            HorizontalDivider()
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                item {
                                    FilterItemRow(
                                        label = "All (${stageTracks[colIndex].size})",
                                        count = null,
                                        selected = activeSel == null,
                                        onClick = {
                                            for (j in colIndex until columns.size) {
                                                selections.remove(columns[j].id)
                                            }
                                        },
                                    )
                                }
                                items(options, key = { it.key }) { (value, count) ->
                                    FilterItemRow(
                                        label = value,
                                        count = count,
                                        selected = activeSel == value,
                                        onClick = {
                                            if (activeSel == value) {
                                                selections.remove(col.id)
                                            } else {
                                                selections[col.id] = value
                                            }
                                            for (j in colIndex + 1 until columns.size) {
                                                selections.remove(columns[j].id)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                        VerticalDivider()
                    }

                    // Tracks column
                    Column(
                        modifier = Modifier
                            .width(if (useEqualWidth) colWidth else 240.dp)
                            .fillMaxHeight(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Tracks (${matchingTracks.size})", style = MaterialTheme.typography.labelLarge)
                            if (matchingTracks.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = "Play filtered",
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { onPlayTracks(matchingTracks, 0) },
                                )
                            }
                        }
                        HorizontalDivider()
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(matchingTracks, key = { i, t -> "${t.uniqueKey}_$i" }) { index, track ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlayTracks(matchingTracks, index) }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = titleFormatter.format("[%track%. ]%title%", track)
                                            .ifBlank { track.fileName },
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = titleFormatter.format("%artist%[ • %album%]", track),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add Filter Column") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Column Title") },
                        placeholder = { Text("Year / Codec / Composer") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = newScript,
                        onValueChange = { newScript = it },
                        label = { Text("Fooyin Field Script") },
                        placeholder = { Text("%date% or %codec%") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val label = newTitle.trim().ifBlank { newScript.trim() }
                    val script = newScript.trim()
                    if (script.isNotEmpty()) {
                        columns.add(
                            FilterColumnSpec(
                                id = "${label.lowercase()}_${columns.size}",
                                title = label,
                                script = script,
                            ),
                        )
                    }
                    newTitle = ""
                    showAddDialog = false
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun FilterItemRow(
    label: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = fg,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (count != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = 0.72f),
                )
            }
        }
    }
    Spacer(Modifier.height(0.dp))
}

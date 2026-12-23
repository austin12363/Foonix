package org.foonix.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.Track
import org.foonix.core.scripting.TitleFormatter

data class TreeScriptPreset(
    val id: String,
    val label: String,
    val script: String,
)

private val DefaultTreePresets = listOf(
    TreeScriptPreset("artist_album", "Artist / Album", "%album artist%|%album%[ (%date%)]|[%track%. ]%title%"),
    TreeScriptPreset("genre_artist", "Genre / Artist", "%genre%|%album artist%|%album%|%title%"),
    TreeScriptPreset("date_album", "Year / Album", "%date%|%album artist% - %album%|%title%"),
    TreeScriptPreset("folder", "Folder", "%directoryname%|%filename%"),
)

private class TreeBranch(
    val key: String,
    val label: String,
    val depth: Int,
    val children: MutableMap<String, TreeBranch> = linkedMapOf(),
    val tracks: MutableList<Track> = mutableListOf(),
)

private data class VisibleTreeRow(
    val key: String,
    val label: String,
    val depth: Int,
    val isLeaf: Boolean,
    val trackCount: Int,
    val tracks: List<Track>,
    val expanded: Boolean,
)

@Composable
fun LibraryTreeScreen(
    tracks: List<Track>,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onEnqueueTracks: (List<Track>) -> Unit = {},
    modifier: Modifier = Modifier,
    initialScript: String = DefaultTreePresets.first().script,
    titleFormatter: TitleFormatter = remember { TitleFormatter() },
) {
    var activeScript by remember(initialScript) { mutableStateOf(initialScript) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var customDraft by remember { mutableStateOf(activeScript) }
    val expandedMap = remember(activeScript) { mutableStateMapOf<String, Boolean>() }

    val root = remember(tracks, activeScript) {
        val levelScripts = activeScript.split('|').map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf("%album artist%", "%album%", "%title%") }
        val r = TreeBranch(key = "root", label = "All Music", depth = -1)
        tracks.forEach { track ->
            var cursor = r
            r.tracks.add(track)
            levelScripts.forEachIndexed { idx, script ->
                val raw = titleFormatter.format(script, track).ifBlank { "(Unknown)" }
                val nodeKey = "${cursor.key}/$raw"
                val child = cursor.children.getOrPut(raw) {
                    TreeBranch(key = nodeKey, label = raw, depth = idx)
                }
                child.tracks.add(track)
                cursor = child
            }
        }
        r
    }

    val visibleRows = remember(root, expandedMap.toMap()) {
        buildList {
            fun walk(branch: TreeBranch) {
                branch.children.values
                    .sortedBy { it.label.lowercase() }
                    .forEach { child ->
                        val isLeaf = child.children.isEmpty()
                        val expanded = expandedMap[child.key] ?: false
                        add(
                            VisibleTreeRow(
                                key = child.key,
                                label = child.label,
                                depth = child.depth,
                                isLeaf = isLeaf,
                                trackCount = child.tracks.size,
                                tracks = child.tracks,
                                expanded = expanded,
                            ),
                        )
                        if (!isLeaf && expanded) {
                            walk(child)
                        }
                    }
            }
            walk(root)
        }
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(DefaultTreePresets, key = { it.id }) { preset ->
                        FilterChip(
                            selected = activeScript == preset.script,
                            onClick = { activeScript = preset.script },
                            label = { Text(preset.label) },
                        )
                    }
                    item {
                        FilterChip(
                            selected = DefaultTreePresets.none { it.script == activeScript },
                            onClick = {
                                customDraft = activeScript
                                showCustomDialog = true
                            },
                            label = { Text("Custom") },
                        )
                    }
                }
                IconButton(onClick = {
                    fun expandAll(b: TreeBranch) {
                        b.children.values.forEach {
                            if (it.children.isNotEmpty()) {
                                expandedMap[it.key] = true
                                expandAll(it)
                            }
                        }
                    }
                    expandAll(root)
                }) {
                    Icon(Icons.Default.UnfoldMore, contentDescription = "Expand all")
                }
                IconButton(onClick = { expandedMap.clear() }) {
                    Icon(Icons.Default.UnfoldLess, contentDescription = "Collapse all")
                }
            }
            HorizontalDivider()

            if (visibleRows.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "No library tracks found",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(visibleRows, key = { it.key }) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (row.isLeaf) {
                                        onPlayTracks(row.tracks, 0)
                                    } else {
                                        expandedMap[row.key] = !row.expanded
                                    }
                                }
                                .padding(
                                    start = (12 + row.depth * 18).dp,
                                    end = 8.dp,
                                    top = 6.dp,
                                    bottom = 6.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = when {
                                    row.isLeaf -> Icons.Default.MusicNote
                                    row.expanded -> Icons.Default.ExpandMore
                                    else -> Icons.Default.ChevronRight
                                },
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = if (row.isLeaf) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = row.label,
                                modifier = Modifier.weight(1f),
                                style = if (row.depth == 0) {
                                    MaterialTheme.typography.bodyLarge
                                } else {
                                    MaterialTheme.typography.bodyMedium
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!row.isLeaf) {
                                Text(
                                    text = "${row.trackCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }
                            IconButton(
                                onClick = { onPlayTracks(row.tracks, 0) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = "Play",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onEnqueueTracks(row.tracks) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Default.QueueMusic,
                                    contentDescription = "Queue",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text("Custom Tree Script") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Separate hierarchy levels with `|`. Example: %genre%|%album artist%|%album%|%title%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = customDraft,
                        onValueChange = { customDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Fooyin Title Script") },
                        singleLine = false,
                        maxLines = 3,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (customDraft.isNotBlank()) activeScript = customDraft.trim()
                    showCustomDialog = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) { Text("Cancel") }
            },
        )
    }
}

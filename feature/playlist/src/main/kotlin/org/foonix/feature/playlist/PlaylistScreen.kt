package org.foonix.feature.playlist

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.ImportExport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.Playlist
import org.foonix.core.model.SortOrder
import org.foonix.core.model.Track
import org.foonix.core.scripting.TitleFormatter

private data class PlaylistRow(
    val key: String,
    val headerText: String? = null,
    val track: Track? = null,
    val trackIndex: Int = -1,
)

private val SortFields = listOf(
    "track" to "Track",
    "title" to "Title",
    "artist" to "Artist",
    "album" to "Album",
    "year" to "Year",
    "duration" to "Length",
    "rating" to "Rating",
    "codec" to "Codec",
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistScreen(
    playlists: List<Playlist>,
    activePlaylistId: Long?,
    tracks: List<Track>,
    currentTrackKey: String? = null,
    onSelectPlaylist: (Long) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (Long) -> Unit = {},
    onToggleLockPlaylist: (Long) -> Unit = {},
    onOpenAutoPlaylistEditor: (() -> Unit)? = null,
    onOpenPlaylistIo: (() -> Unit)? = null,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onEnqueueTracks: (List<Track>) -> Unit = {},
    onRemoveTracks: (List<Track>) -> Unit = {},
    onEditTags: (List<Track>) -> Unit = {},
    onConvertTracks: (List<Track>) -> Unit = {},
    onFileOps: (List<Track>) -> Unit = {},
    onScanReplayGain: (List<Track>) -> Unit = {},
    onVerifyTracks: (List<Track>) -> Unit = {},
    onShowTrackInfo: (List<Track>) -> Unit = {},
    onScanLibrary: (() -> Unit)? = null,
    onAddFolder: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    headerScript: String = "[%album artist% — ]%album%[ (%year%)]",
    rowTitleScript: String = "[%track%. ]%title%",
    rowSubtitleScript: String = "[%artist%][ • %codec%][ %samplerate%Hz]",
    groupByAlbum: Boolean = true,
    titleFormatter: TitleFormatter = remember { TitleFormatter() },
) {
    var sortOrder by remember { mutableStateOf(SortOrder(field = "none", ascending = true)) }
    val selectedKeys = remember(activePlaylistId) { mutableStateListOf<String>() }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }

    val activePlaylist = playlists.firstOrNull { it.id == activePlaylistId } ?: playlists.firstOrNull()
    val activeTabIndex = playlists.indexOfFirst { it.id == activePlaylist?.id }.coerceAtLeast(0)

    val sortedTracks = remember(tracks, sortOrder) {
        if (sortOrder.field == "none") {
            tracks
        } else {
            val base = when (sortOrder.field) {
                "track" -> compareBy<Track> { it.album.lowercase() }
                    .thenBy { it.discNumber.toIntOrNull() ?: 0 }
                    .thenBy { it.trackNumber.toIntOrNull() ?: 0 }
                "title" -> compareBy { it.title.lowercase() }
                "artist" -> compareBy { it.effectiveAlbumArtist.lowercase() }
                "album" -> compareBy { it.album.lowercase() }
                "year" -> compareBy { it.year }
                "duration" -> compareBy { it.durationMs }
                "rating" -> compareBy { it.rating }
                "codec" -> compareBy { it.codec.lowercase() }
                else -> compareBy { it.title.lowercase() }
            }
            if (sortOrder.ascending) tracks.sortedWith(base) else tracks.sortedWith(base.reversed())
        }
    }

    val rows = remember(sortedTracks, groupByAlbum, headerScript) {
        buildList {
            var lastHeader: String? = null
            sortedTracks.forEachIndexed { idx, track ->
                if (groupByAlbum) {
                    val hdr = titleFormatter.format(headerScript, track).ifBlank { "Singles" }
                    if (hdr != lastHeader) {
                        add(PlaylistRow(key = "hdr_${idx}_$hdr", headerText = hdr))
                        lastHeader = hdr
                    }
                }
                add(PlaylistRow(key = "trk_${idx}_${track.uniqueKey}", track = track, trackIndex = idx))
            }
        }
    }

    val selectedTracks = remember(sortedTracks, selectedKeys.toList()) {
        val set = selectedKeys.toSet()
        sortedTracks.filter { it.uniqueKey in set }
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Multi-tab playlists bar
            if (playlists.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScrollableTabRow(
                        selectedTabIndex = activeTabIndex,
                        modifier = Modifier.weight(1f),
                        edgePadding = 8.dp,
                    ) {
                        playlists.forEach { playlist ->
                            Tab(
                                selected = playlist.id == activePlaylist?.id,
                                onClick = { onSelectPlaylist(playlist.id) },
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (playlist.isAuto) {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                        if (playlist.isLocked) {
                                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(12.dp))
                                        }
                                        Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                },
                            )
                        }
                    }
                    IconButton(onClick = {
                        draftName = ""
                        showCreateDialog = true
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "New playlist")
                    }
                    if (onOpenAutoPlaylistEditor != null) {
                        IconButton(onClick = onOpenAutoPlaylistEditor) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = "Autoplaylist")
                        }
                    }
                    if (onOpenPlaylistIo != null) {
                        IconButton(onClick = onOpenPlaylistIo) {
                            Icon(Icons.Default.ImportExport, contentDescription = "Import/Export")
                        }
                    }
                }
            }

            // Contextual multi-select action bar OR inline sort bar
            if (selectedTracks.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(onClick = { selectedKeys.clear() }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear selection")
                        }
                        Text(
                            "${selectedTracks.size}",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(end = 4.dp),
                        )
                        IconButton(onClick = { onPlayTrack(selectedTracks, 0); selectedKeys.clear() }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Play")
                        }
                        IconButton(onClick = { onEnqueueTracks(selectedTracks); selectedKeys.clear() }) {
                            Icon(Icons.Default.QueueMusic, contentDescription = "Queue")
                        }
                        IconButton(onClick = { onEditTags(selectedTracks) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Tag Editor")
                        }
                        IconButton(onClick = { onConvertTracks(selectedTracks) }) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = "Convert")
                        }
                        IconButton(onClick = { onFileOps(selectedTracks) }) {
                            Icon(Icons.Default.DriveFileMove, contentDescription = "File Operations")
                        }
                        IconButton(onClick = { onScanReplayGain(selectedTracks) }) {
                            Icon(Icons.Default.GraphicEq, contentDescription = "ReplayGain")
                        }
                        IconButton(onClick = { onVerifyTracks(selectedTracks) }) {
                            Icon(Icons.Default.Verified, contentDescription = "Verify")
                        }
                        IconButton(onClick = { onShowTrackInfo(selectedTracks) }) {
                            Icon(Icons.Default.Info, contentDescription = "Properties")
                        }
                        if (activePlaylist?.isLocked != true) {
                            IconButton(onClick = {
                                onRemoveTracks(selectedTracks)
                                selectedKeys.clear()
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove")
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SortFields.forEach { (field, label) ->
                        val active = sortOrder.field == field
                        FilterChip(
                            selected = active,
                            onClick = {
                                sortOrder = if (active) {
                                    sortOrder.copy(ascending = !sortOrder.ascending)
                                } else {
                                    SortOrder(field = field, ascending = true)
                                }
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            trailingIcon = if (active) {
                                {
                                    Icon(
                                        imageVector = if (sortOrder.ascending) {
                                            Icons.Default.ArrowUpward
                                        } else {
                                            Icons.Default.ArrowDownward
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                    if (activePlaylist != null) {
                        IconButton(onClick = {
                            draftName = activePlaylist.name
                            showRenameDialog = true
                        }) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename playlist", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { onToggleLockPlaylist(activePlaylist.id) }) {
                            Icon(
                                imageVector = if (activePlaylist.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = "Toggle lock",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (playlists.size > 1) {
                            IconButton(onClick = { onDeletePlaylist(activePlaylist.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete playlist", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            if (sortedTracks.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Default.QueueMusic,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                    )
                    Text(
                        "No tracks yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Scan your device music library or add a folder to get started.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (onScanLibrary != null || onAddFolder != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (onScanLibrary != null) {
                                Button(onClick = onScanLibrary) { Text("Scan Library") }
                            }
                            if (onAddFolder != null) {
                                OutlinedButton(onClick = onAddFolder) { Text("Add Folder") }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    itemsIndexed(rows, key = { _, row -> row.key }) { _, row ->
                        if (row.headerText != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = row.headerText,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else if (row.track != null) {
                            val track = row.track
                            val isCurrent = currentTrackKey != null && track.uniqueKey == currentTrackKey
                            val isSelected = track.uniqueKey in selectedKeys
                            val rowBg = when {
                                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                isCurrent -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                else -> MaterialTheme.colorScheme.surface
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .combinedClickable(
                                        onClick = {
                                            if (selectedKeys.isNotEmpty()) {
                                                if (isSelected) selectedKeys.remove(track.uniqueKey)
                                                else selectedKeys.add(track.uniqueKey)
                                            } else {
                                                onPlayTrack(sortedTracks, row.trackIndex)
                                            }
                                        },
                                        onLongClick = {
                                            if (isSelected) selectedKeys.remove(track.uniqueKey)
                                            else selectedKeys.add(track.uniqueKey)
                                        },
                                    )
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                } else if (isCurrent) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "Playing",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = titleFormatter.format(rowTitleScript, track)
                                            .ifBlank { track.fileName },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = titleFormatter.format(rowSubtitleScript, track),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = titleFormatter.format("%length%", track),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = draftName.trim()
                    if (trimmed.isNotEmpty()) onCreatePlaylist(trimmed)
                    showCreateDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showRenameDialog && activePlaylist != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Playlist") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text("New Name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val trimmed = draftName.trim()
                    if (trimmed.isNotEmpty()) onRenamePlaylist(activePlaylist.id, trimmed)
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            },
        )
    }
}

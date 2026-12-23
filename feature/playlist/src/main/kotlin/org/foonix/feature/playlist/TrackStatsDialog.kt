package org.foonix.feature.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.Track

@Composable
fun TrackStatsDialog(
    tracks: List<Track>,
    onDismiss: () -> Unit,
) {
    val stats = remember(tracks) {
        val totalDuration = tracks.sumOf { it.durationMs }
        val totalSize = tracks.sumOf { it.fileSize }
        val totalPlays = tracks.sumOf { it.playCount }
        val uniqueAlbums = tracks.map { it.album }.filter(String::isNotBlank).toSet().size
        val uniqueArtists = tracks.map { it.effectiveAlbumArtist }.filter(String::isNotBlank).toSet().size
        val codecs = tracks
            .map { it.codec.ifBlank { it.extension.uppercase().ifBlank { "Unknown" } } }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(8)
        val topArtists = tracks
            .mapNotNull { it.effectiveAlbumArtist.takeIf(String::isNotBlank) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
        val topAlbums = tracks
            .mapNotNull { it.album.takeIf(String::isNotBlank) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
        val topGenres = tracks
            .flatMap { it.genres }
            .filter(String::isNotBlank)
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
        LibraryStatsSnapshot(
            trackCount = tracks.size,
            albumCount = uniqueAlbums,
            artistCount = uniqueArtists,
            totalDurationMs = totalDuration,
            totalSizeBytes = totalSize,
            totalPlayCount = totalPlays,
            codecs = codecs,
            topArtists = topArtists,
            topAlbums = topAlbums,
            topGenres = topGenres,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Library Statistics") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatCell("Tracks", "${stats.trackCount}")
                    StatCell("Albums", "${stats.albumCount}")
                    StatCell("Artists", "${stats.artistCount}")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StatCell("Duration", formatDurationLong(stats.totalDurationMs))
                    StatCell("Size", formatBytes(stats.totalSizeBytes))
                    StatCell("Plays", "${stats.totalPlayCount}")
                }

                HorizontalDivider()
                Text("Codec Breakdown", style = MaterialTheme.typography.titleSmall)
                stats.codecs.forEach { (codec, count) ->
                    val frac = if (stats.trackCount > 0) count.toFloat() / stats.trackCount else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(codec, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "$count (${(frac * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
                    }
                }

                RankedSection("Top Artists", stats.topArtists)
                RankedSection("Top Albums", stats.topAlbums)
                RankedSection("Top Genres", stats.topGenres)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun StatCell(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RankedSection(title: String, items: List<Map.Entry<String, Int>>) {
    if (items.isEmpty()) return
    HorizontalDivider()
    Text(title, style = MaterialTheme.typography.titleSmall)
    items.forEach { (name, count) ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                name,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "$count",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class LibraryStatsSnapshot(
    val trackCount: Int,
    val albumCount: Int,
    val artistCount: Int,
    val totalDurationMs: Long,
    val totalSizeBytes: Long,
    val totalPlayCount: Int,
    val codecs: List<Map.Entry<String, Int>>,
    val topArtists: List<Map.Entry<String, Int>>,
    val topAlbums: List<Map.Entry<String, Int>>,
    val topGenres: List<Map.Entry<String, Int>>,
)

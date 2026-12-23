package org.foonix.feature.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.foonix.core.model.Track
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SelectionInfoDialog(
    tracks: List<Track>,
    onDismiss: () -> Unit,
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf("Tags", "Technical", "ReplayGain", "Paths")
    val single = tracks.singleOrNull()
    val formatter = remember {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (single != null) single.title.ifBlank { single.fileName }
                else "${tracks.size} Tracks Selected",
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
            ) {
                TabRow(selectedTabIndex = tabIndex) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = tabIndex == idx,
                            onClick = { tabIndex = idx },
                            text = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    when (tabIndex) {
                        0 -> {
                            InfoRow("Title", single?.title ?: summaryOf(tracks) { it.title })
                            InfoRow("Artist", single?.artistDisplay ?: summaryOf(tracks) { it.artistDisplay })
                            InfoRow("Album Artist", single?.albumArtist ?: summaryOf(tracks) { it.albumArtist })
                            InfoRow("Album", single?.album ?: summaryOf(tracks) { it.album })
                            InfoRow("Date / Year", single?.date?.ifBlank { if (single.year > 0) single.year.toString() else "" } ?: summaryOf(tracks) { it.date })
                            InfoRow("Track", single?.let { listOf(it.trackNumber, it.trackTotal).filter(String::isNotBlank).joinToString(" / ") } ?: "Multiple")
                            InfoRow("Disc", single?.let { listOf(it.discNumber, it.discTotal).filter(String::isNotBlank).joinToString(" / ") } ?: "Multiple")
                            InfoRow("Genre", single?.genreDisplay ?: summaryOf(tracks) { it.genreDisplay })
                            if (single != null) {
                                InfoRow("Composer", single.composer)
                                InfoRow("Performer", single.performer)
                                InfoRow("Comment", single.comment)
                                InfoRow("Rating", if (single.rating > 0f) "%.1f / 5".format(single.rating) else "Unrated")
                                InfoRow("Play Count", single.playCount.toString())
                                if (single.lastPlayedMs > 0L) {
                                    InfoRow("Last Played", formatter.format(Instant.ofEpochMilli(single.lastPlayedMs)))
                                }
                                single.extraTags.forEach { (k, values) ->
                                    InfoRow(k, values.joinToString("; "))
                                }
                            }
                        }
                        1 -> {
                            val totalMs = tracks.sumOf { it.durationMs }
                            val totalSize = tracks.sumOf { it.fileSize }
                            InfoRow("Duration", formatDurationLong(totalMs))
                            InfoRow("File Size", formatBytes(totalSize))
                            InfoRow("Codec", single?.codec ?: summaryOf(tracks) { it.codec })
                            InfoRow("Profile / Encoding", single?.let { listOf(it.codecProfile, it.encoding).filter(String::isNotBlank).joinToString(" • ") } ?: "—")
                            InfoRow("Sample Rate", single?.let { if (it.sampleRate > 0) "${it.sampleRate} Hz" else "—" } ?: "—")
                            InfoRow("Bitrate", single?.let { if (it.bitrate > 0) "${it.bitrate} kbps" else "—" } ?: "—")
                            InfoRow("Bit Depth", single?.let { if (it.bitDepth > 0) "${it.bitDepth}-bit" else "—" } ?: "—")
                            InfoRow("Channels", single?.let { if (it.channels > 0) "${it.channels}" else "—" } ?: "—")
                            InfoRow("MIME Type", single?.mimeType ?: "—")
                        }
                        2 -> {
                            if (single != null) {
                                InfoRow("Track Gain", single.replayGainTrackGain?.let { "%+.2f dB".format(it) } ?: "None")
                                InfoRow("Track Peak", single.replayGainTrackPeak?.let { "%.6f".format(it) } ?: "None")
                                InfoRow("Album Gain", single.replayGainAlbumGain?.let { "%+.2f dB".format(it) } ?: "None")
                                InfoRow("Album Peak", single.replayGainAlbumPeak?.let { "%.6f".format(it) } ?: "None")
                            } else {
                                val withRg = tracks.count { it.replayGainTrackGain != null }
                                InfoRow("With Track RG", "$withRg / ${tracks.size}")
                                val withAlb = tracks.count { it.replayGainAlbumGain != null }
                                InfoRow("With Album RG", "$withAlb / ${tracks.size}")
                            }
                        }
                        else -> {
                            if (single != null) {
                                InfoRow("Path", single.path)
                                InfoRow("Directory", single.directoryPath)
                                if (single.cuePath.isNotBlank()) InfoRow("CUE Sheet", single.cuePath)
                                if (single.subsong >= 0) InfoRow("Subsong", single.subsong.toString())
                                if (single.archivePath.isNotBlank()) InfoRow("Archive", single.archivePath)
                                if (single.archiveEntry.isNotBlank()) InfoRow("Entry", single.archiveEntry)
                                if (single.addedTimeMs > 0L) {
                                    InfoRow("Added", formatter.format(Instant.ofEpochMilli(single.addedTimeMs)))
                                }
                            } else {
                                tracks.take(20).forEach { t ->
                                    Text(
                                        t.path,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (tracks.size > 20) {
                                    Text("…and ${tracks.size - 20} more files", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.36f),
            )
            Text(
                text = value.ifBlank { "—" },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(0.64f),
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        )
    }
}

private fun summaryOf(tracks: List<Track>, selector: (Track) -> String): String {
    val distinct = tracks.map(selector).filter { it.isNotBlank() }.distinct()
    return when {
        distinct.isEmpty() -> "—"
        distinct.size == 1 -> distinct.first()
        else -> "Multiple values (${distinct.size})"
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "%.1f KB".format(java.util.Locale.US, bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> "%.1f MB".format(java.util.Locale.US, bytes / (1024.0 * 1024.0))
    else -> "%.2f GB".format(java.util.Locale.US, bytes / (1024.0 * 1024.0 * 1024.0))
}

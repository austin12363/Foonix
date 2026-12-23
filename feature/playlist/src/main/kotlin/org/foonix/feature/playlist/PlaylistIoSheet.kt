package org.foonix.feature.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class PlaylistIoFormat(val ext: String, val label: String) {
    M3U("m3u", "M3U"),
    M3U8("m3u8", "M3U8 (UTF-8)"),
    PLS("pls", "PLS"),
    XSPF("xspf", "XSPF"),
    FPL("fpl", "FPL (Foonix)"),
    CUE("cue", "CUE Sheet"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistIoSheet(
    playlistName: String,
    trackCount: Int,
    onImport: (PlaylistIoFormat) -> Unit,
    onExport: (format: PlaylistIoFormat, relativePaths: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedFormat by remember { mutableStateOf(PlaylistIoFormat.M3U8) }
    var relativePaths by remember { mutableStateOf(true) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Import / Export Playlist", style = MaterialTheme.typography.titleLarge)
            Text(
                "$playlistName • $trackCount tracks",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Format", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PlaylistIoFormat.entries) { fmt ->
                    FilterChip(
                        selected = selectedFormat == fmt,
                        onClick = { selectedFormat = fmt },
                        label = { Text(fmt.label) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Use Relative Paths", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Keep exported playlists portable across devices",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = relativePaths, onCheckedChange = { relativePaths = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onImport(selectedFormat)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Import .${selectedFormat.ext}")
                }
                Button(
                    onClick = {
                        onExport(selectedFormat, relativePaths)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Export .${selectedFormat.ext}")
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

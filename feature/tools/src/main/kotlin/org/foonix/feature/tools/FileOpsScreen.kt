package org.foonix.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.FileOpMode
import org.foonix.core.model.FileOpPreset
import org.foonix.core.model.Track
import org.foonix.core.scripting.TitleFormatter

data class FileOpDryRunRow(
    val track: Track,
    val sourcePath: String,
    val destinationPath: String,
    val hasConflict: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileOpsScreen(
    tracks: List<Track>,
    initialDestinationDir: String = "/storage/emulated/0/Music",
    onExecute: (preset: FileOpPreset, rows: List<FileOpDryRunRow>) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val formatter = remember { TitleFormatter() }
    var mode by remember { mutableStateOf(FileOpMode.RENAME) }
    var destinationDir by remember(initialDestinationDir) { mutableStateOf(initialDestinationDir) }
    var pattern by remember { mutableStateOf("[%album artist% - ]%album%/[%track%. ]%title%") }
    var removeEmptyFolders by remember { mutableStateOf(true) }
    var moveEntireFolder by remember { mutableStateOf(false) }

    val previewRows = remember(tracks, mode, destinationDir, pattern) {
        val seen = mutableSetOf<String>()
        tracks.map { track ->
            val raw = formatter.format(pattern, track)
            val safe = raw.replace('\\', '/')
                .split('/')
                .filter { it.isNotBlank() }
                .joinToString("/") { it.replace(Regex("[\\\\:*?\"<>|]"), "_").trim() }
                .ifBlank { track.fileName }
            val ext = track.extension.ifBlank { "flac" }
            val baseDir = if (mode == FileOpMode.RENAME) track.directoryPath else destinationDir.trimEnd('/')
            val dest = if (baseDir.isBlank()) "$safe.$ext" else "$baseDir/$safe.$ext"
            val conflict = !seen.add(dest.lowercase())
            FileOpDryRunRow(
                track = track,
                sourcePath = track.path,
                destinationPath = dest,
                hasConflict = conflict,
            )
        }
    }
    val conflictCount = previewRows.count { it.hasConflict }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(title = { Text("File Operations (${tracks.size} tracks)") })
        },
        bottomBar = {
            Button(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                enabled = previewRows.isNotEmpty(),
                onClick = {
                    onExecute(
                        FileOpPreset(
                            id = "active",
                            name = "Active Operation",
                            mode = mode,
                            destinationDir = destinationDir,
                            filenamePattern = pattern,
                            moveEntireFolder = moveEntireFolder,
                            removeEmptyFolders = removeEmptyFolders,
                        ),
                        previewRows,
                    )
                },
            ) {
                Icon(Icons.Default.DriveFileMove, contentDescription = null)
                Text("Execute ${mode.name.lowercase().replaceFirstChar { it.uppercase() }}" + if (conflictCount > 0) " ($conflictCount conflicts)" else "")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FileOpMode.entries.forEach { opMode ->
                    FilterChip(
                        selected = mode == opMode,
                        onClick = { mode = opMode },
                        label = { Text(opMode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            if (mode != FileOpMode.RENAME) {
                OutlinedTextField(
                    value = destinationDir,
                    onValueChange = { destinationDir = it },
                    label = { Text("Destination Directory") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = pattern,
                onValueChange = { pattern = it },
                label = { Text("Filename / Folder Script") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Remove empty source folders", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = removeEmptyFolders, onCheckedChange = { removeEmptyFolders = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Move entire album folder (incl. covers/CUE)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = moveEntireFolder, onCheckedChange = { moveEntireFolder = it })
            }

            Text(
                text = "Dry-Run Preview (${previewRows.size} files, $conflictCount conflicts)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(previewRows, key = { it.track.uniqueKey }) { row ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = if (row.hasConflict) {
                            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        } else {
                            CardDefaults.cardColors()
                        },
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = row.sourcePath,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    if (row.hasConflict) Icons.Default.Warning else Icons.Default.ArrowForward,
                                    contentDescription = null,
                                    tint = if (row.hasConflict) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = row.destinationPath,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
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

package org.foonix.feature.converter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow
import org.foonix.core.model.ConversionJob
import org.foonix.core.model.ConversionProgress
import org.foonix.core.model.ConversionStatus
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversionQueueScreen(
    jobFlow: StateFlow<ConversionJob?>,
    trackProgressFlow: StateFlow<List<ConversionProgress>>,
    onTogglePause: () -> Unit = {},
    onCancel: () -> Unit = {},
    onOpenOutputFolder: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val job by jobFlow.collectAsState()
    val items by trackProgressFlow.collectAsState()
    val previewHelper = remember { ConverterPathPreview() }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Conversion Queue") },
                actions = {
                    val outDir = job?.request?.outputDirectory
                    if (!outDir.isNullOrBlank()) {
                        IconButton(onClick = { onOpenOutputFolder(outDir) }) {
                            Icon(Icons.Default.FolderOpen, contentDescription = "Open output folder")
                        }
                    }
                },
            )
        },
    ) { padding ->
        val activeJob = job
        if (activeJob == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No active conversion job", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Select tracks and start a conversion from Converter Setup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }

        val elapsedMs = if (activeJob.startedAtMs > 0L) {
            val end = if (activeJob.finishedAtMs > 0L) activeJob.finishedAtMs else System.currentTimeMillis()
            (end - activeJob.startedAtMs).coerceAtLeast(0L)
        } else 0L
        val avgSpeed = items.filter { it.speedFactor > 0f }.map { it.speedFactor }.average().takeIf { !it.isNaN() } ?: 0.0
        val etaText = previewHelper.formatEta(activeJob.overallProgress, elapsedMs)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${activeJob.request.encoderProfile.name} · ${activeJob.status.name}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${(activeJob.overallProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                    LinearProgressIndicator(
                        progress = { activeJob.overallProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            "Done: ${activeJob.completedCount}/${activeJob.request.tracks.size} · Failed: ${activeJob.failedCount} · Skipped: ${activeJob.skippedCount}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            "Speed: ${String.format(Locale.ROOT, "%.1fx", avgSpeed)} · ETA: $etaText",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                    if (activeJob.currentFile.isNotBlank()) {
                        Text(
                            text = activeJob.currentFile,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeJob.status == ConversionStatus.RUNNING || activeJob.status == ConversionStatus.PAUSED) {
                            OutlinedButton(onClick = onTogglePause) {
                                Icon(
                                    if (activeJob.status == ConversionStatus.PAUSED) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = null,
                                )
                                Text(if (activeJob.status == ConversionStatus.PAUSED) "Resume" else "Pause")
                            }
                            OutlinedButton(onClick = onCancel) {
                                Icon(Icons.Default.Cancel, contentDescription = null)
                                Text("Cancel")
                            }
                        } else {
                            Button(onClick = { onOpenOutputFolder(activeJob.request.outputDirectory) }) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null)
                                Text("Open Output Folder")
                            }
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(items, key = { it.trackKey }) { progress ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = when (progress.status) {
                                        ConversionStatus.COMPLETED -> Icons.Default.CheckCircle
                                        ConversionStatus.FAILED -> Icons.Default.Error
                                        ConversionStatus.CANCELLED -> Icons.Default.Cancel
                                        else -> Icons.Default.Schedule
                                    },
                                    contentDescription = progress.status.name,
                                    tint = when (progress.status) {
                                        ConversionStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                                        ConversionStatus.FAILED -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = progress.outputPath.substringAfterLast('/'),
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = progress.error ?: "${progress.status.name} · ${(progress.trackProgress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (progress.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (progress.status == ConversionStatus.RUNNING) {
                                LinearProgressIndicator(
                                    progress = { progress.trackProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

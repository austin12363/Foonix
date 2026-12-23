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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.ReplayGainResult
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayGainScreen(
    trackCount: Int,
    results: List<ReplayGainResult>,
    isScanning: Boolean = false,
    scanProgress: Float = 0f,
    onScanTracksAndAlbums: () -> Unit = {},
    onWriteTags: () -> Unit = {},
    onStripTags: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(title = { Text("ReplayGain Scanner (EBU R128)") })
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onStripTags, enabled = !isScanning && trackCount > 0, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null)
                    Text("Strip Tags")
                }
                Button(onClick = onWriteTags, enabled = !isScanning && results.isNotEmpty(), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Text("Write Tags")
                }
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
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "$trackCount tracks queued for Track + Album loudness scan",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (isScanning) {
                        LinearProgressIndicator(progress = { scanProgress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    }
                    Button(onClick = onScanTracksAndAlbums, enabled = !isScanning && trackCount > 0) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null)
                        Text(if (isScanning) "Scanning ${(scanProgress * 100).toInt()}%..." else "Scan Track + Album Gain")
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(results, key = { it.trackKey }) { r ->
                    val clipWarn = r.truePeakDb > 0f || r.trackPeak > 1f
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(10.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    r.trackKey.substringAfterLast('/'),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = r.error ?: String.format(
                                        Locale.ROOT,
                                        "Track: %+.2f dB (pk %.3f) | Album: %s | %.1f LUFS",
                                        r.trackGainDb,
                                        r.trackPeak,
                                        r.albumGainDb?.let { String.format(Locale.ROOT, "%+.2f dB", it) } ?: "—",
                                        r.loudnessLufs,
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = if (r.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (clipWarn) {
                                Icon(Icons.Default.Warning, contentDescription = "Clipping warning", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

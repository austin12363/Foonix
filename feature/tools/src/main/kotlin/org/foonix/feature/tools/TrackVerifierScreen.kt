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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import org.foonix.core.model.TrackVerificationResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackVerifierScreen(
    trackCount: Int,
    results: List<TrackVerificationResult>,
    isVerifying: Boolean = false,
    progress: Float = 0f,
    onStartVerify: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf("all") }

    val okCount = results.count { it.isValid && it.warnings.isEmpty() }
    val warnCount = results.count { it.isValid && it.warnings.isNotEmpty() }
    val errCount = results.count { !it.isValid || it.errors.isNotEmpty() }

    val filtered = remember(results, filter) {
        when (filter) {
            "ok" -> results.filter { it.isValid && it.warnings.isEmpty() }
            "warn" -> results.filter { it.isValid && it.warnings.isNotEmpty() }
            "err" -> results.filter { !it.isValid || it.errors.isNotEmpty() }
            else -> results
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Track Integrity Verifier") }) },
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
                        text = "Decodes $trackCount tracks end-to-end to detect truncation, corrupt frames, and CRC/MD5 mismatches.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (isVerifying) {
                        LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    }
                    Button(onClick = onStartVerify, enabled = !isVerifying && trackCount > 0) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null)
                        Text(if (isVerifying) "Verifying ${(progress * 100).toInt()}%..." else "Verify Tracks")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = filter == "all", onClick = { filter = "all" }, label = { Text("All (${results.size})") })
                FilterChip(selected = filter == "ok", onClick = { filter = "ok" }, label = { Text("OK ($okCount)") })
                FilterChip(selected = filter == "warn", onClick = { filter = "warn" }, label = { Text("Warn ($warnCount)") })
                FilterChip(selected = filter == "err", onClick = { filter = "err" }, label = { Text("Error ($errCount)") })
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(filtered, key = { it.trackKey }) { r ->
                    val statusIcon = when {
                        !r.isValid || r.errors.isNotEmpty() -> Icons.Default.Error
                        r.warnings.isNotEmpty() -> Icons.Default.Warning
                        else -> Icons.Default.CheckCircle
                    }
                    val statusTint = when {
                        !r.isValid || r.errors.isNotEmpty() -> MaterialTheme.colorScheme.error
                        r.warnings.isNotEmpty() -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(10.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(statusIcon, contentDescription = null, tint = statusTint)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    r.path.substringAfterLast('/'),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append("Frames: ${r.decodedFrames}")
                                        r.md5Checksum?.let { append(" · MD5: ${it.take(8)}…") }
                                        r.accurateRipStatus?.let { append(" · AR: $it") }
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                r.warnings.forEach { w ->
                                    Text("⚠ $w", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                }
                                r.errors.forEach { e ->
                                    Text("✖ $e", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

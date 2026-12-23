package org.foonix.feature.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.foonix.core.model.LyricsDocument
import org.foonix.core.model.LyricsLine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsView(
    lyrics: LyricsDocument?,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    onFetchOnline: () -> Unit = {},
    onSaveLyrics: ((LyricsDocument) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var fontSizeSp by remember { mutableFloatStateOf(17f) }
    var showEditor by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val lines = lyrics?.lines.orEmpty()
    val effectivePos = positionMs - (lyrics?.offsetMs ?: 0L)
    val activeIndex = remember(lines, effectivePos, lyrics?.isSynced) {
        if (lyrics?.isSynced != true || lines.isEmpty()) {
            -1
        } else {
            lines.indexOfLast { it.timestampMs in 0..effectivePos }
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            runCatching {
                listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
            }
        }
    }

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
                    text = when {
                        lyrics == null -> "Lyrics"
                        lyrics.isSynced -> "Synced Lyrics" + if (lyrics.source.isNotBlank()) " • ${lyrics.source}" else ""
                        else -> "Lyrics (Unsynced)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(13f) }) {
                        Icon(Icons.Default.TextDecrease, contentDescription = "Smaller text")
                    }
                    IconButton(onClick = { fontSizeSp = (fontSizeSp + 2f).coerceAtMost(28f) }) {
                        Icon(Icons.Default.TextIncrease, contentDescription = "Larger text")
                    }
                    IconButton(onClick = onFetchOnline) {
                        Icon(Icons.Default.CloudDownload, contentDescription = "Fetch lyrics online")
                    }
                    if (onSaveLyrics != null) {
                        IconButton(onClick = { showEditor = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit LRC timestamps")
                        }
                    }
                }
            }
            HorizontalDivider()

            if (lines.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "No lyrics loaded",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onFetchOnline) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Search Online")
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(lines, key = { idx, line -> "${idx}_${line.timestampMs}" }) { index, line ->
                        val isActive = index == activeIndex
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = line.timestampMs >= 0L) {
                                    onSeekTo((line.timestampMs + (lyrics?.offsetMs ?: 0L)).coerceAtLeast(0L))
                                }
                                .padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = line.text.ifBlank { "♪" },
                                fontSize = (if (isActive) fontSizeSp + 2f else fontSizeSp).sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    isActive -> MaterialTheme.colorScheme.primary
                                    lyrics?.isSynced == true -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                textAlign = TextAlign.Center,
                            )
                            if (!line.translation.isNullOrBlank()) {
                                Text(
                                    text = line.translation!!,
                                    fontSize = (fontSizeSp - 3f).coerceAtLeast(11f).sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor && onSaveLyrics != null) {
        LrcTimestampEditorSheet(
            initialDoc = lyrics ?: LyricsDocument(trackKey = "", isSynced = true, lines = emptyList()),
            currentPositionMs = positionMs,
            onSave = { updated ->
                onSaveLyrics(updated)
                showEditor = false
            },
            onDismiss = { showEditor = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LrcTimestampEditorSheet(
    initialDoc: LyricsDocument,
    currentPositionMs: Long,
    onSave: (LyricsDocument) -> Unit,
    onDismiss: () -> Unit,
) {
    val editableLines = remember(initialDoc) {
        mutableStateListOf<LyricsLine>().apply {
            if (initialDoc.lines.isEmpty()) add(LyricsLine(0L, ""))
            else addAll(initialDoc.lines)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("LRC Timestamp Editor", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = {
                    val cleaned = editableLines.filter { it.text.isNotBlank() }
                        .sortedBy { if (it.timestampMs < 0L) Long.MAX_VALUE else it.timestampMs }
                    val raw = cleaned.joinToString("\n") { line ->
                        if (line.timestampMs >= 0L) "[${formatLrcStamp(line.timestampMs)}]${line.text}"
                        else line.text
                    }
                    onSave(
                        initialDoc.copy(
                            isSynced = cleaned.any { it.timestampMs >= 0L },
                            lines = cleaned,
                            rawText = raw,
                        ),
                    )
                }) { Text("Save LRC") }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(editableLines, key = { i, _ -> i }) { idx, line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TextButton(
                            onClick = {
                                editableLines[idx] = line.copy(timestampMs = currentPositionMs)
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp),
                        ) {
                            Icon(Icons.Default.Timer, contentDescription = "Stamp time", modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(
                                if (line.timestampMs >= 0L) formatLrcStamp(line.timestampMs) else "--:--.--",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        TextButton(
                            onClick = {
                                editableLines[idx] = line.copy(timestampMs = (line.timestampMs - 100L).coerceAtLeast(0L))
                            },
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) { Text("-", style = MaterialTheme.typography.labelSmall) }
                        TextButton(
                            onClick = {
                                editableLines[idx] = line.copy(timestampMs = (line.timestampMs.coerceAtLeast(0L)) + 100L)
                            },
                            contentPadding = PaddingValues(horizontal = 2.dp),
                        ) { Text("+", style = MaterialTheme.typography.labelSmall) }
                        OutlinedTextField(
                            value = line.text,
                            onValueChange = { editableLines[idx] = line.copy(text = it) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                        )
                        IconButton(
                            onClick = { if (editableLines.size > 1) editableLines.removeAt(idx) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete line", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Button(
                onClick = { editableLines.add(LyricsLine(currentPositionMs, "")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Line at ${formatLrcStamp(currentPositionMs)}")
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

private fun formatLrcStamp(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val min = safe / 60000L
    val sec = (safe % 60000L) / 1000L
    val centi = (safe % 1000L) / 10L
    return "%02d:%02d.%02d".format(min, sec, centi)
}

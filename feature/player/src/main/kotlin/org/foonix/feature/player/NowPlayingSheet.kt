package org.foonix.feature.player

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarOutline
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.PlaybackMode
import org.foonix.core.model.PlaybackState
import org.foonix.core.model.PlaybackStatus
import org.foonix.core.model.WaveBarData
import org.foonix.core.scripting.TitleFormatter

@Composable
fun NowPlayingSheet(
    playbackState: PlaybackState,
    artwork: ArtworkSet,
    waveBarData: WaveBarData? = null,
    sleepTimerRemainingMinutes: Int? = null,
    gaplessEnabled: Boolean = true,
    onCollapse: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCyclePlaybackMode: () -> Unit,
    onToggleStopAfterCurrent: () -> Unit,
    onRatingChange: (Float) -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onSetSleepTimerMinutes: (Int?) -> Unit = {},
    onOpenLyrics: () -> Unit = {},
    onOpenQuickDsp: () -> Unit = {},
    modifier: Modifier = Modifier,
    titleScript: String = "%title%",
    subtitleScript: String = "[%artist%][ — %album%]",
    titleFormatter: TitleFormatter = remember { TitleFormatter() },
) {
    val track = playbackState.currentTrack
    val isPlaying = playbackState.status == PlaybackStatus.PLAYING
    var showSleepDialog by remember { mutableStateOf(false) }
    var dragTotal by remember { mutableFloatStateOf(0f) }

    val title = remember(track, titleScript) {
        track?.let { titleFormatter.format(titleScript, it).ifBlank { it.fileName } } ?: "Nothing Playing"
    }
    val subtitle = remember(track, subtitleScript) {
        track?.let { titleFormatter.format(subtitleScript, it) }.orEmpty()
    }

    val badgeText = remember(track, gaplessEnabled) {
        buildList {
            if (track != null) {
                if (track.codec.isNotBlank()) add(track.codec.uppercase())
                if (track.bitDepth > 0) add("${track.bitDepth}-bit")
                if (track.sampleRate > 0) add("%.1f kHz".format(java.util.Locale.US, track.sampleRate / 1000.0))
                if (track.bitrate > 0) add("${track.bitrate} kbps")
            }
            if (gaplessEnabled) add("GAPLESS")
        }.joinToString(" • ")
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragTotal = 0f },
                    onVerticalDrag = { _, dragAmount -> dragTotal += dragAmount },
                    onDragEnd = {
                        if (dragTotal > 180f) onCollapse()
                        dragTotal = 0f
                    },
                )
            },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Collapse")
                }
                if (badgeText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                IconButton(onClick = { showSleepDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Bedtime,
                        contentDescription = "Sleep Timer",
                        tint = if (sleepTimerRemainingMinutes != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }

            // Artwork pager (Front / Back / Disc / Artist)
            ArtworkPanel(
                artwork = artwork,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            )

            // Title / Subtitle + Heart
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val isFav = (track?.rating ?: 0f) >= 4.5f
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (isFav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 5-star rating row
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val rating = track?.rating ?: 0f
                for (star in 1..5) {
                    IconButton(
                        onClick = { onRatingChange(if (rating.toInt() == star) 0f else star.toFloat()) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = if (star <= rating) Icons.Default.Star else Icons.Default.StarOutline,
                            contentDescription = "$star stars",
                            tint = if (star <= rating) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // Waveform seekbar
            WaveBarSeekbar(
                positionMs = playbackState.positionMs,
                durationMs = playbackState.durationMs,
                waveBarData = waveBarData,
                onSeekTo = onSeekTo,
            )

            // Primary transport controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCyclePlaybackMode) {
                    val icon = when (playbackState.playbackMode) {
                        PlaybackMode.REPEAT_TRACK -> Icons.Default.RepeatOne
                        PlaybackMode.SHUFFLE_TRACKS,
                        PlaybackMode.SHUFFLE_ALBUMS,
                        PlaybackMode.RANDOM,
                        -> Icons.Default.Shuffle
                        else -> Icons.Default.Repeat
                    }
                    val tint = if (playbackState.playbackMode != PlaybackMode.DEFAULT) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Icon(icon, contentDescription = "Playback mode: ${playbackState.playbackMode}", tint = tint)
                }

                IconButton(onClick = onPrevious, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(32.dp))
                }

                FilledIconButton(
                    onClick = onPlayPause,
                    modifier = Modifier.size(68.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(36.dp),
                    )
                }

                IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next", modifier = Modifier.size(32.dp))
                }

                IconButton(onClick = onToggleStopAfterCurrent) {
                    Icon(
                        imageVector = Icons.Default.StopCircle,
                        contentDescription = "Stop after current",
                        tint = if (playbackState.stopAfterCurrent) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            // Secondary bottom actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onOpenLyrics) {
                    Icon(Icons.Default.Lyrics, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Lyrics")
                }
                Text(
                    text = playbackModeLabel(playbackState.playbackMode),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onOpenQuickDsp) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("DSP & Output")
                }
            }

            if (sleepTimerRemainingMinutes != null) {
                Text(
                    text = "Sleep timer active: ${sleepTimerRemainingMinutes} min remaining",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showSleepDialog) {
        val options = listOf(null to "Off", 15 to "15 min", 30 to "30 min", 45 to "45 min", 60 to "60 min", 90 to "90 min")
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text("Sleep Timer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    options.forEach { (minutes, label) ->
                        TextButton(
                            onClick = {
                                onSetSleepTimerMinutes(minutes)
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Close") }
            },
        )
    }
}

private fun playbackModeLabel(mode: PlaybackMode): String = when (mode) {
    PlaybackMode.DEFAULT -> "Order: Default"
    PlaybackMode.REPEAT_PLAYLIST -> "Repeat Playlist"
    PlaybackMode.REPEAT_ALBUM -> "Repeat Album"
    PlaybackMode.REPEAT_TRACK -> "Repeat Track"
    PlaybackMode.SHUFFLE_TRACKS -> "Shuffle Tracks"
    PlaybackMode.SHUFFLE_ALBUMS -> "Shuffle Albums"
    PlaybackMode.RANDOM -> "Random"
}

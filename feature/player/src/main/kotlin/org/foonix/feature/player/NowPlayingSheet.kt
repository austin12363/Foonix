package org.foonix.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ErrorOutline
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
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
    onVolumeChange: (Float) -> Unit = {},
    onSetSleepTimerMinutes: (Int?) -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenLyrics: () -> Unit = {},
    onOpenQuickDsp: () -> Unit = {},
    lyricsContent: (@Composable () -> Unit)? = null,
    visualiserContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    titleScript: String = "%title%",
    subtitleScript: String = "[%artist%][ — %album%]",
    titleFormatter: TitleFormatter = remember { TitleFormatter() },
) {
    val track = playbackState.currentTrack
    val isPlaying = playbackState.status == PlaybackStatus.PLAYING
    var showSleepDialog by remember { mutableStateOf(false) }
    var dragTotal by remember { mutableFloatStateOf(0f) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Artwork, 1 = Lyrics, 2 = Visualiser

    val playCorner by animateDpAsState(
        targetValue = if (isPlaying) 20.dp else 34.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "playCorner",
    )
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.04f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "playScale",
    )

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

    val gradientBg = Brush.verticalGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.background,
        ),
    )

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
                .background(gradientBg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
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
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenQueue) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Queue")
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
            }

            // Segmented mode switcher (Artwork | Lyrics | Visualiser) when inline slots provided
            if (lyricsContent != null || visualiserContent != null) {
                val tabs = buildList {
                    add(0 to "Artwork")
                    if (lyricsContent != null) add(1 to "Lyrics")
                    if (visualiserContent != null) add(2 to "Visualiser")
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        tabs.forEach { (idx, label) ->
                            val selected = activeTab == idx
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { activeTab = idx },
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Inline error banner
            AnimatedVisibility(visible = !playbackState.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                        Text(
                            text = playbackState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            // Animated main stage (Artwork / Lyrics / Visualiser)
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier.fillMaxWidth(),
                label = "nowPlayingStage",
            ) { tab ->
                when (tab) {
                    1 -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(18.dp)),
                    ) {
                        lyricsContent?.invoke()
                    }
                    2 -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(18.dp)),
                    ) {
                        visualiserContent?.invoke()
                    }
                    else -> ArtworkPanel(
                        artwork = artwork,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    )
                }
            }

            // Title / Subtitle + Heart
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = title,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "npTitle",
                    ) { t ->
                        Text(
                            text = t,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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

            // Primary transport controls with animated morphing Play/Pause button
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
                    shape = RoundedCornerShape(playCorner),
                    modifier = Modifier
                        .size(68.dp)
                        .scale(playScale),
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

            // Compact Volume row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = when {
                        playbackState.isMuted || playbackState.volume <= 0.01f -> Icons.AutoMirrored.Filled.VolumeOff
                        playbackState.volume < 0.5f -> Icons.AutoMirrored.Filled.VolumeDown
                        else -> Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = "Volume",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Slider(
                    value = if (playbackState.isMuted) 0f else playbackState.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    modifier = Modifier.weight(1f),
                )
            }

            // Secondary bottom actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = {
                    if (lyricsContent != null) activeTab = if (activeTab == 1) 0 else 1
                    else onOpenLyrics()
                }) {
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
                    text = "Sleep timer active: $sleepTimerRemainingMinutes min remaining",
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

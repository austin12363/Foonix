package org.foonix.feature.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import org.foonix.core.model.WaveBarData
import kotlin.math.abs
import kotlin.math.max

@Composable
fun WaveBarSeekbar(
    positionMs: Long,
    durationMs: Long,
    waveBarData: WaveBarData?,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    showTimestamps: Boolean = true,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val activeFraction = if (isDragging) {
        dragFraction
    } else {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }
    val displayPosMs = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs

    val playedColor = MaterialTheme.colorScheme.primary
    val unplayedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
    val cursorColor = MaterialTheme.colorScheme.onSurface

    val hasPeaks = waveBarData != null && waveBarData.maxPeaks.isNotEmpty()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (hasPeaks) {
            val data = waveBarData!!
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .pointerInput(safeDuration) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onSeekTo((frac * safeDuration).toLong())
                        }
                    }
                    .pointerInput(safeDuration) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                onSeekTo((dragFraction * safeDuration).toLong())
                                isDragging = false
                            },
                            onDragCancel = {
                                isDragging = false
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val count = data.maxPeaks.size
                    val stride = size.width / count.coerceAtLeast(1)
                    val barW = (stride * 0.68f).coerceIn(1.5f, 6f)
                    val midY = size.height / 2f
                    val playX = size.width * activeFraction

                    for (i in 0 until count) {
                        val maxP = abs(data.maxPeaks[i]).coerceIn(0f, 1f)
                        val minP = abs(data.minPeaks.getOrElse(i) { -maxP }).coerceIn(0f, 1f)
                        val amp = max(0.06f, (maxP + minP) * 0.5f)
                        val halfH = amp * (midY * 0.92f)
                        val x = i * stride + (stride - barW) / 2f
                        drawRoundRect(
                            color = if (x + barW * 0.5f <= playX) playedColor else unplayedColor,
                            topLeft = Offset(x, midY - halfH),
                            size = Size(barW, halfH * 2f),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                        )
                    }

                    // Playhead line
                    drawLine(
                        color = cursorColor,
                        start = Offset(playX, 4f),
                        end = Offset(playX, size.height - 4f),
                        strokeWidth = 2.5f,
                    )
                }
            }
        } else {
            Slider(
                value = activeFraction,
                onValueChange = {
                    isDragging = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    onSeekTo((dragFraction * safeDuration).toLong())
                    isDragging = false
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (showTimestamps) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatTimeMs(displayPosMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatTimeMs(durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

internal fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

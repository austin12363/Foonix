package org.foonix.feature.visualiser

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import org.foonix.core.model.WaveBarData
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun WaveBarVisualiser(
    waveData: WaveBarData?,
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    playedColor: Color = Color(0xFFF0A854),
    playedRmsColor: Color = Color(0xFFFFD08A),
    unplayedColor: Color = Color(0xFF475569),
    unplayedRmsColor: Color = Color(0xFF64748B),
    backgroundColor: Color = Color(0xFF0E1116),
    cursorColor: Color = Color(0xFFFFFFFF),
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val safeDuration = max(1L, durationMs.takeIf { it > 0L } ?: waveData?.durationMs ?: 1L)
    val playbackProgress = (positionMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    val activeProgress = if (isDragging) dragProgress else playbackProgress

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .pointerInput(safeDuration) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / max(1f, size.width.toFloat())).coerceIn(0f, 1f)
                    onSeek((ratio * safeDuration).toLong())
                }
            }
            .pointerInput(safeDuration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragProgress = (offset.x / max(1f, size.width.toFloat())).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragProgress = (change.position.x / max(1f, size.width.toFloat())).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        onSeek((dragProgress * safeDuration).toLong())
                        isDragging = false
                    },
                    onDragCancel = {
                        isDragging = false
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height * 0.5f
            val maxAmp = size.height * 0.44f
            val data = waveData

            if (data == null || data.maxPeaks.isEmpty()) {
                // Placeholder flat waveform line with playhead
                drawLine(unplayedColor, Offset(0f, midY), Offset(size.width, midY), 3f)
                drawLine(playedColor, Offset(0f, midY), Offset(size.width * activeProgress, midY), 3f)
            } else {
                val barCount = min(data.maxPeaks.size, (size.width / 4f).toInt().coerceAtLeast(32))
                val stepW = size.width / barCount
                val barW = max(2f, stepW * 0.68f)
                val gap = (stepW - barW) * 0.5f

                for (i in 0 until barCount) {
                    val srcIdx = ((i.toFloat() / barCount) * data.maxPeaks.size).toInt().coerceIn(0, data.maxPeaks.lastIndex)
                    val peakMax = data.maxPeaks[srcIdx].coerceIn(-1f, 1f)
                    val peakMin = data.minPeaks.getOrNull(srcIdx)?.coerceIn(-1f, 1f) ?: -peakMax
                    val peak = max(abs(peakMax), abs(peakMin)).coerceIn(0.03f, 1f)
                    val rms = data.rmsPeaks.getOrNull(srcIdx)?.coerceIn(0f, peak) ?: (peak * 0.58f)

                    val x = i * stepW + gap
                    val isPlayed = (i.toFloat() / barCount) <= activeProgress

                    val pH = peak * maxAmp * 2f
                    drawRoundRect(
                        color = if (isPlayed) playedColor else unplayedColor,
                        topLeft = Offset(x, midY - pH * 0.5f),
                        size = Size(barW, pH),
                        cornerRadius = CornerRadius(barW * 0.4f),
                    )
                    val rH = rms * maxAmp * 2f
                    drawRoundRect(
                        color = if (isPlayed) playedRmsColor else unplayedRmsColor,
                        topLeft = Offset(x, midY - rH * 0.5f),
                        size = Size(barW, rH),
                        cornerRadius = CornerRadius(barW * 0.4f),
                    )
                }
            }

            // Seek cursor line
            val cursorX = size.width * activeProgress
            drawLine(
                color = cursorColor,
                start = Offset(cursorX, 4f),
                end = Offset(cursorX, size.height - 4f),
                strokeWidth = if (isDragging) 4f else 2.5f,
            )
        }

        if (isDragging) {
            val previewMs = (dragProgress * safeDuration).toLong()
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xDD111827))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = formatTimeMs(previewMs),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                )
            }
        }
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.ROOT, "%d:%02d", mins, secs)
}

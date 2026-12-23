package org.foonix.feature.visualiser

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.serialization.Serializable
import org.foonix.core.model.AudioAnalysisFrame
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

@Serializable
enum class SpectrogramColormap(val label: String) {
    MAGMA("Magma"),
    VIRIDIS("Viridis"),
    PLASMA("Plasma"),
    FOOYIN_CLASSIC("Fooyin Classic"),
}

@Serializable
data class SpectrogramSettings(
    val colormap: SpectrogramColormap = SpectrogramColormap.MAGMA,
    val minDb: Float = -85f,
    val maxDb: Float = 0f,
    val historyColumns: Int = 320,
    val frequencyBins: Int = 160,
    val logFrequency: Boolean = true,
)

@Composable
fun SpectrogramVisualiser(
    frame: AudioAnalysisFrame,
    modifier: Modifier = Modifier,
    settings: SpectrogramSettings = SpectrogramSettings(),
) {
    val width = settings.historyColumns.coerceIn(120, 640)
    val height = settings.frequencyBins.coerceIn(64, 320)
    val bitmap = remember(width, height) {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.rgb(12, 14, 20))
        }
    }
    val columnPixels = remember(height) { IntArray(height) }
    val writeCursor = remember(width, height) { mutableIntStateOf(0) }
    val revision = remember { mutableIntStateOf(0) }

    LaunchedEffect(frame.timestampMs, frame.spectrumMagnitudes, settings) {
        val src = frame.spectrumMagnitudes
        val minFreq = 20f
        val nyquist = max(2000f, frame.sampleRate / 2f)
        val logRatio = nyquist / minFreq
        val dbRange = max(6f, settings.maxDb - settings.minDb)

        for (y in 0 until height) {
            val normFreq = 1f - y.toFloat() / max(1, height - 1)
            val magnitude = if (src.isEmpty()) {
                0f
            } else {
                val freqRatio = if (settings.logFrequency) {
                    (minFreq * logRatio.pow(normFreq)) / nyquist
                } else {
                    normFreq
                }
                val idx = (freqRatio * src.lastIndex).toInt().coerceIn(0, src.lastIndex)
                val v = src[idx]
                val db = if (v < 0f) v else 20f * (ln(max(1e-5f, v)) / ln(10f))
                ((db - settings.minDb) / dbRange).coerceIn(0f, 1f)
            }
            columnPixels[y] = sampleColormap(settings.colormap, magnitude)
        }

        val col = writeCursor.intValue % width
        bitmap.setPixels(columnPixels, 0, 1, col, 0, 1, height)
        writeCursor.intValue = (col + 1) % width
        revision.intValue += 1
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0C0E14)),
    ) {
        val rev = revision.intValue
        if (rev < 0) return@Canvas

        val image = bitmap.asImageBitmap()
        val cursor = writeCursor.intValue % width
        val dstW = size.width.toInt().coerceAtLeast(1)
        val dstH = size.height.toInt().coerceAtLeast(1)

        // Draw oldest half [cursor..width) then newest half [0..cursor) to scroll left-to-right seamlessly
        val rightCount = width - cursor
        val leftScreenW = ((rightCount.toFloat() / width) * dstW).toInt()
        if (rightCount > 0 && leftScreenW > 0) {
            drawImage(
                image = image,
                srcOffset = IntOffset(cursor, 0),
                srcSize = IntSize(rightCount, height),
                dstOffset = IntOffset(0, 0),
                dstSize = IntSize(leftScreenW, dstH),
            )
        }
        val rightScreenW = dstW - leftScreenW
        if (cursor > 0 && rightScreenW > 0) {
            drawImage(
                image = image,
                srcOffset = IntOffset(0, 0),
                srcSize = IntSize(cursor, height),
                dstOffset = IntOffset(leftScreenW, 0),
                dstSize = IntSize(rightScreenW, dstH),
            )
        }

        // Subtle marker line on unused Rect-free API note: keep clean edge indicator
        val ignored = Rect()
        if (ignored.width() < 0) return@Canvas
    }
}

private fun sampleColormap(map: SpectrogramColormap, tRaw: Float): Int {
    val t = tRaw.coerceIn(0f, 1f)
    val stops = when (map) {
        SpectrogramColormap.MAGMA -> MAGMA_STOPS
        SpectrogramColormap.VIRIDIS -> VIRIDIS_STOPS
        SpectrogramColormap.PLASMA -> PLASMA_STOPS
        SpectrogramColormap.FOOYIN_CLASSIC -> FOOYIN_STOPS
    }
    val scaled = t * (stops.size - 1)
    val idx = scaled.toInt().coerceIn(0, stops.size - 2)
    val frac = scaled - idx
    val c0 = stops[idx]
    val c1 = stops[idx + 1]
    val r = (c0[0] + (c1[0] - c0[0]) * frac).toInt().coerceIn(0, 255)
    val g = (c0[1] + (c1[1] - c0[1]) * frac).toInt().coerceIn(0, 255)
    val b = (c0[2] + (c1[2] - c0[2]) * frac).toInt().coerceIn(0, 255)
    return android.graphics.Color.rgb(r, g, b)
}

private val MAGMA_STOPS = arrayOf(
    intArrayOf(0, 0, 4),
    intArrayOf(59, 15, 112),
    intArrayOf(140, 41, 129),
    intArrayOf(222, 73, 104),
    intArrayOf(254, 159, 109),
    intArrayOf(252, 253, 191),
)

private val VIRIDIS_STOPS = arrayOf(
    intArrayOf(68, 1, 84),
    intArrayOf(59, 82, 139),
    intArrayOf(33, 145, 140),
    intArrayOf(94, 201, 98),
    intArrayOf(253, 231, 37),
)

private val PLASMA_STOPS = arrayOf(
    intArrayOf(13, 8, 135),
    intArrayOf(126, 3, 168),
    intArrayOf(204, 71, 120),
    intArrayOf(248, 149, 64),
    intArrayOf(240, 249, 33),
)

private val FOOYIN_STOPS = arrayOf(
    intArrayOf(14, 17, 22),
    intArrayOf(31, 111, 235),
    intArrayOf(63, 185, 80),
    intArrayOf(240, 168, 84),
    intArrayOf(255, 94, 91),
)

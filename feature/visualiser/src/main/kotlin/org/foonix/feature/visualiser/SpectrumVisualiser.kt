package org.foonix.feature.visualiser

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import kotlinx.serialization.Serializable
import org.foonix.core.model.AudioAnalysisFrame
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

@Serializable
enum class SpectrumStyle {
    BARS,
    LINE,
    MIRROR,
}

@Serializable
enum class SpectrumTheme(val label: String, val colors: List<Color>) {
    FOOYIN(
        label = "Fooyin Amber",
        colors = listOf(Color(0xFF1F6FEB), Color(0xFF3FB950), Color(0xFFF0A854), Color(0xFFFF5E5B)),
    ),
    NEON(
        label = "Neon Cyber",
        colors = listOf(Color(0xFF00E5FF), Color(0xFF7C4DFF), Color(0xFFFF4081)),
    ),
    AURORA(
        label = "Aurora",
        colors = listOf(Color(0xFF0D47A1), Color(0xFF00BFA5), Color(0xFFCCFF90)),
    ),
    MONOCHROME(
        label = "Studio Mono",
        colors = listOf(Color(0xFF78909C), Color(0xFFECEFF1)),
    ),
}

@Serializable
data class SpectrumSettings(
    val style: SpectrumStyle = SpectrumStyle.BARS,
    val theme: SpectrumTheme = SpectrumTheme.FOOYIN,
    val bandCount: Int = 48,
    val minDb: Float = -80f,
    val maxDb: Float = 0f,
    val peakHoldEnabled: Boolean = true,
    val peakDecayPerFrame: Float = 0.015f,
    val smoothing: Float = 0.45f,
    val showGrid: Boolean = true,
    val showLabels: Boolean = true,
)

@Composable
fun SpectrumVisualiser(
    frame: AudioAnalysisFrame,
    modifier: Modifier = Modifier,
    settings: SpectrumSettings = SpectrumSettings(),
) {
    val bands = settings.bandCount.coerceIn(16, 128)
    val smoothed = remember(bands) { FloatArray(bands) }
    val peaks = remember(bands) { FloatArray(bands) }
    val tick = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(frame.timestampMs, frame.spectrumMagnitudes, settings) {
        val src = frame.spectrumMagnitudes
        val dbRange = max(6f, settings.maxDb - settings.minDb)
        val minFreq = 20f
        val nyquist = max(2000f, frame.sampleRate / 2f)
        val logRatio = nyquist / minFreq
        val alpha = settings.smoothing.coerceIn(0f, 0.92f)

        for (i in 0 until bands) {
            val f0 = minFreq * logRatio.pow(i.toFloat() / bands)
            val f1 = minFreq * logRatio.pow((i + 1).toFloat() / bands)
            val target = if (src.isEmpty()) {
                0f
            } else {
                val i0 = ((f0 / nyquist) * src.size).toInt().coerceIn(0, src.lastIndex)
                val i1 = ((f1 / nyquist) * src.size).toInt().coerceIn(i0, src.lastIndex)
                var peakBin = 0f
                for (j in i0..i1) {
                    val v = src[j]
                    if (v > peakBin) peakBin = v
                }
                // Support both linear [0..1+] magnitude and negative dBFS arrays
                val db = if (peakBin < 0f) {
                    peakBin
                } else {
                    20f * (ln(max(1e-5f, peakBin)) / ln(10f))
                }
                ((db - settings.minDb) / dbRange).coerceIn(0f, 1f)
            }
            smoothed[i] = smoothed[i] * alpha + target * (1f - alpha)
            if (smoothed[i] >= peaks[i]) {
                peaks[i] = smoothed[i]
            } else {
                peaks[i] = max(smoothed[i], peaks[i] - settings.peakDecayPerFrame)
            }
        }
        tick.floatValue += 1f
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E1116)),
    ) {
        // Read state to force redraw on each frame update
        val unused = tick.floatValue
        if (unused < 0f) return@Canvas

        val padLeft = if (settings.showLabels) 40f else 8f
        val padBottom = if (settings.showLabels) 26f else 8f
        val padTop = 12f
        val padRight = 10f
        val plotW = max(1f, size.width - padLeft - padRight)
        val plotH = max(1f, size.height - padTop - padBottom)
        val baseY = padTop + plotH

        if (settings.showGrid) {
            val gridColor = Color(0x22FFFFFF)
            val steps = 4
            for (s in 0..steps) {
                val y = padTop + plotH * (s.toFloat() / steps)
                drawLine(
                    color = gridColor,
                    start = Offset(padLeft, y),
                    end = Offset(padLeft + plotW, y),
                    strokeWidth = 1f,
                )
                if (settings.showLabels) {
                    val dbVal = (settings.maxDb - (settings.maxDb - settings.minDb) * s / steps).toInt()
                    drawContext.canvas.nativeCanvas.drawText(
                        "${dbVal}dB",
                        4f,
                        y + 4f,
                        android.graphics.Paint().apply {
                            color = android.graphics.Color.argb(140, 220, 228, 240)
                            textSize = 22f
                            isAntiAlias = true
                        },
                    )
                }
            }
            if (settings.showLabels) {
                val freqs = listOf(50f, 100f, 250f, 500f, 1000f, 2000f, 5000f, 10000f, 16000f)
                val nyquist = max(2000f, frame.sampleRate / 2f)
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.argb(140, 220, 228, 240)
                    textSize = 21f
                    textAlign = android.graphics.Paint.Align.CENTER
                    isAntiAlias = true
                }
                for (f in freqs) {
                    if (f > nyquist) continue
                    val ratio = (ln(f / 20f) / ln(nyquist / 20f)).coerceIn(0f, 1f)
                    val x = padLeft + ratio * plotW
                    drawLine(gridColor, Offset(x, padTop), Offset(x, baseY), 1f)
                    val label = if (f >= 1000f) "${(f / 1000f).toInt()}k" else "${f.toInt()}"
                    drawContext.canvas.nativeCanvas.drawText(label, x, size.height - 6f, paint)
                }
            }
        }

        val gradient = Brush.verticalGradient(
            colors = settings.theme.colors.reversed(),
            startY = padTop,
            endY = baseY,
        )

        val stepW = plotW / bands
        val barGap = max(1.5f, stepW * 0.18f)
        val barW = max(1.5f, stepW - barGap)

        when (settings.style) {
            SpectrumStyle.BARS -> {
                for (i in 0 until bands) {
                    val h = smoothed[i] * plotH
                    val x = padLeft + i * stepW + barGap * 0.5f
                    if (h > 0.5f) {
                        drawRoundRect(
                            brush = gradient,
                            topLeft = Offset(x, baseY - h),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(min(barW / 3f, 6f)),
                        )
                    }
                    if (settings.peakHoldEnabled && peaks[i] > 0.01f) {
                        val py = baseY - peaks[i] * plotH
                        drawLine(
                            color = Color(0xEEFFFFFF),
                            start = Offset(x, py),
                            end = Offset(x + barW, py),
                            strokeWidth = 2.5f,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }

            SpectrumStyle.LINE -> {
                val linePath = Path()
                val fillPath = Path()
                for (i in 0 until bands) {
                    val x = padLeft + (i + 0.5f) * stepW
                    val y = baseY - smoothed[i] * plotH
                    if (i == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, baseY)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(padLeft + (bands - 0.5f) * stepW, baseY)
                fillPath.close()
                drawPath(path = fillPath, brush = gradient, alpha = 0.32f)
                drawPath(path = linePath, brush = gradient, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
                if (settings.peakHoldEnabled) {
                    val peakPath = Path()
                    for (i in 0 until bands) {
                        val x = padLeft + (i + 0.5f) * stepW
                        val y = baseY - peaks[i] * plotH
                        if (i == 0) peakPath.moveTo(x, y) else peakPath.lineTo(x, y)
                    }
                    drawPath(peakPath, color = Color(0xAAFFFFFF), style = Stroke(width = 1.5f))
                }
            }

            SpectrumStyle.MIRROR -> {
                val midY = padTop + plotH * 0.5f
                val halfH = plotH * 0.5f
                val mirrorBrush = Brush.verticalGradient(
                    colors = settings.theme.colors.reversed() + settings.theme.colors,
                    startY = padTop,
                    endY = baseY,
                )
                for (i in 0 until bands) {
                    val h = smoothed[i] * halfH
                    val x = padLeft + i * stepW + barGap * 0.5f
                    if (h > 0.5f) {
                        drawRoundRect(
                            brush = mirrorBrush,
                            topLeft = Offset(x, midY - h),
                            size = Size(barW, h * 2f),
                            cornerRadius = CornerRadius(min(barW / 3f, 6f)),
                        )
                    }
                    if (settings.peakHoldEnabled && peaks[i] > 0.01f) {
                        val ph = peaks[i] * halfH
                        drawLine(Color(0xCCFFFFFF), Offset(x, midY - ph), Offset(x + barW, midY - ph), 2f)
                        drawLine(Color(0xCCFFFFFF), Offset(x, midY + ph), Offset(x + barW, midY + ph), 2f)
                    }
                }
                drawLine(Color(0x44FFFFFF), Offset(padLeft, midY), Offset(padLeft + plotW, midY), 1f)
            }
        }
    }
}

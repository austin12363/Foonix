package org.foonix.feature.visualiser

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.serialization.Serializable
import org.foonix.core.model.AudioAnalysisFrame
import kotlin.math.max
import kotlin.math.min

@Serializable
enum class OscilloscopeMode {
    STEREO,
    MONO_MIX,
}

@Serializable
data class OscilloscopeSettings(
    val mode: OscilloscopeMode = OscilloscopeMode.STEREO,
    val zeroCrossTrigger: Boolean = true,
    val phosphorGlow: Boolean = true,
    val lineColorHex: Long = 0xFF39FF88,
    val rightChannelColorHex: Long = 0xFF38BDF8,
    val gain: Float = 1.25f,
    val showGrid: Boolean = true,
)

@Composable
fun OscilloscopeVisualiser(
    frame: AudioAnalysisFrame,
    modifier: Modifier = Modifier,
    settings: OscilloscopeSettings = OscilloscopeSettings(),
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF07110D)),
    ) {
        val w = size.width
        val h = size.height

        if (settings.showGrid) {
            val grid = Color(0x1E39FF88)
            for (i in 1..7) {
                val x = w * i / 8f
                drawLine(grid, Offset(x, 0f), Offset(x, h), 1f)
            }
            for (i in 1..3) {
                val y = h * i / 4f
                drawLine(grid, Offset(0f, y), Offset(w, y), if (i == 2) 1.6f else 1f)
            }
        }

        val left = frame.waveformLeft
        val right = frame.waveformRight
        val leftColor = Color(settings.lineColorHex)
        val rightColor = Color(settings.rightChannelColorHex)

        if (settings.mode == OscilloscopeMode.MONO_MIX || right.isEmpty()) {
            val mixed = when {
                left.isEmpty() -> right
                right.isEmpty() -> left
                else -> List(min(left.size, right.size)) { (left[it] + right[it]) * 0.5f }
            }
            drawWaveformTrace(
                samples = mixed,
                centerY = h * 0.5f,
                amplitudePx = h * 0.44f * settings.gain,
                color = leftColor,
                trigger = settings.zeroCrossTrigger,
                glow = settings.phosphorGlow,
            )
        } else {
            drawWaveformTrace(
                samples = left,
                centerY = h * 0.28f,
                amplitudePx = h * 0.22f * settings.gain,
                color = leftColor,
                trigger = settings.zeroCrossTrigger,
                glow = settings.phosphorGlow,
            )
            drawLine(
                color = Color(0x28FFFFFF),
                start = Offset(0f, h * 0.5f),
                end = Offset(w, h * 0.5f),
                strokeWidth = 1f,
            )
            drawWaveformTrace(
                samples = right,
                centerY = h * 0.72f,
                amplitudePx = h * 0.22f * settings.gain,
                color = rightColor,
                trigger = settings.zeroCrossTrigger,
                glow = settings.phosphorGlow,
            )
        }
    }
}

private fun DrawScope.drawWaveformTrace(
    samples: List<Float>,
    centerY: Float,
    amplitudePx: Float,
    color: Color,
    trigger: Boolean,
    glow: Boolean,
) {
    if (samples.size < 2) {
        drawLine(color.copy(alpha = 0.7f), Offset(0f, centerY), Offset(size.width, centerY), 2f)
        return
    }

    val startIdx = if (trigger) findZeroCrossing(samples) else 0
    val usable = max(2, samples.size - startIdx)
    val maxPoints = min(usable, 512)
    val stepX = size.width / (maxPoints - 1).toFloat()

    val path = Path()
    for (i in 0 until maxPoints) {
        val sampleIdx = startIdx + ((i.toFloat() / (maxPoints - 1)) * (usable - 1)).toInt()
        val s = samples[sampleIdx].coerceIn(-1.2f, 1.2f)
        val x = i * stepX
        val y = centerY - s * amplitudePx
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }

    if (glow) {
        drawPath(
            path = path,
            color = color.copy(alpha = 0.14f),
            style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path = path,
            color = color.copy(alpha = 0.34f),
            style = Stroke(width = 6.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun findZeroCrossing(samples: List<Float>): Int {
    val searchLimit = samples.size / 2
    for (i in 1 until searchLimit) {
        if (samples[i - 1] <= 0f && samples[i] > 0f) {
            return i
        }
    }
    return 0
}

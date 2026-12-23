package org.foonix.feature.visualiser

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable
import org.foonix.core.model.AudioAnalysisFrame
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Serializable
enum class VuMeterMode {
    ANALOG_AND_LED,
    ANALOG_ONLY,
    LED_ONLY,
}

@Serializable
data class VuMeterSettings(
    val mode: VuMeterMode = VuMeterMode.ANALOG_AND_LED,
    val minDb: Float = -48f,
    val maxDb: Float = 6f,
    val clipThresholdDb: Float = -0.3f,
    val segments: Int = 28,
)

@Composable
fun VuMeterVisualiser(
    frame: AudioAnalysisFrame,
    modifier: Modifier = Modifier,
    settings: VuMeterSettings = VuMeterSettings(),
) {
    val needleL = remember { mutableFloatStateOf(-48f) }
    val needleR = remember { mutableFloatStateOf(-48f) }
    val peakHoldL = remember { mutableFloatStateOf(-48f) }
    val peakHoldR = remember { mutableFloatStateOf(-48f) }
    val clipL = remember { mutableFloatStateOf(0f) }
    val clipR = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(frame.timestampMs, frame.vuLeftDb, frame.vuRightDb, frame.peakLeftDb, frame.peakRightDb) {
        val targetL = frame.vuLeftDb.coerceIn(settings.minDb, settings.maxDb)
        val targetR = frame.vuRightDb.coerceIn(settings.minDb, settings.maxDb)
        needleL.floatValue = if (targetL > needleL.floatValue) needleL.floatValue * 0.4f + targetL * 0.6f else needleL.floatValue * 0.78f + targetL * 0.22f
        needleR.floatValue = if (targetR > needleR.floatValue) needleR.floatValue * 0.4f + targetR * 0.6f else needleR.floatValue * 0.78f + targetR * 0.22f

        val pL = frame.peakLeftDb.coerceIn(settings.minDb, settings.maxDb)
        val pR = frame.peakRightDb.coerceIn(settings.minDb, settings.maxDb)
        peakHoldL.floatValue = if (pL >= peakHoldL.floatValue) pL else max(pL, peakHoldL.floatValue - 0.8f)
        peakHoldR.floatValue = if (pR >= peakHoldR.floatValue) pR else max(pR, peakHoldR.floatValue - 0.8f)

        clipL.floatValue = if (frame.peakLeftDb >= settings.clipThresholdDb) 1f else max(0f, clipL.floatValue - 0.03f)
        clipR.floatValue = if (frame.peakRightDb >= settings.clipThresholdDb) 1f else max(0f, clipR.floatValue - 0.03f)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF121418))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (settings.mode != VuMeterMode.LED_ONLY) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnalogVuGauge(
                    label = "LEFT",
                    db = needleL.floatValue,
                    peakDb = peakHoldL.floatValue,
                    isClipping = clipL.floatValue > 0.1f,
                    minDb = settings.minDb,
                    maxDb = settings.maxDb,
                    modifier = Modifier.weight(1f),
                )
                AnalogVuGauge(
                    label = "RIGHT",
                    db = needleR.floatValue,
                    peakDb = peakHoldR.floatValue,
                    isClipping = clipR.floatValue > 0.1f,
                    minDb = settings.minDb,
                    maxDb = settings.maxDb,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (settings.mode != VuMeterMode.ANALOG_ONLY) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0A0C10))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LedMeterBar(
                    channel = "L",
                    rmsDb = frame.vuLeftDb,
                    peakDb = peakHoldL.floatValue,
                    isClipping = clipL.floatValue > 0.1f,
                    minDb = settings.minDb,
                    maxDb = settings.maxDb,
                    segments = settings.segments,
                )
                LedMeterBar(
                    channel = "R",
                    rmsDb = frame.vuRightDb,
                    peakDb = peakHoldR.floatValue,
                    isClipping = clipR.floatValue > 0.1f,
                    minDb = settings.minDb,
                    maxDb = settings.maxDb,
                    segments = settings.segments,
                )
            }
        }
    }
}

@Composable
private fun AnalogVuGauge(
    label: String,
    db: Float,
    peakDb: Float,
    isClipping: Boolean,
    minDb: Float,
    maxDb: Float,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1F1B15))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFE6C999),
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (isClipping) "CLIP" else String.format(Locale.ROOT, "%+.1f dB", peakDb),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = if (isClipping) Color(0xFFFF4D4F) else Color(0xCCFFE4B5),
                fontWeight = if (isClipping) FontWeight.Bold else FontWeight.Normal,
            )
        }
        Spacer(Modifier.height(4.dp))
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pivot = Offset(size.width * 0.5f, size.height * 0.92f)
            val radius = (size.width * 0.44f).coerceAtMost(size.height * 0.80f)
            val startDeg = -142f
            val sweepDeg = 104f
            val redRatio = ((0f - minDb) / max(1f, maxDb - minDb)).coerceIn(0f, 1f)

            // Warm VU scale arc
            drawArc(
                color = Color(0xFFEDD9AE),
                startAngle = startDeg,
                sweepAngle = sweepDeg * redRatio,
                useCenter = false,
                topLeft = Offset(pivot.x - radius, pivot.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 6f),
            )
            drawArc(
                color = Color(0xFFE53935),
                startAngle = startDeg + sweepDeg * redRatio,
                sweepAngle = sweepDeg * (1f - redRatio),
                useCenter = false,
                topLeft = Offset(pivot.x - radius, pivot.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 8f),
            )

            val ticks = listOf(-40f, -20f, -10f, -6f, -3f, 0f, 3f, 6f)
            val textPaint = android.graphics.Paint().apply {
                textSize = 20f
                textAlign = android.graphics.Paint.Align.CENTER
                isAntiAlias = true
            }
            for (t in ticks) {
                if (t < minDb || t > maxDb) continue
                val ratio = ((t - minDb) / max(1f, maxDb - minDb)).coerceIn(0f, 1f)
                val rad = (startDeg + sweepDeg * ratio) * PI / 180.0
                val inner = radius * 0.85f
                val outer = radius * 1.02f
                val tickColor = if (t >= 0f) Color(0xFFFF5252) else Color(0xFFEEDDB8)
                drawLine(
                    color = tickColor,
                    start = Offset(pivot.x + (cos(rad) * inner).toFloat(), pivot.y + (sin(rad) * inner).toFloat()),
                    end = Offset(pivot.x + (cos(rad) * outer).toFloat(), pivot.y + (sin(rad) * outer).toFloat()),
                    strokeWidth = if (t == 0f) 3.5f else 2f,
                )
                textPaint.color = if (t >= 0f) android.graphics.Color.rgb(255, 100, 100) else android.graphics.Color.rgb(235, 215, 175)
                val lr = radius * 0.68f
                drawContext.canvas.nativeCanvas.drawText(
                    if (t > 0f) "+${t.toInt()}" else "${t.toInt()}",
                    pivot.x + (cos(rad) * lr).toFloat(),
                    pivot.y + (sin(rad) * lr).toFloat() + 6f,
                    textPaint,
                )
            }

            // Needle
            val nRatio = ((db - minDb) / max(1f, maxDb - minDb)).coerceIn(0f, 1f)
            val nRad = (startDeg + sweepDeg * nRatio) * PI / 180.0
            val tip = Offset(
                pivot.x + (cos(nRad) * radius * 0.96f).toFloat(),
                pivot.y + (sin(nRad) * radius * 0.96f).toFloat(),
            )
            drawLine(color = Color(0xFFFFB74D), start = pivot, end = tip, strokeWidth = 4f, cap = StrokeCap.Round)
            drawCircle(color = if (isClipping) Color(0xFFFF3D3D) else Color(0xFF424242), radius = 12f, center = pivot)
            drawCircle(color = Color(0xFFE0C088), radius = 5f, center = pivot)
        }
    }
}

@Composable
private fun LedMeterBar(
    channel: String,
    rmsDb: Float,
    peakDb: Float,
    isClipping: Boolean,
    minDb: Float,
    maxDb: Float,
    segments: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = channel,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            color = Color(0xFFD0D7DE),
            fontWeight = FontWeight.Bold,
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(18.dp),
        ) {
            val count = segments.coerceIn(12, 48)
            val gap = 3f
            val segW = (size.width - gap * (count - 1)) / count
            val range = max(1f, maxDb - minDb)
            val rmsNorm = ((rmsDb - minDb) / range).coerceIn(0f, 1f)
            val peakIdx = (((peakDb - minDb) / range).coerceIn(0f, 1f) * (count - 1)).toInt()
            val activeCount = (rmsNorm * count).toInt()

            for (i in 0 until count) {
                val frac = i.toFloat() / count
                val baseColor = when {
                    frac >= 0.85f -> Color(0xFFFF3B30)
                    frac >= 0.68f -> Color(0xFFFFC107)
                    else -> Color(0xFF2EE06D)
                }
                val lit = i < activeCount || i == peakIdx
                drawRoundRect(
                    color = if (lit) baseColor else baseColor.copy(alpha = 0.14f),
                    topLeft = Offset(i * (segW + gap), 0f),
                    size = Size(segW, size.height),
                    cornerRadius = CornerRadius(3f),
                )
            }
        }
        Text(
            text = String.format(Locale.ROOT, "%5.1f", rmsDb),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = if (isClipping) Color(0xFFFF4D4F) else Color(0xFFB0BAC5),
        )
    }
}

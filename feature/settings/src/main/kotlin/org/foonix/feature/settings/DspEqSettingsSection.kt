package org.foonix.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.foonix.core.model.DspChainConfig
import org.foonix.core.model.DspNodeConfig
import org.foonix.core.model.EqBand
import org.foonix.core.model.EqualiserConfig
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

private val EQ_10_BANDS = listOf(31.5f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
private val EQ_18_BANDS = listOf(20f, 31.5f, 50f, 80f, 125f, 200f, 315f, 500f, 800f, 1000f, 1600f, 2500f, 4000f, 6300f, 8000f, 10000f, 12500f, 16000f)
private val EQ_31_BANDS = listOf(
    20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f, 200f, 250f, 315f, 400f, 500f,
    630f, 800f, 1000f, 1250f, 1600f, 2000f, 2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f,
)

private val EQ_PRESETS: Map<String, List<Float>> = mapOf(
    "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    "Bass Boost" to listOf(5.5f, 4.5f, 3f, 1.5f, 0f, 0f, 0f, 0f, 0f, 0f),
    "Vocal" to listOf(-2f, -1.5f, -0.5f, 1.5f, 3.5f, 4f, 3f, 1f, 0f, -1f),
    "V-Shape" to listOf(4f, 3f, 1f, -1f, -2f, -1.5f, 0.5f, 2.5f, 3.5f, 4f),
    "Classical" to listOf(2f, 1.5f, 0.5f, 0f, -0.5f, -0.5f, 0f, 1f, 2f, 2.5f),
)

@Composable
fun DspEqSettingsSection(
    dspChain: DspChainConfig,
    savedChains: List<DspChainConfig>,
    eqConfig: EqualiserConfig,
    onUpdateDspChain: (DspChainConfig) -> Unit,
    onSaveNamedChain: (DspChainConfig) -> Unit,
    onUpdateEq: (EqualiserConfig) -> Unit,
    onImportAutoEqText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var bandCount by remember(eqConfig.bands.size) { mutableIntStateOf(eqConfig.bands.size.takeIf { it == 10 || it == 18 || it == 31 } ?: 10) }
    var parametricMode by remember { mutableStateOf(false) }
    var showAutoEqDialog by remember { mutableStateOf(false) }
    var showSaveChainDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // DSP Chain Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("DSP Chain: ${dspChain.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Switch(checked = dspChain.enabled, onCheckedChange = { onUpdateDspChain(dspChain.copy(enabled = it)) })
                }
                if (savedChains.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        savedChains.forEach { ch ->
                            FilterChip(
                                selected = ch.id == dspChain.id,
                                onClick = { onUpdateDspChain(ch) },
                                label = { Text(ch.name) },
                            )
                        }
                    }
                }
                dspChain.nodes.forEachIndexed { idx, node ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Switch(
                            checked = node.enabled,
                            onCheckedChange = { enabled ->
                                val next = dspChain.nodes.toMutableList()
                                next[idx] = node.copy(enabled = enabled)
                                onUpdateDspChain(dspChain.copy(nodes = next))
                            },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(node.displayName, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                val next = dspChain.nodes.toMutableList()
                                val tmp = next[idx - 1]
                                next[idx - 1] = next[idx]
                                next[idx] = tmp
                                onUpdateDspChain(dspChain.copy(nodes = next))
                            },
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                        }
                        IconButton(
                            enabled = idx < dspChain.nodes.lastIndex,
                            onClick = {
                                val next = dspChain.nodes.toMutableList()
                                val tmp = next[idx + 1]
                                next[idx + 1] = next[idx]
                                next[idx] = tmp
                                onUpdateDspChain(dspChain.copy(nodes = next))
                            },
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showSaveChainDialog = true }) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Text("Save Chain As...")
                    }
                }
            }
        }

        // Equaliser Card
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text("Equaliser (${bandCount}-Band)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Switch(checked = eqConfig.enabled, onCheckedChange = { onUpdateEq(eqConfig.copy(enabled = it)) })
                }

                // Frequency response curve canvas
                EqResponseCanvas(
                    bands = eqConfig.bands,
                    preampDb = eqConfig.preampDb,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(10, 18, 31).forEach { count ->
                        FilterChip(
                            selected = bandCount == count,
                            onClick = {
                                bandCount = count
                                val freqs = when (count) {
                                    18 -> EQ_18_BANDS
                                    31 -> EQ_31_BANDS
                                    else -> EQ_10_BANDS
                                }
                                onUpdateEq(eqConfig.copy(bands = freqs.map { EqBand(it, 0f, if (count == 31) 4.3f else 1.41f) }))
                            },
                            label = { Text("$count-band") },
                        )
                    }
                    FilterChip(
                        selected = parametricMode,
                        onClick = { parametricMode = !parametricMode },
                        label = { Text("Parametric Q") },
                    )
                    OutlinedButton(onClick = { showAutoEqDialog = true }) {
                        Icon(Icons.Default.FileUpload, contentDescription = null)
                        Text("Import AutoEQ")
                    }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EQ_PRESETS.forEach { (presetName, gains) ->
                        FilterChip(
                            selected = eqConfig.name == presetName,
                            onClick = {
                                val bands = EQ_10_BANDS.mapIndexed { idx, f -> EqBand(f, gains[idx], 1.41f) }
                                bandCount = 10
                                onUpdateEq(eqConfig.copy(name = presetName, bands = bands))
                            },
                            label = { Text(presetName) },
                        )
                    }
                }

                Text(
                    "Preamp: ${String.format(Locale.ROOT, "%+.1f dB", eqConfig.preampDb)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                )
                Slider(
                    value = eqConfig.preampDb,
                    onValueChange = { onUpdateEq(eqConfig.copy(preampDb = it)) },
                    valueRange = -12f..12f,
                )

                eqConfig.bands.forEachIndexed { idx, band ->
                    Column {
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                            Text(formatFreq(band.frequencyHz), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace))
                            Text(
                                String.format(Locale.ROOT, "%+.1f dB", band.gainDb) + if (parametricMode) " · Q ${String.format(Locale.ROOT, "%.2f", band.qFactor)}" else "",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            )
                        }
                        Slider(
                            value = band.gainDb,
                            onValueChange = { g ->
                                val next = eqConfig.bands.toMutableList()
                                next[idx] = band.copy(gainDb = g)
                                onUpdateEq(eqConfig.copy(name = "Custom", bands = next))
                            },
                            valueRange = -12f..12f,
                        )
                        if (parametricMode) {
                            Slider(
                                value = band.qFactor,
                                onValueChange = { q ->
                                    val next = eqConfig.bands.toMutableList()
                                    next[idx] = band.copy(qFactor = q)
                                    onUpdateEq(eqConfig.copy(name = "Custom", bands = next))
                                },
                                valueRange = 0.25f..10f,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showSaveChainDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveChainDialog = false },
            title = { Text("Save DSP Chain") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Chain Name") }, singleLine = true)
            },
            dismissButton = { TextButton(onClick = { showSaveChainDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val saved = dspChain.copy(
                        id = "chain_${UUID.randomUUID().toString().take(8)}",
                        name = name.ifBlank { "Custom Chain" },
                        updatedAtMs = System.currentTimeMillis(),
                    )
                    onSaveNamedChain(saved)
                    showSaveChainDialog = false
                }) { Text("Save") }
            },
        )
    }

    if (showAutoEqDialog) {
        var rawText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAutoEqDialog = false },
            title = { Text("Import AutoEQ Profile") },
            text = {
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Paste AutoEQ GraphicEQ / ParametricEQ text") },
                    minLines = 4,
                    maxLines = 8,
                )
            },
            dismissButton = { TextButton(onClick = { showAutoEqDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    onImportAutoEqText(rawText)
                    showAutoEqDialog = false
                }) { Text("Import") }
            },
        )
    }
}

@Composable
private fun EqResponseCanvas(
    bands: List<EqBand>,
    preampDb: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.background(Color(0xFF0E1116))) {
        val w = size.width
        val h = size.height
        val midY = h * 0.5f

        drawLine(Color(0x33FFFFFF), Offset(0f, midY), Offset(w, midY), 1.5f)
        drawLine(Color(0x18FFFFFF), Offset(0f, h * 0.25f), Offset(w, h * 0.25f), 1f)
        drawLine(Color(0x18FFFFFF), Offset(0f, h * 0.75f), Offset(w, h * 0.75f), 1f)

        val steps = 96
        val path = Path()
        val logMin = ln(20f)
        val logMax = ln(20000f)

        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val logFreq = logMin + (logMax - logMin) * t
            var totalDb = preampDb
            for (b in bands) {
                val dist = abs(logFreq - ln(b.frequencyHz.coerceAtLeast(20f)))
                val width = (1.1f / b.qFactor.coerceAtLeast(0.25f)).coerceIn(0.08f, 1.2f)
                totalDb += b.gainDb * exp(-(dist * dist) / (2f * width * width))
            }
            val x = t * w
            val y = (midY - (totalDb / 14f) * (h * 0.44f)).coerceIn(4f, h - 4f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(path, color = Color(0xFFF0A854), style = Stroke(width = 4f, cap = StrokeCap.Round))
    }
}

private fun formatFreq(hz: Float): String =
    if (hz >= 1000f) {
        val k = hz / 1000f
        if (k == k.toInt().toFloat()) "${k.toInt()} kHz" else String.format(Locale.ROOT, "%.1f kHz", k)
    } else if (hz == hz.toInt().toFloat()) "${hz.toInt()} Hz" else String.format(Locale.ROOT, "%.1f Hz", hz)

fun parseAutoEqText(raw: String, currentName: String = "AutoEQ"): EqualiserConfig? {
    var preamp = 0f
    val bands = mutableListOf<EqBand>()
    val preampRegex = Regex("""Preamp:\s*([+-]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)
    val filterRegex = Regex(
        """Filter\s+\d+:\s*ON\s+\S+\s+Fc\s+(\d+(?:\.\d+)?)\s*Hz\s+Gain\s+([+-]?\d+(?:\.\d+)?)\s*dB(?:\s+Q\s+(\d+(?:\.\d+)?))?""",
        RegexOption.IGNORE_CASE,
    )
    for (line in raw.lineSequence()) {
        preampRegex.find(line)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.let { preamp = it }
        filterRegex.find(line)?.let { m ->
            val fc = m.groupValues[1].toFloatOrNull() ?: return@let
            val gain = m.groupValues[2].toFloatOrNull() ?: return@let
            val q = m.groupValues.getOrNull(3)?.toFloatOrNull() ?: 1.41f
            bands.add(EqBand(frequencyHz = fc, gainDb = gain.coerceIn(-12f, 12f), qFactor = q.coerceIn(0.25f, 10f)))
        }
    }
    if (bands.isEmpty()) return null
    return EqualiserConfig(
        enabled = true,
        name = currentName,
        preampDb = preamp.coerceIn(-12f, 12f),
        bands = bands,
    )
}

val defaultDspChain: DspChainConfig = DspChainConfig(
    id = "default",
    name = "Default",
    enabled = true,
    nodes = listOf(
        DspNodeConfig("eq", "equaliser", "Equaliser", enabled = false),
        DspNodeConfig("soxr", "sox_resampler", "SoX Resampler", enabled = false),
        DspNodeConfig("soundtouch", "soundtouch", "SoundTouch (Tempo / Pitch)", enabled = false),
        DspNodeConfig("skipsilence", "skipsilence", "Skip Silence", enabled = false),
        DspNodeConfig("downmix_mono", "downmix_mono", "Downmix to Mono", enabled = false),
        DspNodeConfig("limiter", "limiter", "Peak Limiter", enabled = true),
    ),
)

package org.foonix.feature.visualiser

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import org.foonix.core.model.AudioAnalysisFrame
import org.foonix.core.model.WaveBarData

@Serializable
enum class VisualiserType(val displayName: String) {
    SPECTRUM("Spectrum"),
    SPECTROGRAM("Spectrogram"),
    OSCILLOSCOPE("Oscilloscope"),
    VU_METER("VU Meter"),
    WAVE_BAR("WaveBar"),
    PROJECT_M("ProjectM"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisualiserHostScreen(
    analysisFrameFlow: StateFlow<AudioAnalysisFrame>,
    waveBarData: WaveBarData? = null,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    onSeek: (Long) -> Unit = {},
    initialType: VisualiserType = VisualiserType.SPECTRUM,
    userProjectMPresetDir: String? = null,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val frame by analysisFrameFlow.collectAsState()
    var activeType by remember { mutableStateOf(initialType) }
    var showSettings by remember { mutableStateOf(false) }

    var spectrumSettings by remember { mutableStateOf(SpectrumSettings()) }
    var spectrogramSettings by remember { mutableStateOf(SpectrogramSettings()) }
    var scopeSettings by remember { mutableStateOf(OscilloscopeSettings()) }
    var vuSettings by remember { mutableStateOf(VuMeterSettings()) }
    var autoCycleProjectM by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14)),
    ) {
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    VisualiserType.entries.forEach { type ->
                        FilterChip(
                            selected = activeType == type,
                            onClick = { activeType = type },
                            label = { Text(type.displayName) },
                        )
                    }
                }
                IconButton(onClick = { showSettings = true }) {
                    Icon(Icons.Default.Tune, contentDescription = "Visualiser settings", tint = Color.White)
                }
                IconButton(onClick = onToggleFullscreen) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "Fullscreen", tint = Color.White)
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeType) {
                VisualiserType.SPECTRUM -> SpectrumVisualiser(
                    frame = frame,
                    settings = spectrumSettings,
                    modifier = Modifier.fillMaxSize(),
                )
                VisualiserType.SPECTROGRAM -> SpectrogramVisualiser(
                    frame = frame,
                    settings = spectrogramSettings,
                    modifier = Modifier.fillMaxSize(),
                )
                VisualiserType.OSCILLOSCOPE -> OscilloscopeVisualiser(
                    frame = frame,
                    settings = scopeSettings,
                    modifier = Modifier.fillMaxSize(),
                )
                VisualiserType.VU_METER -> VuMeterVisualiser(
                    frame = frame,
                    settings = vuSettings,
                    modifier = Modifier.fillMaxSize(),
                )
                VisualiserType.WAVE_BAR -> Box(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 48.dp),
                ) {
                    WaveBarVisualiser(
                        waveData = waveBarData,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        onSeek = onSeek,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                VisualiserType.PROJECT_M -> ProjectMVisualiser(
                    frame = frame,
                    userPresetDirectory = userProjectMPresetDir,
                    initialAutoCycle = autoCycleProjectM,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (isFullscreen) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                ) {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Tune, contentDescription = "Settings", tint = Color.White)
                    }
                    IconButton(onClick = onToggleFullscreen) {
                        Icon(Icons.Default.FullscreenExit, contentDescription = "Exit fullscreen", tint = Color.White)
                    }
                }
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "${activeType.displayName} Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                when (activeType) {
                    VisualiserType.SPECTRUM -> {
                        Text("Style", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SpectrumStyle.entries.forEach { st ->
                                FilterChip(
                                    selected = spectrumSettings.style == st,
                                    onClick = { spectrumSettings = spectrumSettings.copy(style = st) },
                                    label = { Text(st.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                )
                            }
                        }
                        Text("Theme", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SpectrumTheme.entries.forEach { theme ->
                                FilterChip(
                                    selected = spectrumSettings.theme == theme,
                                    onClick = { spectrumSettings = spectrumSettings.copy(theme = theme) },
                                    label = { Text(theme.label) },
                                )
                            }
                        }
                        Text("Bands: ${spectrumSettings.bandCount}")
                        Slider(
                            value = spectrumSettings.bandCount.toFloat(),
                            onValueChange = { spectrumSettings = spectrumSettings.copy(bandCount = it.toInt()) },
                            valueRange = 16f..128f,
                        )
                        Text("Min dB: ${spectrumSettings.minDb.toInt()} dB")
                        Slider(
                            value = spectrumSettings.minDb,
                            onValueChange = { spectrumSettings = spectrumSettings.copy(minDb = it) },
                            valueRange = -110f..-40f,
                        )
                        SettingSwitchRow("Peak Hold", spectrumSettings.peakHoldEnabled) {
                            spectrumSettings = spectrumSettings.copy(peakHoldEnabled = it)
                        }
                        SettingSwitchRow("Grid & Labels", spectrumSettings.showGrid) {
                            spectrumSettings = spectrumSettings.copy(showGrid = it, showLabels = it)
                        }
                    }

                    VisualiserType.SPECTROGRAM -> {
                        Text("Colormap", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SpectrogramColormap.entries.forEach { cm ->
                                FilterChip(
                                    selected = spectrogramSettings.colormap == cm,
                                    onClick = { spectrogramSettings = spectrogramSettings.copy(colormap = cm) },
                                    label = { Text(cm.label) },
                                )
                            }
                        }
                        SettingSwitchRow("Logarithmic Frequency Axis", spectrogramSettings.logFrequency) {
                            spectrogramSettings = spectrogramSettings.copy(logFrequency = it)
                        }
                        Text("Floor: ${spectrogramSettings.minDb.toInt()} dB")
                        Slider(
                            value = spectrogramSettings.minDb,
                            onValueChange = { spectrogramSettings = spectrogramSettings.copy(minDb = it) },
                            valueRange = -110f..-40f,
                        )
                    }

                    VisualiserType.OSCILLOSCOPE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OscilloscopeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = scopeSettings.mode == mode,
                                    onClick = { scopeSettings = scopeSettings.copy(mode = mode) },
                                    label = { Text(if (mode == OscilloscopeMode.STEREO) "Stereo" else "Mono Mix") },
                                )
                            }
                        }
                        SettingSwitchRow("Zero-Crossing Trigger", scopeSettings.zeroCrossTrigger) {
                            scopeSettings = scopeSettings.copy(zeroCrossTrigger = it)
                        }
                        SettingSwitchRow("Phosphor Glow", scopeSettings.phosphorGlow) {
                            scopeSettings = scopeSettings.copy(phosphorGlow = it)
                        }
                        Text("Gain: ${String.format("%.2fx", scopeSettings.gain)}")
                        Slider(
                            value = scopeSettings.gain,
                            onValueChange = { scopeSettings = scopeSettings.copy(gain = it) },
                            valueRange = 0.5f..3.0f,
                        )
                    }

                    VisualiserType.VU_METER -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VuMeterMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = vuSettings.mode == mode,
                                    onClick = { vuSettings = vuSettings.copy(mode = mode) },
                                    label = {
                                        Text(
                                            when (mode) {
                                                VuMeterMode.ANALOG_AND_LED -> "Analog + LED"
                                                VuMeterMode.ANALOG_ONLY -> "Analog"
                                                VuMeterMode.LED_ONLY -> "LED"
                                            },
                                        )
                                    },
                                )
                            }
                        }
                        Text("LED Segments: ${vuSettings.segments}")
                        Slider(
                            value = vuSettings.segments.toFloat(),
                            onValueChange = { vuSettings = vuSettings.copy(segments = it.toInt()) },
                            valueRange = 16f..40f,
                        )
                    }

                    VisualiserType.WAVE_BAR -> {
                        Text(
                            text = "Tap or drag horizontally on the waveform to seek. RMS peaks are drawn inside the outer peak envelope.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    VisualiserType.PROJECT_M -> {
                        SettingSwitchRow("Auto-Cycle Presets", autoCycleProjectM) {
                            autoCycleProjectM = it
                        }
                        Text(
                            text = "Bundled: ${ProjectMPresetLibrary.builtInPresets.size} OpenGL ES 3.0 shaders. User .glsl/.milk folder: ${userProjectMPresetDir ?: "Not set"}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

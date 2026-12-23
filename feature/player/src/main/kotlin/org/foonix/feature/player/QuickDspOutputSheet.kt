package org.foonix.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.foonix.core.model.DspChainConfig
import org.foonix.core.model.EqualiserConfig
import org.foonix.core.model.OutputBackend
import org.foonix.core.model.OutputConfig
import org.foonix.core.model.ReplayGainMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickDspOutputSheet(
    equaliser: EqualiserConfig,
    eqPresets: List<EqualiserConfig>,
    outputConfig: OutputConfig,
    dspChain: DspChainConfig,
    onToggleEqualiser: (Boolean) -> Unit,
    onSelectEqPreset: (EqualiserConfig) -> Unit,
    onReplayGainModeChange: (ReplayGainMode) -> Unit,
    onOutputBackendChange: (OutputBackend) -> Unit,
    onToggleDspNode: (nodeId: String, enabled: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Audio, DSP & Output", style = MaterialTheme.typography.titleLarge)

            // Equaliser quick control
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Equaliser", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Preset: ${equaliser.name} (${if (equaliser.enabled) "Active" else "Bypassed"})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = equaliser.enabled, onCheckedChange = onToggleEqualiser)
            }
            if (eqPresets.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(eqPresets, key = { it.id }) { preset ->
                        FilterChip(
                            selected = equaliser.id == preset.id,
                            onClick = { onSelectEqPreset(preset) },
                            label = { Text(preset.name) },
                        )
                    }
                }
            }

            HorizontalDivider()
            Text("ReplayGain Mode", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReplayGainMode.entries) { mode ->
                    FilterChip(
                        selected = outputConfig.replayGainMode == mode,
                        onClick = { onReplayGainModeChange(mode) },
                        label = { Text(replayGainLabel(mode)) },
                    )
                }
            }

            HorizontalDivider()
            Text("Output Backend", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OutputBackend.entries) { backend ->
                    FilterChip(
                        selected = outputConfig.backend == backend,
                        onClick = { onOutputBackendChange(backend) },
                        label = { Text(outputBackendLabel(backend)) },
                    )
                }
            }

            if (dspChain.nodes.isNotEmpty()) {
                HorizontalDivider()
                Text("DSP Chain (${dspChain.name})", style = MaterialTheme.typography.titleSmall)
                dspChain.nodes.forEach { node ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(node.displayName, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                node.type,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = node.enabled,
                            onCheckedChange = { onToggleDspNode(node.id, it) },
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun replayGainLabel(mode: ReplayGainMode): String = when (mode) {
    ReplayGainMode.OFF -> "Off"
    ReplayGainMode.TRACK -> "Track"
    ReplayGainMode.ALBUM -> "Album"
    ReplayGainMode.TRACK_PEAK_ONLY -> "Track Peak"
    ReplayGainMode.ALBUM_PEAK_ONLY -> "Album Peak"
}

internal fun outputBackendLabel(backend: OutputBackend): String = when (backend) {
    OutputBackend.AAUDIO_LOW_LATENCY -> "AAudio Low-Latency"
    OutputBackend.AAUDIO_BALANCED -> "AAudio Balanced"
    OutputBackend.USB_DAC_HIGH_RES -> "USB DAC Hi-Res"
    OutputBackend.OPENSL_ES -> "OpenSL ES"
    OutputBackend.AUDIO_TRACK -> "AudioTrack"
}

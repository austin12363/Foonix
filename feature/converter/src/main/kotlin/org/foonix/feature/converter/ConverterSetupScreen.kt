package org.foonix.feature.converter

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.ConflictPolicy
import org.foonix.core.model.ConversionMode
import org.foonix.core.model.ConversionRequest
import org.foonix.core.model.DspChainConfig
import org.foonix.core.model.EncoderProfile
import org.foonix.core.model.Track
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConverterSetupScreen(
    sourceTracks: List<Track>,
    profiles: List<EncoderProfile> = ConverterDefaults.builtInProfiles,
    initialOutputDirectory: String = "/storage/emulated/0/Music/Converted",
    availableDspChains: List<DspChainConfig> = emptyList(),
    onPickOutputDirectory: () -> Unit = {},
    onSaveProfile: (EncoderProfile) -> Unit = {},
    onDeleteProfile: (EncoderProfile) -> Unit = {},
    onStartConversion: (ConversionRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewHelper = remember { ConverterPathPreview() }
    var selectedProfile by remember(profiles) { mutableStateOf(profiles.firstOrNull() ?: ConverterDefaults.builtInProfiles.first()) }
    var outputDirectory by remember(initialOutputDirectory) { mutableStateOf(initialOutputDirectory) }
    var outputPattern by remember { mutableStateOf(ConverterDefaults.DEFAULT_OUTPUT_PATTERN) }
    var mode by remember { mutableStateOf(ConversionMode.SINGLE_FILE_PER_TRACK) }
    var conflictPolicy by remember { mutableStateOf(ConflictPolicy.RENAME) }
    var targetBitDepth by remember { mutableIntStateOf(0) }
    var targetSampleRate by remember { mutableIntStateOf(0) }
    var ditherEnabled by remember { mutableStateOf(false) }
    var preserveTags by remember { mutableStateOf(true) }
    var preserveCoverArt by remember { mutableStateOf(true) }
    var applyReplayGain by remember { mutableStateOf(false) }
    var applyDspChain by remember { mutableStateOf(false) }
    var selectedDspChainId by remember(availableDspChains) { mutableStateOf(availableDspChains.firstOrNull()?.id) }
    var parallelWorkers by remember { mutableIntStateOf(2) }
    var editingProfile by remember { mutableStateOf<EncoderProfile?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val previewItems = remember(sourceTracks, outputDirectory, outputPattern, selectedProfile, mode) {
        previewHelper.previewBatch(
            tracks = sourceTracks.take(5),
            outputDirectory = outputDirectory,
            pattern = outputPattern,
            profile = selectedProfile,
            mode = mode,
        )
    }
    val hasSource24Bit = remember(sourceTracks) { sourceTracks.any { it.bitDepth > 16 } }
    val ditherSuggested = previewHelper.recommendsDither(if (hasSource24Bit) 24 else 0, targetBitDepth)

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Audio Converter (${sourceTracks.size} tracks)") },
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(selectedProfile.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        previewHelper.describeProfileQuality(selectedProfile),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    enabled = sourceTracks.isNotEmpty(),
                    onClick = {
                        onStartConversion(
                            ConversionRequest(
                                id = UUID.randomUUID().toString(),
                                tracks = sourceTracks,
                                encoderProfile = selectedProfile,
                                outputDirectory = outputDirectory,
                                outputPattern = outputPattern,
                                mode = mode,
                                conflictPolicy = conflictPolicy,
                                preserveTags = preserveTags,
                                preserveCoverArt = preserveCoverArt,
                                applyReplayGain = applyReplayGain,
                                applyDspChain = applyDspChain,
                                dspChainId = if (applyDspChain) selectedDspChainId else null,
                                targetSampleRateHz = targetSampleRate,
                                targetBitDepth = targetBitDepth,
                                ditherEnabled = ditherEnabled,
                                parallelWorkers = parallelWorkers,
                            ),
                        )
                    },
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text("Convert")
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Source tracks summary
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Source Tracks (${sourceTracks.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    sourceTracks.take(4).forEach { track ->
                        Text(
                            text = "${track.primaryArtist.ifBlank { "Unknown" }} – ${track.title.ifBlank { track.fileName }} (${track.codec.uppercase()} ${if (track.bitDepth > 0) "${track.bitDepth}b" else ""})",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (sourceTracks.size > 4) {
                        Text("+ ${sourceTracks.size - 4} more tracks", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Encoder Profiles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Encoder Profile", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row {
                    IconButton(onClick = { editingProfile = selectedProfile }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit profile")
                    }
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add profile")
                    }
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                profiles.forEach { profile ->
                    FilterChip(
                        selected = selectedProfile.id == profile.id,
                        onClick = { selectedProfile = profile },
                        label = { Text(profile.name) },
                    )
                }
            }

            // Output directory & script pattern
            Text("Destination", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = outputDirectory,
                    onValueChange = { outputDirectory = it },
                    label = { Text("Output Folder") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = onPickOutputDirectory) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "Browse")
                }
            }
            OutlinedTextField(
                value = outputPattern,
                onValueChange = { outputPattern = it },
                label = { Text("Output Path Script (Fooyin Title Formatting)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            // Live Preview Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Live Path Preview", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (previewItems.isEmpty()) {
                        Text("No source tracks selected", style = MaterialTheme.typography.bodySmall)
                    } else {
                        previewItems.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (item.hasConflict) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = "Conflict",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                                Text(
                                    text = item.resolvedRelativePath,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Conversion Mode
            Text("Conversion Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConversionMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(m.displayLabel()) },
                    )
                }
            }

            // Conflict Policy
            Text("When Output Exists", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ConflictPolicy.SKIP, ConflictPolicy.OVERWRITE, ConflictPolicy.RENAME).forEach { policy ->
                    FilterChip(
                        selected = conflictPolicy == policy,
                        onClick = { conflictPolicy = policy },
                        label = { Text(policy.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            // Bit depth / sample rate / dither
            Text("Bit Depth & Resampling", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConverterDefaults.supportedBitDepths.forEach { bd ->
                    FilterChip(
                        selected = targetBitDepth == bd,
                        onClick = { targetBitDepth = bd },
                        label = { Text(if (bd == 0) "Source" else "$bd-bit") },
                    )
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConverterDefaults.supportedSampleRates.forEach { sr ->
                    FilterChip(
                        selected = targetSampleRate == sr,
                        onClick = { targetSampleRate = sr },
                        label = { Text(if (sr == 0) "Source Hz" else "${sr / 1000f} kHz".replace(".0 ", " ")) },
                    )
                }
            }
            ToggleLine(
                title = "TPDF Dither" + if (ditherSuggested) " (Recommended)" else "",
                checked = ditherEnabled,
                onCheckedChange = { ditherEnabled = it },
            )

            // Processing toggles
            Text("Processing & Metadata", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            ToggleLine("Preserve Metadata Tags", preserveTags) { preserveTags = it }
            ToggleLine("Embed / Copy Cover Art", preserveCoverArt) { preserveCoverArt = it }
            ToggleLine("Apply ReplayGain During Transcode", applyReplayGain) { applyReplayGain = it }
            ToggleLine("Apply DSP Chain During Transcode", applyDspChain) { applyDspChain = it }
            if (applyDspChain && availableDspChains.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    availableDspChains.forEach { chain ->
                        FilterChip(
                            selected = selectedDspChainId == chain.id,
                            onClick = { selectedDspChainId = chain.id },
                            label = { Text(chain.name) },
                        )
                    }
                }
            }

            // Parallel threads
            Text("Parallel Workers: $parallelWorkers", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Slider(
                value = parallelWorkers.toFloat(),
                onValueChange = { parallelWorkers = it.toInt() },
                valueRange = 1f..8f,
                steps = 6,
            )

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showCreateDialog || editingProfile != null) {
        EncoderProfileEditorDialog(
            initialProfile = editingProfile,
            onDismiss = {
                showCreateDialog = false
                editingProfile = null
            },
            onSave = { saved ->
                onSaveProfile(saved)
                selectedProfile = saved
            },
            onDuplicate = { dup ->
                onSaveProfile(dup)
                selectedProfile = dup
            },
            onDelete = { del ->
                onDeleteProfile(del)
                if (selectedProfile.id == del.id) {
                    selectedProfile = profiles.firstOrNull { it.id != del.id } ?: ConverterDefaults.builtInProfiles.first()
                }
            },
        )
    }
}

@Composable
private fun ToggleLine(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

package org.foonix.feature.converter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.foonix.core.model.EncoderProfile
import java.util.UUID

private val CODEC_PRESETS = listOf(
    Triple("flac", "flac", true),
    Triple("pcm_s16le", "wav", true),
    Triple("alac", "m4a", true),
    Triple("wavpack", "wv", true),
    Triple("libmp3lame", "mp3", false),
    Triple("aac", "m4a", false),
    Triple("libvorbis", "ogg", false),
    Triple("libopus", "opus", false),
    Triple("copy", "mka", true),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncoderProfileEditorDialog(
    initialProfile: EncoderProfile?,
    onDismiss: () -> Unit,
    onSave: (EncoderProfile) -> Unit,
    onDuplicate: ((EncoderProfile) -> Unit)? = null,
    onDelete: ((EncoderProfile) -> Unit)? = null,
) {
    var name by remember(initialProfile) { mutableStateOf(initialProfile?.name ?: "New Profile") }
    var codec by remember(initialProfile) { mutableStateOf(initialProfile?.codec ?: "flac") }
    var container by remember(initialProfile) { mutableStateOf(initialProfile?.container ?: "flac") }
    var extension by remember(initialProfile) { mutableStateOf(initialProfile?.extension ?: "flac") }
    var isLossless by remember(initialProfile) { mutableStateOf(initialProfile?.isLossless ?: true) }
    var bitrateKbps by remember(initialProfile) { mutableIntStateOf(initialProfile?.bitrateKbps ?: 192) }
    var qualityLevel by remember(initialProfile) { mutableFloatStateOf(initialProfile?.qualityLevel ?: 5f) }
    var sampleRateHz by remember(initialProfile) { mutableIntStateOf(initialProfile?.sampleRateHz ?: 0) }
    var bitDepth by remember(initialProfile) { mutableIntStateOf(initialProfile?.bitDepth ?: 0) }
    var channels by remember(initialProfile) { mutableIntStateOf(initialProfile?.channels ?: 0) }
    var vbr by remember(initialProfile) { mutableStateOf(initialProfile?.vbr ?: true) }
    var extraArgs by remember(initialProfile) { mutableStateOf(initialProfile?.extraArgs ?: "") }
    var codecMenuExpanded by remember { mutableStateOf(false) }

    fun buildProfile(newId: String? = null): EncoderProfile = EncoderProfile(
        id = newId ?: initialProfile?.id ?: "custom_${UUID.randomUUID().toString().take(8)}",
        name = name.trim().ifBlank { "Custom Profile" },
        codec = codec.trim(),
        container = container.trim(),
        extension = extension.trim().trimStart('.').ifBlank { "out" },
        isLossless = isLossless,
        bitrateKbps = if (isLossless) 0 else bitrateKbps,
        qualityLevel = qualityLevel,
        sampleRateHz = sampleRateHz,
        bitDepth = bitDepth,
        channels = channels,
        vbr = vbr,
        extraArgs = extraArgs.trim(),
        isBuiltIn = false,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialProfile == null) "Create Encoder Profile" else if (initialProfile.isBuiltIn) "Inspect / Duplicate Profile" else "Edit Encoder Profile")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Profile Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ExposedDropdownMenuBox(
                    expanded = codecMenuExpanded,
                    onExpandedChange = { codecMenuExpanded = it },
                ) {
                    OutlinedTextField(
                        value = codec,
                        onValueChange = { codec = it },
                        label = { Text("Codec") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = codecMenuExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = codecMenuExpanded,
                        onDismissRequest = { codecMenuExpanded = false },
                    ) {
                        CODEC_PRESETS.forEach { (c, ext, lossless) ->
                            DropdownMenuItem(
                                text = { Text("$c (.$ext)") },
                                onClick = {
                                    codec = c
                                    container = ext
                                    extension = ext
                                    isLossless = lossless
                                    codecMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = container,
                        onValueChange = { container = it },
                        label = { Text("Container") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = extension,
                        onValueChange = { extension = it.trimStart('.') },
                        label = { Text("Extension") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Lossless Codec")
                    Switch(checked = isLossless, onCheckedChange = { isLossless = it })
                }
                if (isLossless) {
                    Text("Compression / Quality Level: ${qualityLevel.toInt()}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = qualityLevel,
                        onValueChange = { qualityLevel = it },
                        valueRange = 0f..12f,
                        steps = 11,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Variable Bitrate (VBR)")
                        Switch(checked = vbr, onCheckedChange = { vbr = it })
                    }
                    Text("Target Bitrate: $bitrateKbps kbps", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = bitrateKbps.toFloat(),
                        onValueChange = { bitrateKbps = it.toInt() },
                        valueRange = 32f..320f,
                    )
                    Text("VBR Quality / Level: ${qualityLevel.toInt()}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = qualityLevel,
                        onValueChange = { qualityLevel = it },
                        valueRange = 0f..10f,
                        steps = 9,
                    )
                }

                Text("Sample Rate", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Auto", 44100 to "44.1k", 48000 to "48k", 96000 to "96k").forEach { (sr, label) ->
                        FilterChip(
                            selected = sampleRateHz == sr,
                            onClick = { sampleRateHz = sr },
                            label = { Text(label) },
                        )
                    }
                }

                Text("Channels", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Source", 1 to "Mono", 2 to "Stereo", 6 to "5.1").forEach { (ch, label) ->
                        FilterChip(
                            selected = channels == ch,
                            onClick = { channels = ch },
                            label = { Text(label) },
                        )
                    }
                }

                OutlinedTextField(
                    value = extraArgs,
                    onValueChange = { extraArgs = it },
                    label = { Text("Custom FFmpeg CLI Options") },
                    placeholder = { Text("-compression_level 8 -map_metadata 0") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )

                if (initialProfile != null && (onDuplicate != null || (onDelete != null && !initialProfile.isBuiltIn))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onDuplicate != null) {
                            TextButton(onClick = {
                                onDuplicate(
                                    buildProfile(newId = "custom_${UUID.randomUUID().toString().take(8)}")
                                        .copy(name = "$name (Copy)"),
                                )
                                onDismiss()
                            }) {
                                Text("Duplicate")
                            }
                        }
                        if (onDelete != null && !initialProfile.isBuiltIn) {
                            TextButton(onClick = {
                                onDelete(initialProfile)
                                onDismiss()
                            }) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(onClick = {
                val saveTarget = if (initialProfile?.isBuiltIn == true) {
                    buildProfile(newId = "custom_${UUID.randomUUID().toString().take(8)}")
                } else {
                    buildProfile()
                }
                onSave(saveTarget)
                onDismiss()
            }) {
                Text(if (initialProfile?.isBuiltIn == true) "Save as Copy" else "Save")
            }
        },
    )
}

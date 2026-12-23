package org.foonix.feature.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.FylLayout
import org.foonix.core.model.FylWidgetNode
import org.foonix.core.model.LibraryDirectory

@Composable
fun QuickSetupWizard(
    hasStoragePermission: Boolean,
    hasAllFilesAccess: Boolean,
    selectedDirectories: List<LibraryDirectory>,
    presets: List<FylLayout>,
    onRequestMediaPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onAddDirectory: () -> Unit,
    onRemoveDirectory: (LibraryDirectory) -> Unit,
    onFinish: (selectedPresetId: String) -> Unit,
    modifier: Modifier = Modifier,
    initialPresetId: String = presets.firstOrNull()?.id ?: "simple",
    presetPreview: (@Composable (FylLayout, Modifier) -> Unit)? = null,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var selectedPresetId by rememberSaveable { mutableStateOf(initialPresetId) }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Welcome to Foonix",
                style = MaterialTheme.typography.headlineMedium,
            )
            LinearProgressIndicator(
                progress = { (step + 1) / 3f },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = when (step) {
                    0 -> "Step 1 of 3 — Storage Access"
                    1 -> "Step 2 of 3 — Music Folders"
                    else -> "Step 3 of 3 — Choose Layout Preset"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (step) {
                    0 -> StoragePermissionStep(
                        hasStoragePermission = hasStoragePermission,
                        hasAllFilesAccess = hasAllFilesAccess,
                        onRequestMediaPermission = onRequestMediaPermission,
                        onRequestAllFilesAccess = onRequestAllFilesAccess,
                    )
                    1 -> MusicFoldersStep(
                        directories = selectedDirectories,
                        onAddDirectory = onAddDirectory,
                        onRemoveDirectory = onRemoveDirectory,
                    )
                    else -> PresetPickerStep(
                        presets = presets,
                        selectedPresetId = selectedPresetId,
                        onSelectPreset = { selectedPresetId = it },
                        presetPreview = presetPreview,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (step > 0) {
                    TextButton(onClick = { step-- }) { Text("Back") }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                Button(onClick = {
                    if (step < 2) {
                        step++
                    } else {
                        onFinish(selectedPresetId)
                    }
                }) {
                    Text(if (step < 2) "Next" else "Start Listening")
                }
            }
        }
    }
}

@Composable
private fun StoragePermissionStep(
    hasStoragePermission: Boolean,
    hasAllFilesAccess: Boolean,
    onRequestMediaPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
) {
    Text(
        "Foonix supports Dual Storage Mode for maximum codec, CUE sheet, archive, and tag-writing compatibility.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (hasAllFilesAccess) Icons.Default.CheckCircle else Icons.Default.Security,
                    contentDescription = null,
                    tint = if (hasAllFilesAccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("All Files Access (Recommended)", style = MaterialTheme.typography.titleSmall)
            }
            Text(
                "Enables direct native C++ playback, CUE sheets, ZIP/7z archives, TagLib writes, and batch conversion.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onRequestAllFilesAccess, enabled = !hasAllFilesAccess) {
                Text(if (hasAllFilesAccess) "Granted" else "Grant All Files Access")
            }
        }
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (hasStoragePermission) Icons.Default.CheckCircle else Icons.Default.Folder,
                    contentDescription = null,
                    tint = if (hasStoragePermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Media Audio / SAF Fallback", style = MaterialTheme.typography.titleSmall)
            }
            Text(
                "Read-only media access and Storage Access Framework folders if you prefer scoped permissions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onRequestMediaPermission, enabled = !hasStoragePermission) {
                Text(if (hasStoragePermission) "Granted" else "Grant Audio Permission")
            }
        }
    }
}

@Composable
private fun MusicFoldersStep(
    directories: List<LibraryDirectory>,
    onAddDirectory: () -> Unit,
    onRemoveDirectory: (LibraryDirectory) -> Unit,
) {
    Text(
        "Add one or more folders containing your music library. Subfolders, archives, and CUE sheets are scanned automatically.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = onAddDirectory) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Add Music Folder")
    }
    if (directories.isEmpty()) {
        Text(
            "No folders selected yet. You can also add them later in Settings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(directories, key = { it.path }) { dir ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(dir.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                dir.path,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { onRemoveDirectory(dir) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetPickerStep(
    presets: List<FylLayout>,
    selectedPresetId: String,
    onSelectPreset: (String) -> Unit,
    presetPreview: (@Composable (FylLayout, Modifier) -> Unit)?,
) {
    Text(
        "Pick a starting layout inspired by Fooyin v0.16.2. You can customize every pane later in the Layout Editor.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 152.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(presets, key = { it.id }) { preset ->
            val selected = preset.id == selectedPresetId
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (selected) 2.dp else 0.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RoundedCornerShape(12.dp),
                    )
                    .clickable { onSelectPreset(preset.id) },
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val previewMod = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                    if (presetPreview != null) {
                        presetPreview(preset, previewMod)
                    } else {
                        FallbackWireframePreview(preset, previewMod)
                    }
                    Text(preset.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        preset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun FallbackWireframePreview(
    layout: FylLayout,
    modifier: Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val pane = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier = modifier) {
        fun draw(node: FylWidgetNode, x: Float, y: Float, w: Float, h: Float) {
            if (node.children.isNotEmpty()) {
                val horiz = node.type.contains("Horizontal", true) || node.orientation.equals("horizontal", true)
                val sum = node.children.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(0.01f)
                var cur = if (horiz) x else y
                node.children.forEach { child ->
                    val frac = (child.weight / sum).coerceAtLeast(0.1f)
                    if (horiz) {
                        draw(child, cur, y, (w * frac - 3f).coerceAtLeast(2f), h)
                        cur += w * frac
                    } else {
                        draw(child, x, cur, w, (h * frac - 3f).coerceAtLeast(2f))
                        cur += h * frac
                    }
                }
            } else {
                val color = if (node.type == "PlayerControls" || node.type == "WaveBar") {
                    primary.copy(alpha = 0.7f)
                } else {
                    pane
                }
                drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(4f, 4f))
            }
        }
        draw(layout.root, 0f, 0f, size.width, size.height)
    }
}

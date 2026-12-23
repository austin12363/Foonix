package org.foonix.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.foonix.core.model.QuickTagPreset
import java.util.UUID

val defaultQuickTagPresets: List<QuickTagPreset> = listOf(
    QuickTagPreset("qt_rating", "Rating", "RATING", listOf("1", "2", "3", "4", "5"), appendMode = false, sortOrder = 0),
    QuickTagPreset("qt_mood", "Mood", "MOOD", listOf("Chill", "Focus", "Energetic", "Melancholic", "Workout"), appendMode = true, sortOrder = 1),
    QuickTagPreset("qt_genre", "Genre", "GENRE", listOf("Rock", "Jazz", "Electronic", "Classical", "Hip-Hop", "Ambient"), appendMode = true, sortOrder = 2),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickTaggerScreen(
    selectedTrackCount: Int,
    presets: List<QuickTagPreset> = defaultQuickTagPresets,
    onApplyTag: (field: String, value: String, append: Boolean) -> Unit = { _, _, _ -> },
    onSavePreset: (QuickTagPreset) -> Unit = {},
    onDeletePreset: (QuickTagPreset) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var editingPreset by remember { mutableStateOf<QuickTagPreset?>(null) }
    var showNewDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Quick Tagger ($selectedTrackCount selected)") },
                actions = {
                    IconButton(onClick = { showNewDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add preset")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(presets.sortedBy { it.sortOrder }, key = { it.id }) { preset ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(preset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Field: ${preset.tagField} · ${if (preset.appendMode) "Append" else "Replace"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row {
                                IconButton(onClick = { editingPreset = preset }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit preset")
                                }
                                IconButton(onClick = { onDeletePreset(preset) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete preset")
                                }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            preset.values.forEach { value ->
                                AssistChip(
                                    onClick = { onApplyTag(preset.tagField, value, preset.appendMode) },
                                    label = { Text(value) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewDialog || editingPreset != null) {
        val current = editingPreset
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var field by remember(current) { mutableStateOf(current?.tagField ?: "MOOD") }
        var valuesText by remember(current) { mutableStateOf(current?.values?.joinToString(", ") ?: "") }
        var appendMode by remember(current) { mutableStateOf(current?.appendMode ?: true) }

        AlertDialog(
            onDismissRequest = {
                showNewDialog = false
                editingPreset = null
            },
            title = { Text(if (current == null) "New QuickTag Preset" else "Edit QuickTag Preset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Preset Name") }, singleLine = true)
                    OutlinedTextField(value = field, onValueChange = { field = it.uppercase() }, label = { Text("Tag Field") }, singleLine = true)
                    OutlinedTextField(value = valuesText, onValueChange = { valuesText = it }, label = { Text("Values (comma-separated)") })
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Append to existing values")
                        Switch(checked = appendMode, onCheckedChange = { appendMode = it })
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNewDialog = false
                    editingPreset = null
                }) { Text("Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    onSavePreset(
                        QuickTagPreset(
                            id = current?.id ?: "qt_${UUID.randomUUID().toString().take(8)}",
                            name = name.ifBlank { field },
                            tagField = field.ifBlank { "COMMENT" },
                            values = valuesText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                            appendMode = appendMode,
                            sortOrder = current?.sortOrder ?: presets.size,
                        ),
                    )
                    showNewDialog = false
                    editingPreset = null
                }) { Text("Save") }
            },
        )
    }
}

package org.foonix.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.RunServicePreset
import java.util.UUID

val defaultRunServicePresets: List<RunServicePreset> = listOf(
    RunServicePreset(
        id = "rs_share_text",
        name = "Share Track Info",
        actionType = "share",
        targetTemplate = "Now listening: [%artist% - ]%title%[ (%album%)]",
        description = "Share formatted track text via Android share sheet",
    ),
    RunServicePreset(
        id = "rs_search_web",
        name = "Search Lyrics on Web",
        actionType = "uri",
        targetTemplate = "https://duckduckgo.com/?q=%artist%+%title%+lyrics",
        description = "Opens browser URI with Fooyin title formatting",
    ),
    RunServicePreset(
        id = "rs_send_intent",
        name = "External Tag Lookup",
        actionType = "intent",
        targetTemplate = "android.intent.action.WEB_SEARCH:%album artist% %album%",
        description = "Launches Android search intent",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunServicesScreen(
    presets: List<RunServicePreset> = defaultRunServicePresets,
    onRunPreset: (RunServicePreset) -> Unit = {},
    onSavePreset: (RunServicePreset) -> Unit = {},
    onDeletePreset: (RunServicePreset) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf<RunServicePreset?>(null) }
    var creating by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Run Services") },
                actions = {
                    IconButton(onClick = { creating = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add service preset")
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(presets, key = { it.id }) { preset ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(preset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${preset.actionType.uppercase()} · ${if (preset.usePerTrack) "Per track" else "Batch"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                preset.targetTemplate,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { editing = preset }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit")
                        }
                        IconButton(onClick = { onDeletePreset(preset) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                        IconButton(onClick = { onRunPreset(preset) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Run")
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        val current = editing
        var name by remember(current) { mutableStateOf(current?.name ?: "") }
        var actionType by remember(current) { mutableStateOf(current?.actionType ?: "share") }
        var template by remember(current) { mutableStateOf(current?.targetTemplate ?: "") }
        var description by remember(current) { mutableStateOf(current?.description ?: "") }
        var perTrack by remember(current) { mutableStateOf(current?.usePerTrack ?: true) }

        AlertDialog(
            onDismissRequest = {
                creating = false
                editing = null
            },
            title = { Text(if (current == null) "New Run Service" else "Edit Run Service") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("share", "uri", "intent").forEach { type ->
                            FilterChip(
                                selected = actionType == type,
                                onClick = { actionType = type },
                                label = { Text(type.uppercase()) },
                            )
                        }
                    }
                    OutlinedTextField(value = template, onValueChange = { template = it }, label = { Text("URI / Intent / Text Template") })
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, singleLine = true)
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Execute per track")
                        Switch(checked = perTrack, onCheckedChange = { perTrack = it })
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    creating = false
                    editing = null
                }) { Text("Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    onSavePreset(
                        RunServicePreset(
                            id = current?.id ?: "rs_${UUID.randomUUID().toString().take(8)}",
                            name = name.ifBlank { "Custom Service" },
                            actionType = actionType,
                            targetTemplate = template,
                            description = description,
                            usePerTrack = perTrack,
                        ),
                    )
                    creating = false
                    editing = null
                }) { Text("Save") }
            },
        )
    }
}

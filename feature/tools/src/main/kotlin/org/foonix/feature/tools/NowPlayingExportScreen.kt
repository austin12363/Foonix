package org.foonix.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp

data class NowPlayingExportConfig(
    val fileExportEnabled: Boolean = false,
    val outputFilePath: String = "/storage/emulated/0/Music/now_playing.txt",
    val scriptTemplate: String = "[%artist% - ]%title%[ (%album%)]",
    val broadcastEnabled: Boolean = true,
    val broadcastAction: String = "org.foonix.NOW_PLAYING_CHANGED",
    val httpServerEnabled: Boolean = false,
    val httpPort: Int = 8765,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingExportScreen(
    initialConfig: NowPlayingExportConfig = NowPlayingExportConfig(),
    onSave: (NowPlayingExportConfig) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var fileEnabled by remember(initialConfig) { mutableStateOf(initialConfig.fileExportEnabled) }
    var filePath by remember(initialConfig) { mutableStateOf(initialConfig.outputFilePath) }
    var template by remember(initialConfig) { mutableStateOf(initialConfig.scriptTemplate) }
    var broadcastEnabled by remember(initialConfig) { mutableStateOf(initialConfig.broadcastEnabled) }
    var broadcastAction by remember(initialConfig) { mutableStateOf(initialConfig.broadcastAction) }
    var httpEnabled by remember(initialConfig) { mutableStateOf(initialConfig.httpServerEnabled) }
    var httpPortText by remember(initialConfig) { mutableStateOf(initialConfig.httpPort.toString()) }

    val parsedPort = httpPortText.toIntOrNull()?.coerceIn(1024, 65535) ?: 8765

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Now Playing Export") }) },
        bottomBar = {
            Button(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                onClick = {
                    onSave(
                        NowPlayingExportConfig(
                            fileExportEnabled = fileEnabled,
                            outputFilePath = filePath.trim(),
                            scriptTemplate = template,
                            broadcastEnabled = broadcastEnabled,
                            broadcastAction = broadcastAction.trim(),
                            httpServerEnabled = httpEnabled,
                            httpPort = parsedPort,
                        ),
                    )
                },
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Text("Save Export Settings")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("File Output", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Switch(checked = fileEnabled, onCheckedChange = { fileEnabled = it })
                    }
                    OutlinedTextField(
                        value = filePath,
                        onValueChange = { filePath = it },
                        label = { Text("Output File Path") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = template,
                        onValueChange = { template = it },
                        label = { Text("Fooyin Script Template") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Android Broadcast Intent", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Switch(checked = broadcastEnabled, onCheckedChange = { broadcastEnabled = it })
                    }
                    OutlinedTextField(
                        value = broadcastAction,
                        onValueChange = { broadcastAction = it },
                        label = { Text("Intent Action Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Sends extras: artist, title, album, duration_ms, position_ms, is_playing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Embedded HTTP / JSON Server", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Switch(checked = httpEnabled, onCheckedChange = { httpEnabled = it })
                    }
                    OutlinedTextField(
                        value = httpPortText,
                        onValueChange = { httpPortText = it.filter(Char::isDigit) },
                        label = { Text("Port (1024–65535)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "Live JSON endpoint: http://127.0.0.1:$parsedPort/now-playing.json",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

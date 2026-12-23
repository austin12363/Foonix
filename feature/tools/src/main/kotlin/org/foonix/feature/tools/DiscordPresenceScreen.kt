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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

data class DiscordPresenceConfig(
    val enabled: Boolean = false,
    val relayGatewayUrl: String = "wss://gateway.discord.gg/?v=10&encoding=json",
    val authToken: String = "",
    val detailsTemplate: String = "%title%",
    val stateTemplate: String = "by %artist% · %album%",
    val showAlbumArt: Boolean = true,
    val showWhenPaused: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscordPresenceScreen(
    initialConfig: DiscordPresenceConfig = DiscordPresenceConfig(),
    onSave: (DiscordPresenceConfig) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var enabled by remember(initialConfig) { mutableStateOf(initialConfig.enabled) }
    var gatewayUrl by remember(initialConfig) { mutableStateOf(initialConfig.relayGatewayUrl) }
    var token by remember(initialConfig) { mutableStateOf(initialConfig.authToken) }
    var details by remember(initialConfig) { mutableStateOf(initialConfig.detailsTemplate) }
    var state by remember(initialConfig) { mutableStateOf(initialConfig.stateTemplate) }
    var showArt by remember(initialConfig) { mutableStateOf(initialConfig.showAlbumArt) }
    var showPaused by remember(initialConfig) { mutableStateOf(initialConfig.showWhenPaused) }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Discord Rich Presence") }) },
        bottomBar = {
            Button(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                onClick = {
                    onSave(DiscordPresenceConfig(enabled, gatewayUrl, token, details, state, showArt, showPaused))
                },
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Text("Save Presence Settings")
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
                        Text("Enable Discord RPC Relay", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                    OutlinedTextField(
                        value = gatewayUrl,
                        onValueChange = { gatewayUrl = it },
                        label = { Text("Relay / Gateway URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Relay Auth Token (Optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Display Templates (Fooyin Title Formatting)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = { Text("Details Line") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = state,
                        onValueChange = { state = it },
                        label = { Text("State Line") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Show Album Artwork")
                        Switch(checked = showArt, onCheckedChange = { showArt = it })
                    }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Show Presence While Paused")
                        Switch(checked = showPaused, onCheckedChange = { showPaused = it })
                    }
                }
            }
        }
    }
}

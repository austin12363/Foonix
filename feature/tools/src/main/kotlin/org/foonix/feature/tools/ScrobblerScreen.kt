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
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import org.foonix.core.model.ScrobbleEntry
import org.foonix.core.model.ScrobbleServiceType

data class ScrobbleAccountConfig(
    val service: ScrobbleServiceType,
    val enabled: Boolean = false,
    val username: String = "",
    val apiTokenOrKey: String = "",
    val sendNowPlaying: Boolean = true,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScrobblerScreen(
    accounts: List<ScrobbleAccountConfig> = ScrobbleServiceType.entries.map { ScrobbleAccountConfig(it) },
    pendingQueue: List<ScrobbleEntry> = emptyList(),
    onSaveAccount: (ScrobbleAccountConfig) -> Unit = {},
    onTestAccount: (ScrobbleServiceType) -> Unit = {},
    onRetryQueue: () -> Unit = {},
    onClearQueue: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Scrobbler") }) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(accounts, key = { it.service.name }) { account ->
                var enabled by remember(account) { mutableStateOf(account.enabled) }
                var username by remember(account) { mutableStateOf(account.username) }
                var token by remember(account) { mutableStateOf(account.apiTokenOrKey) }
                var nowPlaying by remember(account) { mutableStateOf(account.sendNowPlaying) }

                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = when (account.service) {
                                    ScrobbleServiceType.LAST_FM -> "Last.fm"
                                    ScrobbleServiceType.LIBRE_FM -> "Libre.fm"
                                    ScrobbleServiceType.LISTENBRAINZ -> "ListenBrainz"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Switch(checked = enabled, onCheckedChange = {
                                enabled = it
                                onSaveAccount(account.copy(enabled = it, username = username, apiTokenOrKey = token, sendNowPlaying = nowPlaying))
                            })
                        }
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            label = {
                                Text(if (account.service == ScrobbleServiceType.LISTENBRAINZ) "User Token" else "Session / API Key")
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Send Now Playing updates", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = nowPlaying, onCheckedChange = { nowPlaying = it })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onTestAccount(account.service) }) {
                                Icon(Icons.Default.Send, contentDescription = null)
                                Text("Test")
                            }
                            Button(onClick = {
                                onSaveAccount(ScrobbleAccountConfig(account.service, enabled, username, token, nowPlaying))
                            }) {
                                Text("Save")
                            }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Offline Pending Queue (${pendingQueue.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = onRetryQueue, enabled = pendingQueue.isNotEmpty()) {
                                    Icon(Icons.Default.Refresh, contentDescription = null)
                                    Text("Retry")
                                }
                                OutlinedButton(onClick = onClearQueue, enabled = pendingQueue.isNotEmpty()) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null)
                                    Text("Clear")
                                }
                            }
                        }
                        if (pendingQueue.isEmpty()) {
                            Text("All scrobbles synced.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            items(pendingQueue, key = { it.id }) { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("${entry.artist} – ${entry.title}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${entry.service.name} · Attempts: ${entry.attempts}" + (entry.lastError?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.lastError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

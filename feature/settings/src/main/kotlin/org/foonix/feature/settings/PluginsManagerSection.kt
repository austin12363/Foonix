package org.foonix.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import org.foonix.core.model.PluginCategory
import org.foonix.core.model.PluginSetting
import org.foonix.core.model.PluginSettingType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginsManagerSection(
    plugins: List<FooyinPluginEntry> = PluginCatalog41.allPlugins,
    externalPlugins: List<ExternalPluginInfo> = emptyList(),
    onTogglePlugin: (pluginId: String, enabled: Boolean) -> Unit = { _, _ -> },
    onUpdatePluginSetting: (pluginId: String, key: String, value: String) -> Unit = { _, _, _ -> },
    onRescanExternalPlugins: () -> Unit = {},
    onToggleExternalPlugin: (packageName: String, enabled: Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var configuring by remember { mutableStateOf<FooyinPluginEntry?>(null) }

    val filtered = remember(plugins, query) {
        if (query.isBlank()) plugins
        else plugins.filter {
            it.descriptor.name.contains(query, ignoreCase = true) ||
                it.upstreamName.contains(query, ignoreCase = true) ||
                it.descriptor.description.contains(query, ignoreCase = true) ||
                it.descriptor.category.name.contains(query, ignoreCase = true)
        }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { it.descriptor.category }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text("Search ${plugins.size} Fooyin v0.16.2 plugins") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        PluginCategory.entries.forEach { category ->
            val list = grouped[category].orEmpty()
            if (list.isNotEmpty()) {
                item(key = "hdr_${category.name}") {
                    Text(
                        text = "${category.name} (${list.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    )
                }
                items(list, key = { it.descriptor.id }) { entry ->
                    val desc = entry.descriptor
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(desc.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    AssistChip(
                                        onClick = {},
                                        label = {
                                            Text(
                                                entry.upstreamName,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                            )
                                        },
                                    )
                                }
                                Text(
                                    desc.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (desc.isConfigurable) {
                                IconButton(onClick = { configuring = entry }) {
                                    Icon(Icons.Default.Settings, contentDescription = "Configure ${desc.name}")
                                }
                            }
                            Switch(
                                checked = desc.isEnabled,
                                onCheckedChange = { onTogglePlugin(desc.id, it) },
                            )
                        }
                    }
                }
            }
        }

        // Companion-APK / Script Plugin SDK Section
        item {
            Spacer(Modifier.height(8.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Default.Extension, contentDescription = null)
                            Text("Companion-APK & Script Plugin SDK", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = onRescanExternalPlugins) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Text("Scan")
                        }
                    }
                    Text(
                        "Discovers external APKs declaring org.foonix.plugin.ACTION_REGISTER and sandboxed script plugins in /Foonix/plugins/.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (externalPlugins.isEmpty()) {
                        Text("No external plugins installed.", style = MaterialTheme.typography.labelMedium)
                    } else {
                        externalPlugins.forEach { ext ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${ext.name} v${ext.version}", style = MaterialTheme.typography.bodyMedium)
                                    Text("${ext.kind} · ${ext.packageName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = ext.enabled,
                                    onCheckedChange = { onToggleExternalPlugin(ext.packageName, it) },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    configuring?.let { active ->
        ModalBottomSheet(onDismissRequest = { configuring = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("${active.descriptor.name} Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Upstream: ${active.upstreamName} · v${active.descriptor.version} · ${active.descriptor.license}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                active.descriptor.settings.forEach { setting ->
                    DynamicPluginSettingControl(
                        setting = setting,
                        onValueChange = { next ->
                            onUpdatePluginSetting(active.descriptor.id, setting.key, next)
                        },
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun DynamicPluginSettingControl(
    setting: PluginSetting,
    onValueChange: (String) -> Unit,
) {
    var localValue by remember(setting) { mutableStateOf(setting.currentValue) }
    when (setting.type) {
        PluginSettingType.BOOLEAN -> {
            val checked = localValue.toBooleanStrictOrNull() ?: false
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(setting.title, style = MaterialTheme.typography.bodyMedium)
                Switch(checked = checked, onCheckedChange = {
                    localValue = it.toString()
                    onValueChange(localValue)
                })
            }
        }
        PluginSettingType.INT -> {
            val min = setting.minValue ?: 0f
            val max = setting.maxValue ?: 100f
            val num = localValue.toFloatOrNull() ?: min
            Column {
                Text("${setting.title}: ${num.toInt()}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = num.coerceIn(min, max),
                    onValueChange = {
                        localValue = it.toInt().toString()
                        onValueChange(localValue)
                    },
                    valueRange = min..max,
                )
            }
        }
        PluginSettingType.FLOAT -> {
            val min = setting.minValue ?: 0f
            val max = setting.maxValue ?: 10f
            val num = localValue.toFloatOrNull() ?: min
            Column {
                Text("${setting.title}: ${String.format("%.2f", num)}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = num.coerceIn(min, max),
                    onValueChange = {
                        localValue = it.toString()
                        onValueChange(localValue)
                    },
                    valueRange = min..max,
                )
            }
        }
        PluginSettingType.ENUM -> {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(setting.title, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    setting.options.forEach { opt ->
                        FilterChip(
                            selected = localValue == opt,
                            onClick = {
                                localValue = opt
                                onValueChange(opt)
                            },
                            label = { Text(opt) },
                        )
                    }
                }
            }
        }
        PluginSettingType.STRING, PluginSettingType.PATH, PluginSettingType.COLOR -> {
            OutlinedTextField(
                value = localValue,
                onValueChange = {
                    localValue = it
                    onValueChange(it)
                },
                label = { Text(setting.title) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

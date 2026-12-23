package org.foonix.core.plugins

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.foonix.core.database.PluginStateDao
import org.foonix.core.database.PluginStateEntity
import org.foonix.core.model.PluginCategory
import org.foonix.core.model.PluginDescriptor

data class ManagedPluginState(
    val plugin: FoonixPlugin,
    val enabled: Boolean = true,
    val priority: Int = plugin.defaultPriority,
    val settings: Map<String, String> = plugin.defaultSettings.associate { it.key to it.defaultValue },
) {
    fun toDescriptor(): PluginDescriptor = plugin.descriptor.copy(
        isEnabled = enabled,
        settings = plugin.defaultSettings.map { s ->
            s.copy(currentValue = settings[s.key] ?: s.defaultValue)
        },
    )
}

class PluginManager(
    private val pluginStateDao: PluginStateDao? = null,
    private val registry: PluginRegistry = PluginRegistry,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _states = MutableStateFlow(buildInitialMap())
    val states: StateFlow<Map<String, ManagedPluginState>> = _states.asStateFlow()

    private fun buildInitialMap(): Map<String, ManagedPluginState> =
        registry.allPlugins().associate { plugin ->
            plugin.id to ManagedPluginState(plugin = plugin)
        }

    fun refreshFromRegistry() {
        val current = _states.value.toMutableMap()
        registry.allPlugins().forEach { plugin ->
            if (plugin.id !in current) {
                current[plugin.id] = ManagedPluginState(plugin = plugin)
            }
        }
        _states.value = current
    }

    suspend fun loadPersistedStates() {
        val dao = pluginStateDao ?: return
        val updated = buildInitialMap().toMutableMap()
        for (plugin in registry.allPlugins()) {
            val saved = dao.getById(plugin.id) ?: continue
            val decoded = runCatching {
                json.decodeFromString<Map<String, String>>(saved.settingsJson)
            }.getOrDefault(emptyMap())
            val priority = decoded[KEY_PRIORITY]?.toIntOrNull() ?: plugin.defaultPriority
            val cleanSettings = plugin.defaultSettings.associate { it.key to it.defaultValue }.toMutableMap()
            decoded.forEach { (k, v) -> if (k != KEY_PRIORITY) cleanSettings[k] = v }
            updated[plugin.id] = ManagedPluginState(
                plugin = plugin,
                enabled = saved.enabled,
                priority = priority,
                settings = cleanSettings,
            )
        }
        _states.value = updated
    }

    fun observeDescriptors(category: PluginCategory? = null): Flow<List<PluginDescriptor>> =
        _states.map { map ->
            map.values
                .filter { category == null || it.plugin.category == category }
                .sortedWith(compareBy({ it.priority }, { it.plugin.descriptor.name }))
                .map { it.toDescriptor() }
        }

    fun isEnabled(pluginId: String): Boolean = _states.value[pluginId]?.enabled ?: false

    fun getSetting(pluginId: String, key: String, default: String = ""): String =
        _states.value[pluginId]?.settings?.get(key) ?: default

    fun getPriority(pluginId: String): Int =
        _states.value[pluginId]?.priority ?: 100

    suspend fun setEnabled(pluginId: String, enabled: Boolean) {
        val existing = _states.value[pluginId] ?: return
        val next = existing.copy(enabled = enabled)
        updateState(next)
    }

    suspend fun setPriority(pluginId: String, priority: Int) {
        val existing = _states.value[pluginId] ?: return
        val next = existing.copy(priority = priority)
        updateState(next)
    }

    suspend fun setSetting(pluginId: String, key: String, value: String) {
        val existing = _states.value[pluginId] ?: return
        val nextSettings = existing.settings.toMutableMap().apply { put(key, value) }
        val next = existing.copy(settings = nextSettings)
        updateState(next)
    }

    private suspend fun updateState(next: ManagedPluginState) {
        val mutable = _states.value.toMutableMap()
        mutable[next.plugin.id] = next
        _states.value = mutable

        val payload = next.settings.toMutableMap().apply {
            put(KEY_PRIORITY, next.priority.toString())
        }
        pluginStateDao?.upsert(
            PluginStateEntity(
                pluginId = next.plugin.id,
                enabled = next.enabled,
                settingsJson = json.encodeToString(payload),
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    companion object {
        private const val KEY_PRIORITY = "__foonix_priority__"
    }
}

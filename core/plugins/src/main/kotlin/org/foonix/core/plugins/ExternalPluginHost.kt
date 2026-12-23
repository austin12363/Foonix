package org.foonix.core.plugins

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.foonix.core.model.PluginCategory
import org.foonix.core.model.PluginDescriptor
import org.foonix.core.model.PluginSetting
import java.io.File

@Serializable
data class SandboxedPluginManifest(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val author: String = "External",
    val description: String = "",
    val category: PluginCategory = PluginCategory.TOOLS,
    val actionType: String = "run_service",
    val scriptTemplate: String = "",
    val settings: List<PluginSetting> = emptyList(),
)

data class DiscoveredExternalPlugin(
    val packageName: String,
    val componentName: String,
    val label: String,
    val isCompanionApk: Boolean = true,
)

class ExternalPluginHost(
    private val registry: PluginRegistry = PluginRegistry,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun discoverCompanionApks(context: Context): List<DiscoveredExternalPlugin> {
        val intent = Intent(ACTION_REGISTER_PLUGIN)
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val resolved = runCatching {
            pm.queryIntentServices(intent, PackageManager.GET_META_DATA)
        }.getOrDefault(emptyList())

        return resolved.map { info ->
            val pkg = info.serviceInfo.packageName
            val cls = info.serviceInfo.name
            val label = info.loadLabel(pm).toString().ifBlank { pkg }
            DiscoveredExternalPlugin(
                packageName = pkg,
                componentName = cls,
                label = label,
                isCompanionApk = true,
            )
        }
    }

    fun loadSandboxedManifest(manifestJson: String): Result<FoonixPlugin> = runCatching {
        val manifest = json.decodeFromString<SandboxedPluginManifest>(manifestJson)
        require(manifest.id.matches(VALID_ID_REGEX)) { "Invalid plugin id: ${manifest.id}" }
        require(manifest.category in ALLOWED_SANDBOX_CATEGORIES) {
            "Category ${manifest.category} is not allowed for sandboxed JSON plugins"
        }

        val plugin: FoonixPlugin = when (manifest.category) {
            PluginCategory.LYRICS, PluginCategory.ONLINE -> BuiltInIntegrationPlugin(
                id = "ext_${manifest.id}",
                upstreamId = manifest.id,
                androidCapability = manifest.actionType,
                requiresNetwork = manifest.category == PluginCategory.ONLINE || manifest.category == PluginCategory.LYRICS,
                descriptor = PluginDescriptor(
                    id = "ext_${manifest.id}",
                    name = manifest.name,
                    version = manifest.version,
                    author = manifest.author,
                    description = manifest.description,
                    category = manifest.category,
                    isBuiltIn = false,
                    settings = manifest.settings,
                ),
            )
            else -> BuiltInToolPlugin(
                id = "ext_${manifest.id}",
                upstreamId = manifest.id,
                actionId = manifest.actionType,
                descriptor = PluginDescriptor(
                    id = "ext_${manifest.id}",
                    name = manifest.name,
                    version = manifest.version,
                    author = manifest.author,
                    description = manifest.description,
                    category = manifest.category,
                    isBuiltIn = false,
                    settings = manifest.settings,
                ),
            )
        }
        registry.registerExternal(plugin)
        plugin
    }

    fun loadSandboxedDirectory(dir: File): List<FoonixPlugin> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && f.extension.equals("json", ignoreCase = true) }
            .orEmpty()
            .mapNotNull { file ->
                runCatching { loadSandboxedManifest(file.readText(Charsets.UTF_8)).getOrNull() }.getOrNull()
            }
    }

    companion object {
        const val ACTION_REGISTER_PLUGIN = "org.foonix.plugin.ACTION_REGISTER"
        private val VALID_ID_REGEX = Regex("^[a-z][a-z0-9_.-]{1,63}$")
        private val ALLOWED_SANDBOX_CATEGORIES = setOf(
            PluginCategory.TAGGING,
            PluginCategory.LYRICS,
            PluginCategory.ONLINE,
            PluginCategory.TOOLS,
        )
    }
}

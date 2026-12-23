package org.foonix.core.plugins

import org.foonix.core.model.OutputBackend
import org.foonix.core.model.PluginCategory
import org.foonix.core.model.PluginDescriptor
import org.foonix.core.model.PluginSetting

sealed interface FoonixPlugin {
    val id: String
    val upstreamId: String
    val descriptor: PluginDescriptor
    val category: PluginCategory
        get() = descriptor.category
    val defaultPriority: Int
        get() = 100
    val defaultSettings: List<PluginSetting>
        get() = descriptor.settings
}

interface AudioOutputPlugin : FoonixPlugin {
    val backend: OutputBackend
    val supportsExclusiveMode: Boolean
    val supportsHighRes: Boolean
}

interface DecoderPlugin : FoonixPlugin {
    val supportedExtensions: List<String>
    val isArchiveContainer: Boolean
        get() = false
    val isVirtualDisc: Boolean
        get() = false
}

interface DspPlugin : FoonixPlugin {
    val dspNodeType: String
    val supportsOfflineProcessing: Boolean
        get() = true
}

interface VisualiserPlugin : FoonixPlugin {
    val widgetId: String
    val targetFps: Int
        get() = 60
}

interface ToolPlugin : FoonixPlugin {
    val actionId: String
    val supportsBatchSelection: Boolean
        get() = true
}

interface IntegrationPlugin : FoonixPlugin {
    val androidCapability: String
    val requiresNetwork: Boolean
        get() = false
}

internal data class BuiltInAudioOutputPlugin(
    override val id: String,
    override val upstreamId: String,
    override val descriptor: PluginDescriptor,
    override val backend: OutputBackend,
    override val supportsExclusiveMode: Boolean = false,
    override val supportsHighRes: Boolean = true,
    override val defaultPriority: Int = 100,
) : AudioOutputPlugin

internal data class BuiltInDecoderPlugin(
    override val id: String,
    override val upstreamId: String,
    override val descriptor: PluginDescriptor,
    override val supportedExtensions: List<String>,
    override val isArchiveContainer: Boolean = false,
    override val isVirtualDisc: Boolean = false,
    override val defaultPriority: Int = 100,
) : DecoderPlugin

internal data class BuiltInDspPlugin(
    override val id: String,
    override val upstreamId: String,
    override val descriptor: PluginDescriptor,
    override val dspNodeType: String,
    override val supportsOfflineProcessing: Boolean = true,
    override val defaultPriority: Int = 100,
) : DspPlugin

internal data class BuiltInVisualiserPlugin(
    override val id: String,
    override val upstreamId: String,
    override val descriptor: PluginDescriptor,
    override val widgetId: String,
    override val targetFps: Int = 60,
    override val defaultPriority: Int = 100,
) : VisualiserPlugin

internal data class BuiltInToolPlugin(
    override val id: String,
    override val upstreamId: String,
    override val descriptor: PluginDescriptor,
    override val actionId: String,
    override val supportsBatchSelection: Boolean = true,
    override val defaultPriority: Int = 100,
) : ToolPlugin

internal data class BuiltInIntegrationPlugin(
    override val id: String,
    override val upstreamId: String,
    override val descriptor: PluginDescriptor,
    override val androidCapability: String,
    override val requiresNetwork: Boolean = false,
    override val defaultPriority: Int = 100,
) : IntegrationPlugin

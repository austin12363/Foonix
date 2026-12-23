package org.foonix.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PluginCategory {
    OUTPUT,
    INPUT,
    DSP,
    VISUALISER,
    LIBRARY,
    LYRICS,
    ONLINE,
    TAGGING,
    TOOLS,
    SYSTEM,
    UI,
}

@Serializable
enum class PluginSettingType {
    BOOLEAN,
    INT,
    FLOAT,
    STRING,
    ENUM,
    PATH,
    COLOR,
}

@Serializable
data class PluginSetting(
    val key: String,
    val title: String,
    val description: String = "",
    val type: PluginSettingType,
    val defaultValue: String = "",
    val currentValue: String = defaultValue,
    val minValue: Float? = null,
    val maxValue: Float? = null,
    val step: Float? = null,
    val options: List<String> = emptyList(),
)

@Serializable
data class PluginDescriptor(
    val id: String,
    val name: String,
    val version: String = "0.16.2",
    val author: String = "Foonix",
    val description: String = "",
    val category: PluginCategory,
    val isBuiltIn: Boolean = true,
    val isEnabled: Boolean = true,
    val isLoaded: Boolean = true,
    val isConfigurable: Boolean = true,
    val license: String = "GPL-3.0",
    val settings: List<PluginSetting> = emptyList(),
)

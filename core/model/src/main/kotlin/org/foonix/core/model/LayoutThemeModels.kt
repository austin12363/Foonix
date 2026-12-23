package org.foonix.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    AMOLED,
}

@Serializable
data class ThemeConfig(
    val mode: ThemeMode = ThemeMode.DARK,
    val useDynamicColors: Boolean = true,
    val seedColorHex: String = "#E06C2F",
    val accentColorHex: String = "#F0A854",
    val fontScale: Float = 1.0f,
    val compactMode: Boolean = false,
    val cornerRadiusDp: Int = 12,
    val showCoverArtBlur: Boolean = true,
    val localeTag: String = "",
)

@Serializable
data class FylWidgetNode(
    val id: String,
    val type: String,
    val title: String = "",
    val weight: Float = 1f,
    val minSizeDp: Int = 0,
    val orientation: String = "vertical",
    val properties: Map<String, String> = emptyMap(),
    val children: List<FylWidgetNode> = emptyList(),
)

@Serializable
data class FylLayout(
    val id: String,
    val name: String,
    val description: String = "",
    val isBuiltIn: Boolean = false,
    val root: FylWidgetNode,
    val updatedAtMs: Long = 0L,
)

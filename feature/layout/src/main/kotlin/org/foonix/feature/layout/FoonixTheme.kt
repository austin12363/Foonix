package org.foonix.feature.layout

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.foonix.core.model.ThemeConfig
import org.foonix.core.model.ThemeMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

val LocalFoonixThemeConfig = staticCompositionLocalOf { ThemeConfig() }

data class ExtractedAlbumPalette(
    val dominant: Color,
    val vibrant: Color,
    val muted: Color,
)

/**
 * Pure-Kotlin color quantizer for extracting dominant/vibrant accent colors from album artwork
 * without external Palette dependencies.
 */
object AlbumArtColorExtractor {

    fun extractAccentFromBitmap(bitmap: Bitmap, maxDimension: Int = 48): Color? {
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        val scale = max(1f, max(bitmap.width, bitmap.height) / maxDimension.toFloat())
        val w = (bitmap.width / scale).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height / scale).roundToInt().coerceAtLeast(1)
        val scaled = if (w == bitmap.width && h == bitmap.height) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, w, h, true)
        }
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()
        return extractAccentColor(pixels)
    }

    fun extractAccentColor(argbPixels: IntArray): Color? =
        extractPalette(argbPixels)?.vibrant

    fun extractPalette(argbPixels: IntArray): ExtractedAlbumPalette? {
        if (argbPixels.isEmpty()) return null
        data class Bucket(var count: Int = 0, var r: Long = 0, var g: Long = 0, var b: Long = 0)
        val buckets = HashMap<Int, Bucket>()

        // Sample up to ~2500 pixels for fast quantization
        val step = max(1, argbPixels.size / 2500)
        var i = 0
        while (i < argbPixels.size) {
            val px = argbPixels[i]
            val a = (px ushr 24) and 0xFF
            if (a >= 128) {
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                // 4-bit per channel quantization (4096 bins)
                val key = ((r ushr 4) shl 8) or ((g ushr 4) shl 4) or (b ushr 4)
                val bucket = buckets.getOrPut(key) { Bucket() }
                bucket.count++
                bucket.r += r
                bucket.g += g
                bucket.b += b
            }
            i += step
        }

        if (buckets.isEmpty()) return null

        val swatches = buckets.values.map { b ->
            val rf = (b.r / b.count).toFloat() / 255f
            val gf = (b.g / b.count).toFloat() / 255f
            val bf = (b.b / b.count).toFloat() / 255f
            val hsl = rgbToHsl(rf, gf, bf)
            Triple(Color(rf, gf, bf, 1f), b.count, hsl)
        }

        val dominant = swatches.maxByOrNull { it.second }?.first ?: return null
        val vibrant = swatches
            .filter { (_, _, hsl) -> hsl[2] in 0.2f..0.82f }
            .maxByOrNull { (_, count, hsl) ->
                val satScore = hsl[1] * hsl[1] * 2.5f
                val lightScore = 1f - abs(hsl[2] - 0.52f) * 1.4f
                val popScore = (count.toFloat() / argbPixels.size).coerceAtMost(0.35f) + 0.1f
                satScore * lightScore * popScore
            }?.first ?: dominant

        val muted = swatches
            .filter { (_, _, hsl) -> hsl[2] in 0.15f..0.7f && hsl[1] < 0.5f }
            .maxByOrNull { it.second }?.first ?: dominant

        return ExtractedAlbumPalette(dominant = dominant, vibrant = vibrant, muted = muted)
    }

    private fun rgbToHsl(r: Float, g: Float, b: Float): FloatArray {
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f
        if (delta < 1e-5f) return floatArrayOf(0f, 0f, l)
        val s = if (l > 0.5f) delta / (2f - maxC - minC) else delta / (maxC + minC)
        val h = when (maxC) {
            r -> ((g - b) / delta + (if (g < b) 6f else 0f)) / 6f
            g -> ((b - r) / delta + 2f) / 6f
            else -> ((r - g) / delta + 4f) / 6f
        }
        return floatArrayOf(h, s, l)
    }
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFFE06C2F)): Color {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLongOrNull(16) ?: return fallback
    return when (clean.length) {
        6 -> Color(0xFF000000L or parsed)
        8 -> Color(parsed)
        else -> fallback
    }
}

fun Color.toHexString(): String {
    val argb = toArgb() and 0xFFFFFF
    return "#%06X".format(argb)
}

private fun blend(a: Color, b: Color, ratio: Float): Color {
    val r = ratio.coerceIn(0f, 1f)
    return Color(
        red = a.red * (1f - r) + b.red * r,
        green = a.green * (1f - r) + b.green * r,
        blue = a.blue * (1f - r) + b.blue * r,
        alpha = 1f,
    )
}

private fun contrastOn(bg: Color): Color =
    if (bg.luminance() > 0.45f) Color(0xFF141414) else Color(0xFFFFFFFF)

fun buildFoonixColorScheme(
    config: ThemeConfig,
    isDark: Boolean,
    albumArtAccent: Color? = null,
    dynamicScheme: ColorScheme? = null,
): ColorScheme {
    val effectiveSeed = albumArtAccent ?: parseHexColor(config.seedColorHex, Color(0xFFE06C2F))
    val effectiveAccent = albumArtAccent?.let { blend(it, Color.White, if (isDark) 0.2f else 0f) }
        ?: parseHexColor(config.accentColorHex, Color(0xFFF0A854))

    val useDynamic = config.useDynamicColors && albumArtAccent == null && dynamicScheme != null
    val base = when {
        useDynamic -> dynamicScheme!!
        isDark -> {
            val primary = blend(effectiveSeed, Color.White, 0.22f)
            val secondary = blend(effectiveAccent, Color(0xFF282830), 0.15f)
            darkColorScheme(
                primary = primary,
                onPrimary = contrastOn(primary),
                primaryContainer = blend(effectiveSeed, Color(0xFF121216), 0.62f),
                onPrimaryContainer = blend(effectiveSeed, Color.White, 0.80f),
                secondary = secondary,
                onSecondary = contrastOn(secondary),
                secondaryContainer = blend(effectiveAccent, Color(0xFF18181E), 0.72f),
                onSecondaryContainer = blend(effectiveAccent, Color.White, 0.78f),
                tertiary = blend(effectiveSeed, Color(0xFF64B5F6), 0.45f),
                background = Color(0xFF121215),
                onBackground = Color(0xFFECECF1),
                surface = Color(0xFF17171B),
                onSurface = Color(0xFFECECF1),
                surfaceVariant = Color(0xFF24242B),
                onSurfaceVariant = Color(0xFFB8B8C4),
                outline = Color(0xFF3E3E48),
                outlineVariant = Color(0xFF2C2C34),
            )
        }
        else -> {
            val primary = blend(effectiveSeed, Color(0xFF101014), 0.08f)
            lightColorScheme(
                primary = primary,
                onPrimary = contrastOn(primary),
                primaryContainer = blend(effectiveSeed, Color.White, 0.78f),
                onPrimaryContainer = blend(effectiveSeed, Color.Black, 0.55f),
                secondary = effectiveAccent,
                onSecondary = contrastOn(effectiveAccent),
                secondaryContainer = blend(effectiveAccent, Color.White, 0.80f),
                onSecondaryContainer = blend(effectiveAccent, Color.Black, 0.55f),
                background = Color(0xFFFAF9F7),
                onBackground = Color(0xFF18181B),
                surface = Color(0xFFFFFFFF),
                onSurface = Color(0xFF18181B),
                surfaceVariant = Color(0xFFF0EEEA),
                onSurfaceVariant = Color(0xFF52525B),
                outline = Color(0xFFC8C5BE),
                outlineVariant = Color(0xFFE4E1DA),
            )
        }
    }

    return if (config.mode == ThemeMode.AMOLED) {
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0A0A0C),
            surfaceContainer = Color(0xFF111114),
            surfaceContainerHigh = Color(0xFF18181D),
            surfaceContainerHighest = Color(0xFF202026),
        )
    } else {
        base
    }
}

private fun scaledTypography(scale: Float): Typography {
    val s = scale.coerceIn(0.8f, 1.35f)
    val d = Typography()
    return Typography(
        displayLarge = d.displayLarge.copy(fontSize = d.displayLarge.fontSize * s),
        displayMedium = d.displayMedium.copy(fontSize = d.displayMedium.fontSize * s),
        headlineLarge = d.headlineLarge.copy(fontSize = d.headlineLarge.fontSize * s),
        headlineMedium = d.headlineMedium.copy(fontSize = d.headlineMedium.fontSize * s),
        headlineSmall = d.headlineSmall.copy(fontSize = d.headlineSmall.fontSize * s),
        titleLarge = d.titleLarge.copy(fontSize = d.titleLarge.fontSize * s),
        titleMedium = d.titleMedium.copy(fontSize = d.titleMedium.fontSize * s),
        titleSmall = d.titleSmall.copy(fontSize = d.titleSmall.fontSize * s),
        bodyLarge = d.bodyLarge.copy(fontSize = d.bodyLarge.fontSize * s),
        bodyMedium = d.bodyMedium.copy(fontSize = d.bodyMedium.fontSize * s),
        bodySmall = d.bodySmall.copy(fontSize = d.bodySmall.fontSize * s),
        labelLarge = d.labelLarge.copy(fontSize = d.labelLarge.fontSize * s),
        labelMedium = d.labelMedium.copy(fontSize = d.labelMedium.fontSize * s),
        labelSmall = d.labelSmall.copy(fontSize = d.labelSmall.fontSize * s),
    )
}

@Composable
fun FoonixTheme(
    config: ThemeConfig = ThemeConfig(),
    albumArtAccent: Color? = null,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (config.mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.SYSTEM -> systemDark
    }

    val context = LocalContext.current
    val dynamicScheme = if (config.useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    val colorScheme = buildFoonixColorScheme(
        config = config,
        isDark = isDark,
        albumArtAccent = albumArtAccent,
        dynamicScheme = dynamicScheme,
    )

    val r = config.cornerRadiusDp.coerceIn(0, 28)
    val shapes = Shapes(
        small = RoundedCornerShape((r * 0.65f).dp),
        medium = RoundedCornerShape(r.dp),
        large = RoundedCornerShape((r * 1.4f).dp),
    )

    CompositionLocalProvider(LocalFoonixThemeConfig provides config) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = scaledTypography(config.fontScale),
            shapes = shapes,
            content = content,
        )
    }
}

private val AccentSwatches = listOf(
    "#E06C2F" to "Ember",
    "#5B8DEF" to "Vision",
    "#26A69A" to "Teal",
    "#AB47BC" to "Orchid",
    "#EF5350" to "Crimson",
    "#66BB6A" to "Sage",
    "#F0A854" to "Amber",
    "#78909C" to "Obsidian",
)

@Composable
fun ThemePaletteEditor(
    config: ThemeConfig,
    onConfigChange: (ThemeConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Theme Mode", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = config.mode == mode,
                    onClick = { onConfigChange(config.copy(mode = mode)) },
                    label = {
                        Text(
                            when (mode) {
                                ThemeMode.SYSTEM -> "System"
                                ThemeMode.LIGHT -> "Light"
                                ThemeMode.DARK -> "Dark"
                                ThemeMode.AMOLED -> "AMOLED"
                            },
                        )
                    },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Material You Dynamic Colors", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Use wallpaper colors on Android 12+",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config.useDynamicColors,
                onCheckedChange = { onConfigChange(config.copy(useDynamicColors = it)) },
            )
        }

        Text("Seed & Accent Palette", style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(AccentSwatches) { (hex, _) ->
                val color = parseHexColor(hex)
                val selected = config.seedColorHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                            shape = CircleShape,
                        )
                        .clickable {
                            onConfigChange(
                                config.copy(
                                    seedColorHex = hex,
                                    accentColorHex = hex,
                                    useDynamicColors = false,
                                ),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Selected",
                            tint = contrastOn(color),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Cover Art Blur Background", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Tint Now Playing behind artwork",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config.showCoverArtBlur,
                onCheckedChange = { onConfigChange(config.copy(showCoverArtBlur = it)) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Compact Density", style = MaterialTheme.typography.bodyLarge)
            Switch(
                checked = config.compactMode,
                onCheckedChange = { onConfigChange(config.copy(compactMode = it)) },
            )
        }

        Column {
            Text(
                "Font Scale: ${(config.fontScale * 100).roundToInt()}%",
                style = MaterialTheme.typography.bodyMedium,
            )
            Slider(
                value = config.fontScale,
                onValueChange = { onConfigChange(config.copy(fontScale = it)) },
                valueRange = 0.85f..1.30f,
                steps = 8,
            )
        }

        Column {
            Text(
                "Corner Radius: ${config.cornerRadiusDp} dp",
                style = MaterialTheme.typography.bodyMedium,
            )
            Slider(
                value = config.cornerRadiusDp.toFloat(),
                onValueChange = { onConfigChange(config.copy(cornerRadiusDp = it.roundToInt())) },
                valueRange = 0f..24f,
                steps = 11,
            )
        }

        Spacer(Modifier.height(4.dp))
    }
}

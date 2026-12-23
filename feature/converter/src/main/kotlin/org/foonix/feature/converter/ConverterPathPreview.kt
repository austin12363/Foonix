package org.foonix.feature.converter

import org.foonix.core.model.ConversionMode
import org.foonix.core.model.EncoderProfile
import org.foonix.core.model.Track
import org.foonix.core.scripting.FormatContext
import org.foonix.core.scripting.TitleFormatter
import java.util.Locale

data class PathPreviewItem(
    val track: Track,
    val resolvedRelativePath: String,
    val resolvedFullPath: String,
    val hasConflict: Boolean = false,
)

object ConverterDefaults {
    const val DEFAULT_OUTPUT_PATTERN = "[%album artist% - ]%album%/[%track%. ]%title%"

    val builtInProfiles: List<EncoderProfile> = listOf(
        EncoderProfile(
            id = "builtin_flac",
            name = "FLAC (Level 5)",
            codec = "flac",
            container = "flac",
            extension = "flac",
            isLossless = true,
            qualityLevel = 5f,
            isBuiltIn = true,
        ),
        EncoderProfile(
            id = "builtin_wav",
            name = "WAV (PCM)",
            codec = "pcm_s16le",
            container = "wav",
            extension = "wav",
            isLossless = true,
            bitDepth = 16,
            isBuiltIn = true,
        ),
        EncoderProfile(
            id = "builtin_alac",
            name = "ALAC (M4A)",
            codec = "alac",
            container = "ipod",
            extension = "m4a",
            isLossless = true,
            isBuiltIn = true,
        ),
        EncoderProfile(
            id = "builtin_wavpack",
            name = "WavPack (Hybrid/Lossless)",
            codec = "wavpack",
            container = "wv",
            extension = "wv",
            isLossless = true,
            qualityLevel = 2f,
            isBuiltIn = true,
        ),
        EncoderProfile(
            id = "builtin_mp3_v0",
            name = "MP3 (LAME V0 VBR)",
            codec = "libmp3lame",
            container = "mp3",
            extension = "mp3",
            isLossless = false,
            qualityLevel = 0f,
            bitrateKbps = 245,
            vbr = true,
            isBuiltIn = true,
        ),
        EncoderProfile(
            id = "builtin_aac_256",
            name = "AAC (256 kbps)",
            codec = "aac",
            container = "ipod",
            extension = "m4a",
            isLossless = false,
            bitrateKbps = 256,
            vbr = false,
            isBuiltIn = true,
        ),
        EncoderProfile(
            id = "builtin_vorbis_q6",
            name = "Ogg Vorbis (Q6)",
            codec = "libvorbis",
            container = "ogg",
            extension = "ogg",
            isLossless = false,
            qualityLevel = 6f,
            bitrateKbps = 192,
            vbr = true,
            isBuiltIn = true,
        ),
        EncoderProfile(
            id = "builtin_opus_128",
            name = "Opus (128 kbps VBR)",
            codec = "libopus",
            container = "opus",
            extension = "opus",
            isLossless = false,
            bitrateKbps = 128,
            vbr = true,
            isBuiltIn = true,
        ),
        EncoderProfile(
            id = "builtin_custom_ffmpeg",
            name = "Custom FFmpeg",
            codec = "copy",
            container = "mka",
            extension = "mka",
            isLossless = true,
            extraArgs = "-map_metadata 0",
            isBuiltIn = true,
        ),
    )

    val supportedBitDepths: List<Int> = listOf(0, 16, 24, 32)
    val supportedSampleRates: List<Int> = listOf(0, 44100, 48000, 88200, 96000, 176400, 192000)
    val supportedChannels: List<Int> = listOf(0, 1, 2, 6, 8)
}

class ConverterPathPreview(
    private val formatter: TitleFormatter = TitleFormatter(),
) {
    fun sanitizeSegment(segment: String): String {
        return segment
            .replace(Regex("[\\\\:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.')
            .ifBlank { "Track" }
    }

    fun sanitizeRelativePath(raw: String): String {
        val normalized = raw.replace('\\', '/')
        val parts = normalized.split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .map { sanitizeSegment(it) }
        return if (parts.isEmpty()) "output" else parts.joinToString("/")
    }

    fun resolveTrackPath(
        track: Track,
        outputDirectory: String,
        pattern: String,
        profile: EncoderProfile,
        mode: ConversionMode = ConversionMode.SINGLE_FILE_PER_TRACK,
        index: Int = 0,
        total: Int = 1,
    ): String {
        val effectivePattern = pattern.ifBlank { ConverterDefaults.DEFAULT_OUTPUT_PATTERN }
        val ext = profile.extension.trimStart('.').ifBlank { "out" }
        val formatted = formatter.format(
            script = effectivePattern,
            track = track,
            context = FormatContext(listIndex = index, listTotal = total),
        )
        val cleanRel = sanitizeRelativePath(formatted)
        val relWithMode = when (mode) {
            ConversionMode.MULTI_TRACK_IMAGE_CUE -> {
                val parent = cleanRel.substringBeforeLast('/', "")
                val albumBase = sanitizeSegment(track.album.ifBlank { "AlbumImage" })
                if (parent.isEmpty()) "$albumBase.$ext" else "$parent/$albumBase.$ext"
            }
            ConversionMode.SINGLE_MERGED_FILE -> {
                val albumBase = sanitizeSegment(track.album.ifBlank { "MergedOutput" })
                "$albumBase.$ext"
            }
            ConversionMode.GENERATE_PREVIEW -> "${cleanRel}_preview.$ext"
            ConversionMode.SINGLE_FILE_PER_TRACK -> "$cleanRel.$ext"
        }
        val cleanDir = outputDirectory.trimEnd('/', '\\')
        return if (cleanDir.isEmpty()) relWithMode else "$cleanDir/$relWithMode"
    }

    fun previewBatch(
        tracks: List<Track>,
        outputDirectory: String,
        pattern: String,
        profile: EncoderProfile,
        mode: ConversionMode = ConversionMode.SINGLE_FILE_PER_TRACK,
    ): List<PathPreviewItem> {
        val seen = mutableSetOf<String>()
        return tracks.mapIndexed { idx, track ->
            val full = resolveTrackPath(
                track = track,
                outputDirectory = outputDirectory,
                pattern = pattern,
                profile = profile,
                mode = mode,
                index = idx,
                total = tracks.size,
            )
            val cleanDir = outputDirectory.trimEnd('/', '\\')
            val rel = if (cleanDir.isNotEmpty() && full.startsWith("$cleanDir/")) {
                full.removePrefix("$cleanDir/")
            } else {
                full
            }
            val key = full.lowercase(Locale.ROOT)
            val conflict = !seen.add(key)
            PathPreviewItem(
                track = track,
                resolvedRelativePath = rel,
                resolvedFullPath = full,
                hasConflict = conflict,
            )
        }
    }

    fun describeProfileQuality(profile: EncoderProfile): String {
        return when {
            profile.codec == "copy" -> "Stream copy / custom args"
            profile.isLossless && profile.bitDepth > 0 -> "Lossless ${profile.bitDepth}-bit"
            profile.isLossless && profile.codec == "flac" -> "Lossless (Level ${profile.qualityLevel.toInt()})"
            profile.isLossless -> "Lossless"
            profile.vbr && profile.codec == "libmp3lame" -> "VBR V${profile.qualityLevel.toInt()} (~${profile.bitrateKbps} kbps)"
            profile.vbr && profile.codec == "libvorbis" -> "VBR Q${profile.qualityLevel.toInt()} (~${profile.bitrateKbps} kbps)"
            profile.bitrateKbps > 0 -> "${profile.bitrateKbps} kbps ${if (profile.vbr) "VBR" else "CBR"}"
            else -> "Quality ${profile.qualityLevel}"
        }
    }

    fun recommendsDither(sourceBitDepth: Int, targetBitDepth: Int): Boolean {
        return targetBitDepth in 1..23 && (sourceBitDepth == 0 || sourceBitDepth > targetBitDepth)
    }

    fun formatEta(progress: Float, elapsedMs: Long): String {
        if (progress <= 0.01f || elapsedMs <= 0L) return "--:--"
        val totalEstMs = (elapsedMs / progress).toLong()
        val remainingSec = ((totalEstMs - elapsedMs) / 1000L).coerceAtLeast(0L)
        val m = remainingSec / 60L
        val s = remainingSec % 60L
        return if (m >= 60L) {
            String.format(Locale.ROOT, "%dh %02dm", m / 60L, m % 60L)
        } else {
            String.format(Locale.ROOT, "%d:%02d", m, s)
        }
    }
}

fun ConversionMode.displayLabel(): String = when (this) {
    ConversionMode.SINGLE_FILE_PER_TRACK -> "Multi-Track (1 file each)"
    ConversionMode.MULTI_TRACK_IMAGE_CUE -> "Album Image + CUE"
    ConversionMode.SINGLE_MERGED_FILE -> "Single Merged File"
    ConversionMode.GENERATE_PREVIEW -> "Generate Preview"
}

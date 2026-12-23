package org.foonix.core.model

import kotlinx.serialization.Serializable

@Serializable
data class LyricsLine(
    val timestampMs: Long = -1L,
    val text: String,
    val translation: String? = null,
)

@Serializable
data class LyricsDocument(
    val trackKey: String,
    val title: String = "",
    val artist: String = "",
    val source: String = "",
    val isSynced: Boolean = false,
    val offsetMs: Long = 0L,
    val rawText: String = "",
    val lines: List<LyricsLine> = emptyList(),
    val fetchedAtMs: Long = 0L,
)

@Serializable
data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val homepageUrl: String = "",
    val faviconUrl: String = "",
    val country: String = "",
    val language: String = "",
    val tags: List<String> = emptyList(),
    val codec: String = "",
    val bitrateKbps: Int = 0,
    val isFavorite: Boolean = false,
    val lastPlayedMs: Long = 0L,
)

@Serializable
enum class ScrobbleServiceType {
    LAST_FM,
    LIBRE_FM,
    LISTENBRAINZ,
}

@Serializable
data class ScrobbleEntry(
    val id: Long = 0L,
    val service: ScrobbleServiceType,
    val artist: String,
    val title: String,
    val album: String = "",
    val albumArtist: String = "",
    val trackNumber: Int = 0,
    val durationSeconds: Int = 0,
    val timestampSeconds: Long,
    val attempts: Int = 0,
    val lastError: String? = null,
)

@Serializable
enum class FileOpMode {
    COPY,
    MOVE,
    RENAME,
}

@Serializable
data class FileOpPreset(
    val id: String,
    val name: String,
    val mode: FileOpMode = FileOpMode.RENAME,
    val destinationDir: String = "",
    val filenamePattern: String = "[%album artist% - ]%album%/[%track%. ]%title%",
    val moveEntireFolder: Boolean = false,
    val removeEmptyFolders: Boolean = true,
    val replaceIllegalChars: Boolean = true,
)

@Serializable
data class QuickTagPreset(
    val id: String,
    val name: String,
    val tagField: String,
    val values: List<String> = emptyList(),
    val appendMode: Boolean = false,
    val sortOrder: Int = 0,
)

@Serializable
data class RunServicePreset(
    val id: String,
    val name: String,
    val actionType: String = "share",
    val targetTemplate: String = "",
    val description: String = "",
    val usePerTrack: Boolean = true,
)

@Serializable
data class TrackVerificationResult(
    val trackKey: String,
    val path: String,
    val isValid: Boolean,
    val decodedFrames: Long = 0L,
    val expectedDurationMs: Long = 0L,
    val decodedDurationMs: Long = 0L,
    val md5Checksum: String? = null,
    val accurateRipStatus: String? = null,
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
    val checkedAtMs: Long = 0L,
)

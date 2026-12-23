package org.foonix.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Track(
    val id: Long = 0L,
    val path: String,
    val subsong: Int = -1,
    val title: String = "",
    val artists: List<String> = emptyList(),
    val albumArtist: String = "",
    val album: String = "",
    val trackNumber: String = "",
    val trackTotal: String = "",
    val discNumber: String = "",
    val discTotal: String = "",
    val genres: List<String> = emptyList(),
    val composer: String = "",
    val performer: String = "",
    val comment: String = "",
    val date: String = "",
    val year: Int = 0,
    val durationMs: Long = 0L,
    val offsetMs: Long = 0L,
    val fileSize: Long = 0L,
    val modifiedTimeMs: Long = 0L,
    val addedTimeMs: Long = 0L,
    val bitrate: Int = 0,
    val sampleRate: Int = 0,
    val bitDepth: Int = 0,
    val channels: Int = 0,
    val codec: String = "",
    val codecProfile: String = "",
    val encoding: String = "",
    val mimeType: String = "",
    val cuePath: String = "",
    val archivePath: String = "",
    val archiveEntry: String = "",
    val rating: Float = 0f,
    val playCount: Int = 0,
    val firstPlayedMs: Long = 0L,
    val lastPlayedMs: Long = 0L,
    val replayGainTrackGain: Float? = null,
    val replayGainTrackPeak: Float? = null,
    val replayGainAlbumGain: Float? = null,
    val replayGainAlbumPeak: Float? = null,
    val extraTags: Map<String, List<String>> = emptyMap(),
    val libraryId: Long = 0L,
    val isEnabled: Boolean = true,
) {
    val primaryArtist: String
        get() = artists.firstOrNull().orEmpty()

    val effectiveAlbumArtist: String
        get() = albumArtist.ifBlank { primaryArtist }

    val artistDisplay: String
        get() = artists.joinToString(", ")

    val genreDisplay: String
        get() = genres.joinToString(", ")

    val isCueTrack: Boolean
        get() = cuePath.isNotBlank() || subsong >= 0

    val isArchiveTrack: Boolean
        get() = archivePath.isNotBlank()

    val fileNameWithExt: String
        get() = path.substringAfterLast('/').substringAfterLast('\\')

    val fileName: String
        get() = fileNameWithExt.substringBeforeLast('.')

    val extension: String
        get() = fileNameWithExt.substringAfterLast('.', "")

    val directoryPath: String
        get() {
            val normalized = path.replace('\\', '/')
            val idx = normalized.lastIndexOf('/')
            return if (idx >= 0) normalized.substring(0, idx) else ""
        }

    val directoryName: String
        get() = directoryPath.substringAfterLast('/')

    val uniqueKey: String
        get() = if (subsong >= 0) "$path#$subsong" else path

    fun tagValues(name: String): List<String> {
        val key = name.uppercase()
        extraTags.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.let {
            return it.value
        }
        return emptyList()
    }
}

@Serializable
data class Album(
    val id: String,
    val title: String,
    val albumArtist: String,
    val year: Int = 0,
    val date: String = "",
    val trackCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val coverUri: String? = null,
    val genres: List<String> = emptyList(),
)

@Serializable
data class Artist(
    val name: String,
    val albumCount: Int = 0,
    val trackCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val coverUri: String? = null,
)

@Serializable
data class CueTrack(
    val index: Int,
    val filePath: String,
    val title: String = "",
    val performer: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val genre: String = "",
    val date: String = "",
    val discId: String = "",
    val comment: String = "",
    val isrc: String = "",
    val pregapMs: Long? = null,
    val index00Ms: Long? = null,
    val index01Ms: Long = 0L,
    val durationMs: Long = 0L,
    val replayGainTrackGain: Float? = null,
    val replayGainTrackPeak: Float? = null,
    val replayGainAlbumGain: Float? = null,
    val replayGainAlbumPeak: Float? = null,
    val extraRemTags: Map<String, String> = emptyMap(),
)

@Serializable
data class LibraryDirectory(
    val id: Long = 0L,
    val name: String,
    val path: String,
    val treeUri: String? = null,
    val isSaf: Boolean = false,
    val isEnabled: Boolean = true,
    val watchEnabled: Boolean = true,
    val lastScannedMs: Long = 0L,
    val trackCount: Int = 0,
)

@Serializable
data class TrackStatistics(
    val trackKey: String,
    val playCount: Int = 0,
    val rating: Float = 0f,
    val firstPlayedMs: Long = 0L,
    val lastPlayedMs: Long = 0L,
    val addedTimeMs: Long = 0L,
)

@Serializable
data class WaveBarData(
    val trackKey: String,
    val sampleCount: Int,
    val minPeaks: List<Float>,
    val maxPeaks: List<Float>,
    val rmsPeaks: List<Float> = emptyList(),
    val durationMs: Long = 0L,
    val generatedAtMs: Long = 0L,
)

@Serializable
data class SortOrder(
    val field: String,
    val ascending: Boolean = true,
)

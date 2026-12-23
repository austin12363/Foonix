package org.foonix.core.scripting

import org.foonix.core.model.Track
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class FieldValue(
    val text: String,
    val present: Boolean,
)

object TrackFieldResolver {
    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC)

    fun resolve(name: String, track: Track?, context: FormatContext): FieldValue {
        if (track == null) return FieldValue("", false)
        val key = name.trim().lowercase(Locale.ROOT)
        return when (key) {
            "title" -> valueOrEmpty(track.title)
            "artist" -> valueOrEmpty(track.artistDisplay)
            "firstartist", "track artist" -> valueOrEmpty(track.primaryArtist)
            "album artist", "albumartist" -> valueOrEmpty(track.effectiveAlbumArtist)
            "album" -> valueOrEmpty(track.album)
            "track", "track number" -> {
                val raw = track.trackNumber.trim()
                val num = raw.substringBefore('/').toIntOrNull()
                if (num != null) FieldValue(String.format(Locale.ROOT, "%02d", num), true)
                else valueOrEmpty(raw)
            }
            "tracknumber" -> valueOrEmpty(track.trackNumber.substringBefore('/').trim())
            "totaltracks", "tracktotal", "track total" -> {
                val explicit = track.trackTotal.trim()
                if (explicit.isNotEmpty()) FieldValue(explicit, true)
                else valueOrEmpty(track.trackNumber.substringAfter('/', "").trim())
            }
            "disc", "discnumber", "disc number" -> valueOrEmpty(track.discNumber.substringBefore('/').trim())
            "totaldiscs", "disctotal", "disc total" -> {
                val explicit = track.discTotal.trim()
                if (explicit.isNotEmpty()) FieldValue(explicit, true)
                else valueOrEmpty(track.discNumber.substringAfter('/', "").trim())
            }
            "genre" -> valueOrEmpty(track.genreDisplay)
            "composer" -> valueOrEmpty(track.composer)
            "performer" -> valueOrEmpty(track.performer)
            "comment" -> valueOrEmpty(track.comment)
            "date" -> valueOrEmpty(track.date.ifBlank { if (track.year > 0) track.year.toString() else "" })
            "year" -> {
                val yr = if (track.year > 0) track.year.toString()
                else Regex("\\b(\\d{4})\\b").find(track.date)?.groupValues?.get(1).orEmpty()
                valueOrEmpty(yr)
            }
            "length", "duration" -> {
                if (track.durationMs > 0L) FieldValue(formatDuration(track.durationMs), true)
                else FieldValue("0:00", false)
            }
            "length_ex" -> {
                if (track.durationMs > 0L) FieldValue(formatDurationEx(track.durationMs), true)
                else FieldValue("0:00.000", false)
            }
            "length_seconds", "duration_seconds" -> FieldValue((track.durationMs / 1000L).toString(), track.durationMs > 0L)
            "length_ms", "duration_ms" -> FieldValue(track.durationMs.toString(), track.durationMs > 0L)
            "offset" -> FieldValue(formatDuration(track.offsetMs), track.offsetMs > 0L)
            "bitrate" -> FieldValue(if (track.bitrate > 0) track.bitrate.toString() else "", track.bitrate > 0)
            "samplerate", "sample rate" -> FieldValue(if (track.sampleRate > 0) track.sampleRate.toString() else "", track.sampleRate > 0)
            "bitdepth", "bitspersample", "bits per sample" -> FieldValue(if (track.bitDepth > 0) track.bitDepth.toString() else "", track.bitDepth > 0)
            "channels" -> FieldValue(if (track.channels > 0) track.channels.toString() else "", track.channels > 0)
            "channel_mode" -> when (track.channels) {
                1 -> FieldValue("Mono", true)
                2 -> FieldValue("Stereo", true)
                6 -> FieldValue("5.1", true)
                8 -> FieldValue("7.1", true)
                else -> if (track.channels > 0) FieldValue("${track.channels}ch", true) else FieldValue("", false)
            }
            "codec" -> valueOrEmpty(track.codec.ifBlank { track.extension.uppercase(Locale.ROOT) })
            "codec_profile" -> valueOrEmpty(track.codecProfile)
            "encoding" -> valueOrEmpty(track.encoding)
            "mime_type" -> valueOrEmpty(track.mimeType)
            "filesize" -> FieldValue(if (track.fileSize > 0L) track.fileSize.toString() else "", track.fileSize > 0L)
            "filesize_natural" -> {
                if (track.fileSize > 0L) FieldValue(formatFileSize(track.fileSize), true)
                else FieldValue("", false)
            }
            "path", "filepath" -> valueOrEmpty(track.path)
            "filename" -> valueOrEmpty(track.fileName)
            "filename_ext" -> valueOrEmpty(track.fileNameWithExt)
            "directoryname" -> valueOrEmpty(track.directoryName)
            "directory", "directory_path" -> valueOrEmpty(track.directoryPath)
            "ext", "extension" -> valueOrEmpty(track.extension)
            "subsong" -> FieldValue(if (track.subsong >= 0) track.subsong.toString() else "", track.subsong >= 0)
            "cue_path" -> valueOrEmpty(track.cuePath)
            "archive_path" -> valueOrEmpty(track.archivePath)
            "rating" -> {
                if (track.rating > 0f) {
                    val formatted = if (track.rating % 1f == 0f) track.rating.toInt().toString()
                    else String.format(Locale.ROOT, "%.1f", track.rating)
                    FieldValue(formatted, true)
                } else FieldValue("", false)
            }
            "rating_stars" -> {
                val full = track.rating.toInt().coerceIn(0, 5)
                if (full > 0) FieldValue("★".repeat(full) + "☆".repeat(5 - full), true)
                else FieldValue("", false)
            }
            "playcount", "play_count" -> FieldValue(track.playCount.toString(), track.playCount > 0)
            "firstplayed", "first_played" -> formatTimestamp(track.firstPlayedMs)
            "lastplayed", "last_played" -> formatTimestamp(track.lastPlayedMs)
            "added", "date_added" -> formatTimestamp(track.addedTimeMs)
            "lastmodified", "last_modified" -> formatTimestamp(track.modifiedTimeMs)
            "replaygain_track_gain" -> formatGain(track.replayGainTrackGain)
            "replaygain_track_peak" -> formatPeak(track.replayGainTrackPeak)
            "replaygain_album_gain" -> formatGain(track.replayGainAlbumGain)
            "replaygain_album_peak" -> formatPeak(track.replayGainAlbumPeak)
            "_isplaying", "isplaying" -> FieldValue(if (context.isPlaying) "1" else "", context.isPlaying)
            "_ispaused", "ispaused" -> FieldValue(if (context.isPaused) "1" else "", context.isPaused)
            "_position", "position" -> FieldValue(formatDuration(context.positionMs), context.positionMs > 0L)
            "_list_index", "list_index" -> FieldValue(context.listIndex.toString(), context.listIndex > 0)
            "_list_total", "list_total" -> FieldValue(context.listTotal.toString(), context.listTotal > 0)
            else -> {
                val custom = track.tagValues(name)
                if (custom.isNotEmpty()) FieldValue(custom.joinToString(", "), true)
                else FieldValue("", false)
            }
        }
    }

    fun resolveNumeric(name: String, track: Track, context: FormatContext): Double? {
        return when (name.trim().lowercase(Locale.ROOT)) {
            "length_ms", "duration_ms" -> track.durationMs.toDouble()
            "length_seconds", "duration_seconds", "length", "duration" -> track.durationMs / 1000.0
            "bitrate" -> track.bitrate.toDouble()
            "samplerate", "sample rate" -> track.sampleRate.toDouble()
            "bitdepth", "bitspersample" -> track.bitDepth.toDouble()
            "channels" -> track.channels.toDouble()
            "filesize" -> track.fileSize.toDouble()
            "rating" -> track.rating.toDouble()
            "playcount", "play_count" -> track.playCount.toDouble()
            "year" -> (if (track.year > 0) track.year else Regex("\\b(\\d{4})\\b").find(track.date)?.groupValues?.get(1)?.toIntOrNull() ?: 0).toDouble()
            "track", "tracknumber" -> track.trackNumber.substringBefore('/').trim().toDoubleOrNull()
            "disc", "discnumber" -> track.discNumber.substringBefore('/').trim().toDoubleOrNull()
            "firstplayed", "first_played" -> track.firstPlayedMs.toDouble()
            "lastplayed", "last_played" -> track.lastPlayedMs.toDouble()
            "added", "date_added" -> track.addedTimeMs.toDouble()
            "lastmodified", "last_modified" -> track.modifiedTimeMs.toDouble()
            "replaygain_track_gain" -> track.replayGainTrackGain?.toDouble()
            "replaygain_track_peak" -> track.replayGainTrackPeak?.toDouble()
            "replaygain_album_gain" -> track.replayGainAlbumGain?.toDouble()
            "replaygain_album_peak" -> track.replayGainAlbumPeak?.toDouble()
            else -> resolve(name, track, context).text.toDoubleOrNull()
        }
    }

    private fun valueOrEmpty(s: String): FieldValue =
        if (s.isNotEmpty()) FieldValue(s, true) else FieldValue("", false)

    private fun formatTimestamp(ms: Long): FieldValue =
        if (ms > 0L) FieldValue(dateFormatter.format(Instant.ofEpochMilli(ms)), true)
        else FieldValue("", false)

    private fun formatGain(gain: Float?): FieldValue =
        if (gain != null) FieldValue(String.format(Locale.ROOT, "%+.2f dB", gain), true)
        else FieldValue("", false)

    private fun formatPeak(peak: Float?): FieldValue =
        if (peak != null) FieldValue(String.format(Locale.ROOT, "%.6f", peak), true)
        else FieldValue("", false)

    fun formatDuration(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }

    fun formatDurationEx(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val millis = clamped % 1000L
        return "${formatDuration(clamped)}.${String.format(Locale.ROOT, "%03d", millis)}"
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.ROOT, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.ROOT, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.ROOT, "%.2f GB", gb)
    }
}

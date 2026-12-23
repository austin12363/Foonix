package org.foonix.core.storage

import org.foonix.core.model.CueTrack
import org.foonix.core.model.Track
import java.io.File
import java.util.Locale

data class CueSheet(
    val title: String = "",
    val performer: String = "",
    val genre: String = "",
    val date: String = "",
    val discId: String = "",
    val comment: String = "",
    val replayGainAlbumGain: Float? = null,
    val replayGainAlbumPeak: Float? = null,
    val extraRemTags: Map<String, String> = emptyMap(),
    val tracks: List<CueTrack> = emptyList(),
)

object CueParser {
    private const val UTF8_BOM = '\uFEFF'

    fun parseFile(file: File, baseDir: String = file.parent.orEmpty()): CueSheet {
        val content = file.readText(Charsets.UTF_8)
        return parse(content, baseDir)
    }

    fun parse(content: String, baseDir: String = ""): CueSheet {
        val cleaned = content.removePrefix(UTF8_BOM.toString())
        val lines = cleaned.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

        var albumTitle = ""
        var albumPerformer = ""
        var genre = ""
        var date = ""
        var discId = ""
        var comment = ""
        var albumRgGain: Float? = null
        var albumRgPeak: Float? = null
        val albumExtraRem = linkedMapOf<String, String>()

        var currentFile = ""
        var inTrack = false

        data class MutableTrack(
            val index: Int,
            val filePath: String,
            var title: String = "",
            var performer: String = "",
            var isrc: String = "",
            var pregapMs: Long? = null,
            var index00Ms: Long? = null,
            var index01Ms: Long = 0L,
            var trackRgGain: Float? = null,
            var trackRgPeak: Float? = null,
            val extraRem: MutableMap<String, String> = linkedMapOf(),
        )

        val tracks = mutableListOf<MutableTrack>()
        var currentTrack: MutableTrack? = null

        for (line in lines) {
            val parts = splitCommand(line)
            val cmd = parts.first.uppercase(Locale.ROOT)
            val arg = parts.second

            when (cmd) {
                "REM" -> {
                    val remParts = splitCommand(arg)
                    val remKey = remParts.first.uppercase(Locale.ROOT)
                    val remVal = unquote(remParts.second)
                    if (inTrack && currentTrack != null) {
                        when (remKey) {
                            "REPLAYGAIN_TRACK_GAIN" -> currentTrack.trackRgGain = parseGainDb(remVal)
                            "REPLAYGAIN_TRACK_PEAK" -> currentTrack.trackRgPeak = remVal.toFloatOrNull()
                            else -> if (remKey.isNotEmpty()) currentTrack.extraRem[remKey] = remVal
                        }
                    } else {
                        when (remKey) {
                            "GENRE" -> genre = remVal
                            "DATE" -> date = remVal
                            "DISCID" -> discId = remVal
                            "COMMENT" -> comment = remVal
                            "REPLAYGAIN_ALBUM_GAIN" -> albumRgGain = parseGainDb(remVal)
                            "REPLAYGAIN_ALBUM_PEAK" -> albumRgPeak = remVal.toFloatOrNull()
                            else -> if (remKey.isNotEmpty()) albumExtraRem[remKey] = remVal
                        }
                    }
                }
                "FILE" -> {
                    val fileName = parseFileArgument(arg)
                    currentFile = if (baseDir.isNotBlank() && !isAbsolutePath(fileName)) {
                        File(baseDir, fileName).path
                    } else fileName
                }
                "TRACK" -> {
                    val tok = splitCommand(arg)
                    val trackType = tok.second.uppercase(Locale.ROOT)
                    if (trackType.isEmpty() || trackType == "AUDIO") {
                        val num = tok.first.toIntOrNull() ?: (tracks.size + 1)
                        val mt = MutableTrack(index = num, filePath = currentFile)
                        tracks.add(mt)
                        currentTrack = mt
                        inTrack = true
                    } else {
                        currentTrack = null
                        inTrack = false
                    }
                }
                "TITLE" -> {
                    val v = unquote(arg)
                    if (inTrack && currentTrack != null) currentTrack.title = v else albumTitle = v
                }
                "PERFORMER" -> {
                    val v = unquote(arg)
                    if (inTrack && currentTrack != null) currentTrack.performer = v else albumPerformer = v
                }
                "ISRC" -> {
                    if (inTrack && currentTrack != null) currentTrack.isrc = unquote(arg)
                }
                "PREGAP" -> {
                    if (inTrack && currentTrack != null) currentTrack.pregapMs = parseCueTimeMs(arg)
                }
                "INDEX" -> {
                    if (inTrack && currentTrack != null) {
                        val idxParts = splitCommand(arg)
                        val idxNum = idxParts.first.toIntOrNull()
                        val timeMs = parseCueTimeMs(idxParts.second)
                        if (idxNum == 0) currentTrack.index00Ms = timeMs
                        else if (idxNum == 1) currentTrack.index01Ms = timeMs
                    }
                }
            }
        }

        // Compute durations per FILE group
        val cueTracks = tracks.mapIndexed { i, t ->
            val next = tracks.getOrNull(i + 1)
            val durationMs = if (next != null && next.filePath == t.filePath) {
                val endMs = next.index00Ms ?: next.index01Ms
                (endMs - t.index01Ms).coerceAtLeast(0L)
            } else 0L

            CueTrack(
                index = t.index,
                filePath = t.filePath,
                title = t.title,
                performer = t.performer.ifBlank { albumPerformer },
                album = albumTitle,
                albumArtist = albumPerformer,
                genre = genre,
                date = date,
                discId = discId,
                comment = comment,
                isrc = t.isrc,
                pregapMs = t.pregapMs,
                index00Ms = t.index00Ms,
                index01Ms = t.index01Ms,
                durationMs = durationMs,
                replayGainTrackGain = t.trackRgGain,
                replayGainTrackPeak = t.trackRgPeak,
                replayGainAlbumGain = albumRgGain,
                replayGainAlbumPeak = albumRgPeak,
                extraRemTags = t.extraRem.toMap(),
            )
        }

        return CueSheet(
            title = albumTitle,
            performer = albumPerformer,
            genre = genre,
            date = date,
            discId = discId,
            comment = comment,
            replayGainAlbumGain = albumRgGain,
            replayGainAlbumPeak = albumRgPeak,
            extraRemTags = albumExtraRem.toMap(),
            tracks = cueTracks,
        )
    }

    fun write(
        tracks: List<Track>,
        audioFileName: String,
        albumTitle: String = tracks.firstOrNull()?.album.orEmpty(),
        albumPerformer: String = tracks.firstOrNull()?.effectiveAlbumArtist.orEmpty(),
        genre: String = tracks.firstOrNull()?.genres?.firstOrNull().orEmpty(),
        date: String = tracks.firstOrNull()?.date.orEmpty(),
        discId: String = "",
        fileType: String = "WAVE",
    ): String = buildString {
        if (genre.isNotBlank()) appendLine("REM GENRE ${quote(genre)}")
        if (date.isNotBlank()) appendLine("REM DATE $date")
        if (discId.isNotBlank()) appendLine("REM DISCID $discId")
        if (albumPerformer.isNotBlank()) appendLine("PERFORMER ${quote(albumPerformer)}")
        if (albumTitle.isNotBlank()) appendLine("TITLE ${quote(albumTitle)}")
        appendLine("FILE ${quote(audioFileName)} $fileType")

        var offsetMs = 0L
        tracks.forEachIndexed { idx, track ->
            val trackNum = String.format(Locale.ROOT, "%02d", idx + 1)
            appendLine("  TRACK $trackNum AUDIO")
            if (track.title.isNotBlank()) appendLine("    TITLE ${quote(track.title)}")
            val artist = track.primaryArtist.ifBlank { albumPerformer }
            if (artist.isNotBlank()) appendLine("    PERFORMER ${quote(artist)}")
            appendLine("    INDEX 01 ${formatCueTime(offsetMs)}")
            offsetMs += track.durationMs.coerceAtLeast(0L)
        }
    }

    fun toSubsongTracks(
        sheet: CueSheet,
        cuePath: String,
        totalAudioDurationMs: Long = 0L,
        libraryId: Long = 0L,
    ): List<Track> {
        return sheet.tracks.mapIndexed { idx, ct ->
            val computedDuration = when {
                ct.durationMs > 0L -> ct.durationMs
                totalAudioDurationMs > ct.index01Ms -> totalAudioDurationMs - ct.index01Ms
                else -> 0L
            }
            val year = Regex("\\b(\\d{4})\\b").find(ct.date)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            Track(
                path = ct.filePath,
                subsong = ct.index,
                title = ct.title,
                artists = if (ct.performer.isNotBlank()) listOf(ct.performer) else emptyList(),
                albumArtist = ct.albumArtist,
                album = ct.album,
                trackNumber = ct.index.toString(),
                trackTotal = sheet.tracks.size.toString(),
                genres = if (ct.genre.isNotBlank()) listOf(ct.genre) else emptyList(),
                comment = ct.comment,
                date = ct.date,
                year = year,
                durationMs = computedDuration,
                offsetMs = ct.index01Ms,
                cuePath = cuePath,
                replayGainTrackGain = ct.replayGainTrackGain,
                replayGainTrackPeak = ct.replayGainTrackPeak,
                replayGainAlbumGain = ct.replayGainAlbumGain,
                replayGainAlbumPeak = ct.replayGainAlbumPeak,
                libraryId = libraryId,
            )
        }
    }

    fun parseCueTimeMs(raw: String): Long {
        val parts = raw.trim().split(':')
        if (parts.size != 3) return 0L
        val minutes = parts[0].toLongOrNull() ?: 0L
        val seconds = parts[1].toLongOrNull() ?: 0L
        val frames = parts[2].toLongOrNull() ?: 0L
        return (minutes * 60L + seconds) * 1000L + kotlin.math.round(frames * 1000.0 / 75.0).toLong()
    }

    fun formatCueTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalFrames = kotlin.math.round(clamped * 75.0 / 1000.0).toLong()
        val frames = totalFrames % 75L
        val totalSeconds = totalFrames / 75L
        val seconds = totalSeconds % 60L
        val minutes = totalSeconds / 60L
        return String.format(Locale.ROOT, "%02d:%02d:%02d", minutes, seconds, frames)
    }

    private fun parseGainDb(raw: String): Float? =
        raw.replace("dB", "", ignoreCase = true).trim().toFloatOrNull()

    private fun splitCommand(line: String): Pair<String, String> {
        val trimmed = line.trim()
        val idx = trimmed.indexOfFirst { it.isWhitespace() }
        return if (idx < 0) trimmed to "" else trimmed.substring(0, idx) to trimmed.substring(idx + 1).trim()
    }

    private fun parseFileArgument(arg: String): String {
        val trimmed = arg.trim()
        return if (trimmed.startsWith('"')) {
            val end = trimmed.indexOf('"', 1)
            if (end > 0) trimmed.substring(1, end) else trimmed.removeSurrounding("\"")
        } else {
            trimmed.substringBeforeLast(' ').ifBlank { trimmed }
        }
    }

    private fun unquote(raw: String): String = raw.trim().removeSurrounding("\"")
    private fun quote(raw: String): String = "\"${raw.replace("\"", "'")}\""
    private fun isAbsolutePath(path: String): Boolean =
        path.startsWith('/') || (path.length >= 2 && path[1] == ':')
}

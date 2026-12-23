package org.foonix.core.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.foonix.core.model.Track
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader
import java.net.URI
import java.util.Locale

enum class PlaylistFormat {
    M3U,
    M3U8,
    PLS,
    XSPF,
    FPL,
    CUE,
}

@Serializable
data class FplPlaylistDocument(
    val format: String = "foonix-fpl",
    val version: Int = 1,
    val name: String = "",
    val tracks: List<Track> = emptyList(),
)

object PlaylistCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun detectFormat(fileName: String): PlaylistFormat {
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "m3u" -> PlaylistFormat.M3U
            "m3u8" -> PlaylistFormat.M3U8
            "pls" -> PlaylistFormat.PLS
            "xspf" -> PlaylistFormat.XSPF
            "fpl" -> PlaylistFormat.FPL
            "cue" -> PlaylistFormat.CUE
            else -> PlaylistFormat.M3U8
        }
    }

    fun readFile(file: File): List<Track> {
        val format = detectFormat(file.name)
        val baseDir = file.parent.orEmpty()
        return read(file.readText(Charsets.UTF_8), format, baseDir)
    }

    fun read(content: String, format: PlaylistFormat, baseDir: String = ""): List<Track> {
        return when (format) {
            PlaylistFormat.M3U, PlaylistFormat.M3U8 -> readM3u(content, baseDir)
            PlaylistFormat.PLS -> readPls(content, baseDir)
            PlaylistFormat.XSPF -> readXspf(content, baseDir)
            PlaylistFormat.FPL -> readFpl(content)
            PlaylistFormat.CUE -> CueParser.toSubsongTracks(CueParser.parse(content, baseDir), "")
        }
    }

    fun write(tracks: List<Track>, format: PlaylistFormat, playlistName: String = "Playlist"): String {
        return when (format) {
            PlaylistFormat.M3U, PlaylistFormat.M3U8 -> writeM3u(tracks)
            PlaylistFormat.PLS -> writePls(tracks)
            PlaylistFormat.XSPF -> writeXspf(tracks, playlistName)
            PlaylistFormat.FPL -> writeFpl(tracks, playlistName)
            PlaylistFormat.CUE -> CueParser.write(
                tracks = tracks,
                audioFileName = tracks.firstOrNull()?.fileNameWithExt ?: "album.flac",
                albumTitle = playlistName,
            )
        }
    }

    private fun readM3u(content: String, baseDir: String): List<Track> {
        val tracks = mutableListOf<Track>()
        var pendingTitle = ""
        var pendingArtist = ""
        var pendingDurationMs = 0L

        content.removePrefix("\uFEFF").lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                val info = line.substringAfter(':')
                val durationSec = info.substringBefore(',').trim().toLongOrNull() ?: 0L
                pendingDurationMs = (durationSec.coerceAtLeast(0L)) * 1000L
                val meta = info.substringAfter(',', "").trim()
                if (" - " in meta) {
                    pendingArtist = meta.substringBefore(" - ").trim()
                    pendingTitle = meta.substringAfter(" - ").trim()
                } else {
                    pendingTitle = meta
                    pendingArtist = ""
                }
            } else if (!line.startsWith('#')) {
                val resolved = resolvePath(line, baseDir)
                tracks.add(
                    Track(
                        path = resolved,
                        title = pendingTitle,
                        artists = if (pendingArtist.isNotBlank()) listOf(pendingArtist) else emptyList(),
                        durationMs = pendingDurationMs,
                    ),
                )
                pendingTitle = ""
                pendingArtist = ""
                pendingDurationMs = 0L
            }
        }
        return tracks
    }

    private fun writeM3u(tracks: List<Track>): String = buildString {
        appendLine("#EXTM3U")
        for (t in tracks) {
            val sec = t.durationMs / 1000L
            val label = if (t.primaryArtist.isNotBlank() && t.title.isNotBlank()) {
                "${t.primaryArtist} - ${t.title}"
            } else t.title.ifBlank { t.fileName }
            appendLine("#EXTINF:$sec,$label")
            appendLine(t.path)
        }
    }

    private fun readPls(content: String, baseDir: String): List<Track> {
        val files = linkedMapOf<Int, String>()
        val titles = mutableMapOf<Int, String>()
        val lengths = mutableMapOf<Int, Long>()

        content.removePrefix("\uFEFF").lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if ('=' !in line || line.startsWith('[')) return@forEach
            val key = line.substringBefore('=').trim()
            val value = line.substringAfter('=').trim()
            when {
                key.startsWith("File", ignoreCase = true) -> {
                    key.substring(4).toIntOrNull()?.let { files[it] = resolvePath(value, baseDir) }
                }
                key.startsWith("Title", ignoreCase = true) -> {
                    key.substring(5).toIntOrNull()?.let { titles[it] = value }
                }
                key.startsWith("Length", ignoreCase = true) -> {
                    key.substring(6).toIntOrNull()?.let {
                        val sec = value.toLongOrNull() ?: 0L
                        lengths[it] = sec.coerceAtLeast(0L) * 1000L
                    }
                }
            }
        }
        return files.toSortedMap().map { (idx, path) ->
            Track(
                path = path,
                title = titles[idx].orEmpty(),
                durationMs = lengths[idx] ?: 0L,
            )
        }
    }

    private fun writePls(tracks: List<Track>): String = buildString {
        appendLine("[playlist]")
        tracks.forEachIndexed { i, t ->
            val n = i + 1
            appendLine("File$n=${t.path}")
            if (t.title.isNotBlank()) appendLine("Title$n=${t.title}")
            appendLine("Length$n=${t.durationMs / 1000L}")
        }
        appendLine("NumberOfEntries=${tracks.size}")
        appendLine("Version=2")
    }

    private fun readXspf(content: String, baseDir: String): List<Track> {
        val tracks = mutableListOf<Track>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(content.removePrefix("\uFEFF")))

        var inTrack = false
        var currentTag = ""
        var location = ""
        var title = ""
        var creator = ""
        var album = ""
        var duration = 0L

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.lowercase(Locale.ROOT)
                    if (currentTag == "track") {
                        inTrack = true
                        location = ""; title = ""; creator = ""; album = ""; duration = 0L
                    }
                }
                XmlPullParser.TEXT -> if (inTrack) {
                    val txt = parser.text.orEmpty()
                    when (currentTag) {
                        "location" -> location += txt
                        "title" -> title += txt
                        "creator" -> creator += txt
                        "album" -> album += txt
                        "duration" -> txt.trim().toLongOrNull()?.let { duration = it }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("track", ignoreCase = true) && inTrack) {
                        val loc = location.trim()
                        if (loc.isNotEmpty()) {
                            val resolved = if (loc.startsWith("file://", ignoreCase = true)) {
                                runCatching { URI(loc).path }.getOrDefault(loc.removePrefix("file://"))
                            } else resolvePath(loc, baseDir)
                            tracks.add(
                                Track(
                                    path = resolved,
                                    title = title.trim(),
                                    artists = if (creator.isNotBlank()) listOf(creator.trim()) else emptyList(),
                                    album = album.trim(),
                                    durationMs = duration.coerceAtLeast(0L),
                                ),
                            )
                        }
                        inTrack = false
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        return tracks
    }

    private fun writeXspf(tracks: List<Track>, playlistName: String): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<playlist version="1" xmlns="http://xspf.org/ns/0/">""")
        appendLine("  <title>${escapeXml(playlistName)}</title>")
        appendLine("  <trackList>")
        for (t in tracks) {
            val loc = if (t.path.startsWith("http://") || t.path.startsWith("https://") || t.path.startsWith("content://")) {
                t.path
            } else {
                File(t.path).toURI().toString()
            }
            appendLine("    <track>")
            appendLine("      <location>${escapeXml(loc)}</location>")
            if (t.title.isNotBlank()) appendLine("      <title>${escapeXml(t.title)}</title>")
            if (t.primaryArtist.isNotBlank()) appendLine("      <creator>${escapeXml(t.primaryArtist)}</creator>")
            if (t.album.isNotBlank()) appendLine("      <album>${escapeXml(t.album)}</album>")
            if (t.durationMs > 0L) appendLine("      <duration>${t.durationMs}</duration>")
            appendLine("    </track>")
        }
        appendLine("  </trackList>")
        appendLine("</playlist>")
    }

    private fun readFpl(content: String): List<Track> =
        json.decodeFromString<FplPlaylistDocument>(content).tracks

    private fun writeFpl(tracks: List<Track>, playlistName: String): String =
        json.encodeToString(FplPlaylistDocument(name = playlistName, tracks = tracks))

    private fun resolvePath(raw: String, baseDir: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith('/') ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true)
        ) return trimmed
        return if (baseDir.isNotBlank()) File(baseDir, trimmed).path else trimmed
    }

    private fun escapeXml(s: String): String = buildString(s.length) {
        for (c in s) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(c)
            }
        }
    }
}

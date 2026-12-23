package org.foonix.core.plugins

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.foonix.core.database.LyricsCacheDao
import org.foonix.core.database.toDomain
import org.foonix.core.database.toEntity
import org.foonix.core.model.LyricsDocument
import org.foonix.core.model.LyricsLine
import org.foonix.core.model.Track
import java.io.File
import java.net.URLEncoder
import java.util.Locale

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val META_REGEX = Regex("^\\[(ar|ti|al|by|offset|length):(.*)]$", RegexOption.IGNORE_CASE)

    fun parse(raw: String, trackKey: String = "", source: String = "lrc"): LyricsDocument {
        var title = ""
        var artist = ""
        var offsetMs = 0L
        val lines = mutableListOf<LyricsLine>()

        for (rawLine in raw.removePrefix("\uFEFF").lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val metaMatch = META_REGEX.matchEntire(line)
            if (metaMatch != null) {
                val key = metaMatch.groupValues[1].lowercase(Locale.ROOT)
                val value = metaMatch.groupValues[2].trim()
                when (key) {
                    "ti" -> title = value
                    "ar" -> artist = value
                    "offset" -> offsetMs = value.toLongOrNull() ?: 0L
                }
                continue
            }

            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val text = line.substring(matches.last().range.last + 1).trim()
                for (m in matches) {
                    val mins = m.groupValues[1].toLongOrNull() ?: 0L
                    val secs = m.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = m.groupValues[3]
                    val millis = when (fracStr.length) {
                        0 -> 0L
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        else -> fracStr.take(3).toLongOrNull() ?: 0L
                    }
                    val ts = ((mins * 60L + secs) * 1000L + millis + offsetMs).coerceAtLeast(0L)
                    lines.add(LyricsLine(timestampMs = ts, text = text))
                }
            } else {
                lines.add(LyricsLine(timestampMs = -1L, text = line))
            }
        }

        val isSynced = lines.any { it.timestampMs >= 0L }
        val sortedLines = if (isSynced) lines.sortedBy { if (it.timestampMs >= 0L) it.timestampMs else Long.MAX_VALUE } else lines
        return LyricsDocument(
            trackKey = trackKey,
            title = title,
            artist = artist,
            source = source,
            isSynced = isSynced,
            offsetMs = offsetMs,
            rawText = raw,
            lines = sortedLines,
            fetchedAtMs = System.currentTimeMillis(),
        )
    }

    fun write(doc: LyricsDocument): String = buildString {
        if (doc.title.isNotBlank()) appendLine("[ti:${doc.title}]")
        if (doc.artist.isNotBlank()) appendLine("[ar:${doc.artist}]")
        if (doc.offsetMs != 0L) appendLine("[offset:${doc.offsetMs}]")
        if (doc.lines.isEmpty() && doc.rawText.isNotBlank()) {
            append(doc.rawText)
            return@buildString
        }
        for (line in doc.lines) {
            if (doc.isSynced && line.timestampMs >= 0L) {
                val totalSec = line.timestampMs / 1000L
                val min = totalSec / 60L
                val sec = totalSec % 60L
                val cs = (line.timestampMs % 1000L) / 10L
                appendLine(String.format(Locale.ROOT, "[%02d:%02d.%02d]%s", min, sec, cs, line.text))
            } else {
                appendLine(line.text)
            }
        }
    }
}

@Serializable
private data class LrcLibResponse(
    val trackName: String? = null,
    val artistName: String? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
)

class LyricsProviderService(
    private val cacheDao: LyricsCacheDao? = null,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val embeddedLyricsReader: ((Track) -> String?)? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun findLyrics(track: Track, allowNetwork: Boolean = true): LyricsDocument? =
        withContext(Dispatchers.IO) {
            // 1. Cache
            cacheDao?.getByKey(track.uniqueKey)?.toDomain()?.let { cached ->
                if (cached.lines.isNotEmpty() || cached.rawText.isNotBlank()) return@withContext cached
            }

            // 2. Embedded tag lyrics
            val embedded = embeddedLyricsReader?.invoke(track)
                ?: track.tagValues("LYRICS").firstOrNull()
                ?: track.tagValues("UNSYNCEDLYRICS").firstOrNull()
            if (!embedded.isNullOrBlank()) {
                return@withContext saveAndReturn(LrcParser.parse(embedded, track.uniqueKey, source = "embedded"))
            }

            // 3. Local sidecar (.lrc / .txt)
            findLocalSidecar(track)?.let { doc ->
                return@withContext saveAndReturn(doc)
            }

            // 4. Online LRCLIB
            if (allowNetwork && track.title.isNotBlank()) {
                fetchFromLrcLib(track)?.let { doc ->
                    return@withContext saveAndReturn(doc)
                }
            }
            null
        }

    fun findLocalSidecar(track: Track): LyricsDocument? {
        val audioFile = File(track.path)
        val dir = audioFile.parentFile ?: return null
        val stem = audioFile.nameWithoutExtension
        for (ext in listOf("lrc", "txt")) {
            val candidate = File(dir, "$stem.$ext")
            if (candidate.exists() && candidate.isFile) {
                val text = runCatching { candidate.readText(Charsets.UTF_8) }.getOrNull() ?: continue
                if (text.isNotBlank()) {
                    return LrcParser.parse(text, track.uniqueKey, source = "file:${candidate.name}")
                }
            }
        }
        return null
    }

    fun fetchFromLrcLib(track: Track): LyricsDocument? = runCatching {
        val qTrack = URLEncoder.encode(track.title, "UTF-8")
        val qArtist = URLEncoder.encode(track.primaryArtist, "UTF-8")
        val url = buildString {
            append("https://lrclib.net/api/get?track_name=$qTrack")
            if (track.primaryArtist.isNotBlank()) append("&artist_name=$qArtist")
            if (track.album.isNotBlank()) append("&album_name=${URLEncoder.encode(track.album, "UTF-8")}")
            if (track.durationMs > 0L) append("&duration=${track.durationMs / 1000L}")
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Foonix/0.16.2 (https://github.com/fooyin/fooyin)")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            val dto = json.decodeFromString<LrcLibResponse>(body)
            val content = dto.syncedLyrics?.takeIf { it.isNotBlank() }
                ?: dto.plainLyrics?.takeIf { it.isNotBlank() }
                ?: return null
            LrcParser.parse(content, track.uniqueKey, source = "lrclib").copy(
                title = dto.trackName ?: track.title,
                artist = dto.artistName ?: track.primaryArtist,
            )
        }
    }.getOrNull()

    suspend fun saveCustomLyrics(document: LyricsDocument) = withContext(Dispatchers.IO) {
        cacheDao?.upsert(document.toEntity())
    }

    private suspend fun saveAndReturn(doc: LyricsDocument): LyricsDocument {
        cacheDao?.upsert(doc.toEntity())
        return doc
    }
}

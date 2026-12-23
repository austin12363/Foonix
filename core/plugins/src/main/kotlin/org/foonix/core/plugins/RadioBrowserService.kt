package org.foonix.core.plugins

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.foonix.core.database.RadioFavoriteDao
import org.foonix.core.database.toDomain
import org.foonix.core.database.toEntity
import org.foonix.core.model.RadioStation
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder

@Serializable
private data class RadioBrowserApiStation(
    val stationuuid: String = "",
    val name: String = "",
    val url_resolved: String = "",
    val url: String = "",
    val homepage: String = "",
    val favicon: String = "",
    val country: String = "",
    val language: String = "",
    val tags: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
)

data class IcyStreamMetadata(
    val streamTitle: String = "",
    val streamUrl: String = "",
)

class RadioBrowserService(
    private val favoriteDao: RadioFavoriteDao? = null,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = DEFAULT_API_BASE,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeFavorites(): Flow<List<RadioStation>> =
        favoriteDao?.observeAll()?.map { list -> list.map { it.toDomain() } } ?: flowOf(emptyList())

    suspend fun addFavorite(station: RadioStation) = withContext(Dispatchers.IO) {
        favoriteDao?.upsert(station.copy(isFavorite = true).toEntity())
    }

    suspend fun removeFavorite(stationId: String) = withContext(Dispatchers.IO) {
        favoriteDao?.delete(stationId)
    }

    suspend fun searchStations(
        query: String = "",
        tag: String = "",
        country: String = "",
        limit: Int = 40,
    ): Result<List<RadioStation>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildString {
                append("$baseUrl/json/stations/search?hidebroken=true&order=clickcount&reverse=true&limit=$limit")
                if (query.isNotBlank()) append("&name=${URLEncoder.encode(query, "UTF-8")}")
                if (tag.isNotBlank()) append("&tag=${URLEncoder.encode(tag, "UTF-8")}")
                if (country.isNotBlank()) append("&country=${URLEncoder.encode(country, "UTF-8")}")
            }
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Foonix/0.16.2")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("RadioBrowser HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val items = json.decodeFromString<List<RadioBrowserApiStation>>(body)
                items.mapNotNull { dto ->
                    val stream = dto.url_resolved.ifBlank { dto.url }
                    if (stream.isBlank()) return@mapNotNull null
                    RadioStation(
                        id = dto.stationuuid.ifBlank { stream.hashCode().toString() },
                        name = dto.name.ifBlank { stream },
                        streamUrl = stream,
                        homepageUrl = dto.homepage,
                        faviconUrl = dto.favicon,
                        country = dto.country,
                        language = dto.language,
                        tags = dto.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                        codec = dto.codec,
                        bitrateKbps = dto.bitrate,
                    )
                }
            }
        }
    }

    suspend fun recordStream(
        station: RadioStation,
        outputFile: File,
        maxBytes: Long = 50L * 1024L * 1024L,
        shouldStop: () -> Boolean = { false },
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            outputFile.parentFile?.mkdirs()
            val req = Request.Builder()
                .url(station.streamUrl)
                .header("Icy-MetaData", "0")
                .header("User-Agent", "Foonix/0.16.2")
                .build()
            var totalBytes = 0L
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Stream HTTP ${resp.code}")
                val input = resp.body?.byteStream() ?: error("Empty stream body")
                FileOutputStream(outputFile).use { out ->
                    val buf = ByteArray(8192)
                    while (!shouldStop() && totalBytes < maxBytes) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        totalBytes += read
                    }
                }
            }
            totalBytes
        }
    }

    companion object {
        const val DEFAULT_API_BASE = "https://de1.api.radio-browser.info"

        fun parseIcyMetadata(raw: String): IcyStreamMetadata {
            val titleMatch = Regex("StreamTitle='([^']*)'", RegexOption.IGNORE_CASE).find(raw)
            val urlMatch = Regex("StreamUrl='([^']*)'", RegexOption.IGNORE_CASE).find(raw)
            return IcyStreamMetadata(
                streamTitle = titleMatch?.groupValues?.get(1)?.trim().orEmpty(),
                streamUrl = urlMatch?.groupValues?.get(1)?.trim().orEmpty(),
            )
        }
    }
}

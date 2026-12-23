package org.foonix.core.plugins

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.foonix.core.database.ScrobbleQueueDao
import org.foonix.core.database.toDomain
import org.foonix.core.database.toEntity
import org.foonix.core.model.ScrobbleEntry
import org.foonix.core.model.ScrobbleServiceType
import org.foonix.core.model.Track
import java.security.MessageDigest
import java.util.TreeMap

data class ScrobblerAccountConfig(
    val service: ScrobbleServiceType,
    val enabled: Boolean = false,
    val apiKey: String = "",
    val apiSecret: String = "",
    val sessionKeyOrToken: String = "",
    val customEndpoint: String = "",
)

@Serializable
private data class ListenBrainzPayload(
    val listen_type: String,
    val payload: List<ListenBrainzItem>,
)

@Serializable
private data class ListenBrainzItem(
    val listened_at: Long? = null,
    val track_metadata: ListenBrainzMetadata,
)

@Serializable
private data class ListenBrainzMetadata(
    val artist_name: String,
    val track_name: String,
    val release_name: String? = null,
)

class ScrobblerService(
    private val queueDao: ScrobbleQueueDao? = null,
    private val httpClient: OkHttpClient = OkHttpClient(),
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun createEntry(
        service: ScrobbleServiceType,
        track: Track,
        timestampSeconds: Long = System.currentTimeMillis() / 1000L,
    ): ScrobbleEntry = ScrobbleEntry(
        service = service,
        artist = track.primaryArtist.ifBlank { track.albumArtist },
        title = track.title,
        album = track.album,
        albumArtist = track.effectiveAlbumArtist,
        trackNumber = track.trackNumber.toIntOrNull() ?: 0,
        durationSeconds = (track.durationMs / 1000L).toInt().coerceAtLeast(0),
        timestampSeconds = timestampSeconds,
    )

    /**
     * Checks Fooyin/Last.fm scrobble threshold: duration >= 30s and played >= min(50%, 4min).
     */
    fun shouldScrobble(durationMs: Long, playedMs: Long): Boolean {
        if (durationMs < 30_000L) return false
        val threshold = minOf(durationMs / 2L, 240_000L)
        return playedMs >= threshold
    }

    suspend fun enqueueOrSend(
        entry: ScrobbleEntry,
        config: ScrobblerAccountConfig,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!config.enabled) return@withContext Result.success(Unit)
        val result = sendEntry(entry, config)
        if (result.isFailure) {
            queueDao?.enqueue(entry.copy(attempts = entry.attempts + 1, lastError = result.exceptionOrNull()?.message).toEntity())
        }
        result
    }

    suspend fun flushQueue(configs: Map<ScrobbleServiceType, ScrobblerAccountConfig>): Int =
        withContext(Dispatchers.IO) {
            val dao = queueDao ?: return@withContext 0
            val pending = dao.getPending().map { it.toDomain() }
            var sent = 0
            for (entry in pending) {
                val cfg = configs[entry.service] ?: continue
                if (!cfg.enabled) continue
                val res = sendEntry(entry, cfg)
                if (res.isSuccess) {
                    dao.delete(entry.id)
                    sent++
                } else {
                    dao.markFailed(entry.id, res.exceptionOrNull()?.message ?: "Scrobble failed")
                }
            }
            sent
        }

    suspend fun sendNowPlaying(track: Track, config: ScrobblerAccountConfig): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!config.enabled) return@withContext Result.success(Unit)
            val entry = createEntry(config.service, track)
            runCatching {
                when (config.service) {
                    ScrobbleServiceType.LAST_FM, ScrobbleServiceType.LIBRE_FM -> {
                        val endpoint = config.customEndpoint.ifBlank { defaultEndpoint(config.service) }
                        val params = sortedMapOf(
                            "method" to "track.updateNowPlaying",
                            "api_key" to config.apiKey,
                            "sk" to config.sessionKeyOrToken,
                            "artist" to entry.artist,
                            "track" to entry.title,
                        )
                        if (entry.album.isNotBlank()) params["album"] = entry.album
                        if (entry.durationSeconds > 0) params["duration"] = entry.durationSeconds.toString()
                        val sig = computeLastFmSignature(params, config.apiSecret)
                        val body = FormBody.Builder().apply {
                            params.forEach { (k, v) -> add(k, v) }
                            add("api_sig", sig)
                            add("format", "json")
                        }.build()
                        executePost(Request.Builder().url(endpoint).post(body).build())
                    }
                    ScrobbleServiceType.LISTENBRAINZ -> {
                        val endpoint = config.customEndpoint.ifBlank { LISTENBRAINZ_ENDPOINT }
                        val payload = ListenBrainzPayload(
                            listen_type = "playing_now",
                            payload = listOf(
                                ListenBrainzItem(
                                    track_metadata = ListenBrainzMetadata(
                                        artist_name = entry.artist,
                                        track_name = entry.title,
                                        release_name = entry.album.ifBlank { null },
                                    ),
                                ),
                            ),
                        )
                        val req = Request.Builder()
                            .url(endpoint)
                            .addHeader("Authorization", "Token ${config.sessionKeyOrToken}")
                            .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
                            .build()
                        executePost(req)
                    }
                }
            }
        }

    fun sendEntry(entry: ScrobbleEntry, config: ScrobblerAccountConfig): Result<Unit> = runCatching {
        when (config.service) {
            ScrobbleServiceType.LAST_FM, ScrobbleServiceType.LIBRE_FM -> {
                val endpoint = config.customEndpoint.ifBlank { defaultEndpoint(config.service) }
                val params = sortedMapOf(
                    "method" to "track.scrobble",
                    "api_key" to config.apiKey,
                    "sk" to config.sessionKeyOrToken,
                    "artist" to entry.artist,
                    "track" to entry.title,
                    "timestamp" to entry.timestampSeconds.toString(),
                )
                if (entry.album.isNotBlank()) params["album"] = entry.album
                if (entry.albumArtist.isNotBlank()) params["albumArtist"] = entry.albumArtist
                if (entry.trackNumber > 0) params["trackNumber"] = entry.trackNumber.toString()
                if (entry.durationSeconds > 0) params["duration"] = entry.durationSeconds.toString()

                val sig = computeLastFmSignature(params, config.apiSecret)
                val body = FormBody.Builder().apply {
                    params.forEach { (k, v) -> add(k, v) }
                    add("api_sig", sig)
                    add("format", "json")
                }.build()
                executePost(Request.Builder().url(endpoint).post(body).build())
            }
            ScrobbleServiceType.LISTENBRAINZ -> {
                val endpoint = config.customEndpoint.ifBlank { LISTENBRAINZ_ENDPOINT }
                val payload = ListenBrainzPayload(
                    listen_type = "single",
                    payload = listOf(
                        ListenBrainzItem(
                            listened_at = entry.timestampSeconds,
                            track_metadata = ListenBrainzMetadata(
                                artist_name = entry.artist,
                                track_name = entry.title,
                                release_name = entry.album.ifBlank { null },
                            ),
                        ),
                    ),
                )
                val req = Request.Builder()
                    .url(endpoint)
                    .addHeader("Authorization", "Token ${config.sessionKeyOrToken}")
                    .post(json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                executePost(req)
            }
        }
    }

    private fun executePost(request: Request) {
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code}: ${response.message}")
            }
        }
    }

    private fun defaultEndpoint(service: ScrobbleServiceType): String = when (service) {
        ScrobbleServiceType.LAST_FM -> LASTFM_ENDPOINT
        ScrobbleServiceType.LIBRE_FM -> LIBREFM_ENDPOINT
        ScrobbleServiceType.LISTENBRAINZ -> LISTENBRAINZ_ENDPOINT
    }

    companion object {
        const val LASTFM_ENDPOINT = "https://ws.audioscrobbler.com/2.0/"
        const val LIBREFM_ENDPOINT = "https://libre.fm/2.0/"
        const val LISTENBRAINZ_ENDPOINT = "https://api.listenbrainz.org/1/submit-listens"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * Computes standard Last.fm / Libre.fm API MD5 signature over alphabetically sorted
         * parameter key/value pairs (excluding `format` and `callback`), appended with [secret].
         */
        fun computeLastFmSignature(params: Map<String, String>, secret: String): String {
            val sorted = TreeMap<String, String>()
            params.forEach { (k, v) ->
                if (k != "format" && k != "callback") sorted[k] = v
            }
            val canonical = buildString {
                sorted.forEach { (k, v) -> append(k).append(v) }
                append(secret)
            }
            val digest = MessageDigest.getInstance("MD5").digest(canonical.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}

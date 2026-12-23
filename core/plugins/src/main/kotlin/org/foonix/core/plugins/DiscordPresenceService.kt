package org.foonix.core.plugins

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.foonix.core.model.PlaybackState
import org.foonix.core.model.PlaybackStatus

@Serializable
data class DiscordPresencePayload(
    val details: String,
    val state: String,
    val largeText: String = "",
    val isPlaying: Boolean = false,
    val startTimestampMs: Long = 0L,
    val endTimestampMs: Long = 0L,
    val appName: String = "Foonix",
)

class DiscordPresenceService(
    private val httpClient: OkHttpClient = OkHttpClient(),
) {
    private val json = Json { encodeDefaults = true }

    fun buildPayload(playbackState: PlaybackState): DiscordPresencePayload {
        val track = playbackState.currentTrack
        if (track == null || playbackState.status == PlaybackStatus.STOPPED) {
            return DiscordPresencePayload(details = "Idle", state = "Foonix", isPlaying = false)
        }
        val now = System.currentTimeMillis()
        val start = now - playbackState.positionMs.coerceAtLeast(0L)
        val end = if (playbackState.durationMs > 0L) start + playbackState.durationMs else 0L
        return DiscordPresencePayload(
            details = track.title.ifBlank { track.fileName },
            state = track.artistDisplay.ifBlank { track.album },
            largeText = track.album,
            isPlaying = playbackState.status == PlaybackStatus.PLAYING,
            startTimestampMs = if (playbackState.status == PlaybackStatus.PLAYING) start else 0L,
            endTimestampMs = if (playbackState.status == PlaybackStatus.PLAYING) end else 0L,
        )
    }

    suspend fun pushPresence(
        relayUrl: String,
        playbackState: PlaybackState,
        authToken: String = "",
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (relayUrl.isBlank()) return@withContext Result.success(Unit)
        runCatching {
            val payload = json.encodeToString(buildPayload(playbackState))
            val builder = Request.Builder()
                .url(relayUrl)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            if (authToken.isNotBlank()) {
                builder.header("Authorization", "Bearer $authToken")
            }
            httpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) error("Discord RPC relay HTTP ${resp.code}")
            }
        }
    }
}

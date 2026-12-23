package org.foonix.core.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.foonix.core.database.WaveformCacheDao
import org.foonix.core.database.toDomain
import org.foonix.core.database.toEntity
import org.foonix.core.model.ReplayGainResult
import org.foonix.core.model.Track
import org.foonix.core.model.TrackVerificationResult
import org.foonix.core.model.WaveBarData
import org.foonix.core.storage.TagReader

private val engineJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

class ReplayGainController {
    suspend fun scanTracks(
        tracks: List<Track>,
        isAlbum: Boolean = false,
        writeTags: Boolean = false,
    ): List<ReplayGainResult> = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext emptyList()
        val paths = tracks.map { it.path }.distinct().toTypedArray()
        val raw = FoonixNativeBridge.scanReplayGainJson(paths, isAlbum, writeTags)
        if (raw.isBlank() || raw == "[]") return@withContext emptyList()
        runCatching {
            engineJson.decodeFromString<List<ReplayGainResult>>(raw)
        }.getOrDefault(emptyList())
    }
}

class WaveBarController(
    private val waveformCacheDao: WaveformCacheDao? = null,
) {
    suspend fun getOrGenerate(
        track: Track,
        bucketCount: Int = 256,
        forceRegenerate: Boolean = false,
    ): WaveBarData? = withContext(Dispatchers.IO) {
        if (!forceRegenerate) {
            waveformCacheDao?.getByKey(track.uniqueKey)?.toDomain()?.let { cached ->
                if (cached.sampleCount > 0) return@withContext cached
            }
        }
        val raw = FoonixNativeBridge.generateWaveBar(
            path = track.path,
            subsong = track.subsong,
            offsetMs = track.offsetMs,
            durationMs = track.durationMs,
            bucketCount = bucketCount,
        ) ?: return@withContext null

        val actualBuckets = raw.size / 3
        if (actualBuckets <= 0) return@withContext null

        val mins = ArrayList<Float>(actualBuckets)
        val maxs = ArrayList<Float>(actualBuckets)
        val rms = ArrayList<Float>(actualBuckets)
        for (i in 0 until actualBuckets) {
            mins.add(raw[i * 3])
            maxs.add(raw[i * 3 + 1])
            rms.add(raw[i * 3 + 2])
        }

        val data = WaveBarData(
            trackKey = track.uniqueKey,
            sampleCount = actualBuckets,
            minPeaks = mins,
            maxPeaks = maxs,
            rmsPeaks = rms,
            durationMs = track.durationMs,
            generatedAtMs = System.currentTimeMillis(),
        )
        waveformCacheDao?.upsert(data.toEntity())
        data
    }
}

class TrackVerifierController {
    suspend fun verifyTrack(track: Track): TrackVerificationResult = withContext(Dispatchers.IO) {
        val raw = FoonixNativeBridge.verifyTrackJson(
            path = track.path,
            subsong = track.subsong,
            offsetMs = track.offsetMs,
            durationMs = track.durationMs,
        )
        if (raw.isBlank()) {
            return@withContext TrackVerificationResult(
                trackKey = track.uniqueKey,
                path = track.path,
                isValid = false,
                expectedDurationMs = track.durationMs,
                errors = listOf("Native verification engine unavailable."),
                checkedAtMs = System.currentTimeMillis(),
            )
        }
        runCatching {
            engineJson.decodeFromString<TrackVerificationResult>(raw)
        }.getOrElse { ex ->
            TrackVerificationResult(
                trackKey = track.uniqueKey,
                path = track.path,
                isValid = false,
                expectedDurationMs = track.durationMs,
                errors = listOf("Failed to parse verification report: ${ex.message}"),
                checkedAtMs = System.currentTimeMillis(),
            )
        }
    }

    suspend fun verifyTracks(tracks: List<Track>): List<TrackVerificationResult> =
        tracks.map { verifyTrack(it) }
}

/**
 * Adapter plugging native TagLib JNI metadata reading into `:core:storage`'s [LibraryScanner].
 */
class TagLibReaderAdapter : TagReader {
    override fun readTags(path: String): Track? {
        val raw = FoonixNativeBridge.readTagsJson(path, -1)
        if (raw.isBlank() || raw == "{}") return null
        return runCatching {
            engineJson.decodeFromString<Track>(raw)
        }.getOrNull()
    }

    fun writeTags(path: String, tagsJson: String): Boolean =
        FoonixNativeBridge.writeTagsJson(path, tagsJson)

    fun readEmbeddedArt(path: String): ByteArray? =
        FoonixNativeBridge.readEmbeddedArt(path)

    fun writeEmbeddedArt(path: String, data: ByteArray, mimeType: String): Boolean =
        FoonixNativeBridge.writeEmbeddedArt(path, data, mimeType)

    fun removeEmbeddedArt(path: String): Boolean =
        FoonixNativeBridge.removeEmbeddedArt(path)
}

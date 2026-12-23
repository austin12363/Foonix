package org.foonix.core.engine

import org.foonix.core.model.AudioAnalysisFrame
import org.foonix.core.model.OutputBackend
import org.foonix.core.model.PlaybackStatus

/**
 * Safe JNI facade over `libfoonix_engine.so`.
 *
 * All native calls are guarded by [isNativeLoaded] so JVM unit tests and environments
 * without native libraries never crash with [UnsatisfiedLinkError].
 */
object FoonixNativeBridge {
    const val LIBRARY_NAME = "foonix_engine"

    @Volatile
    var isNativeLoaded: Boolean = false
        private set

    @Volatile
    var loadError: Throwable? = null
        private set

    init {
        try {
            System.loadLibrary(LIBRARY_NAME)
            isNativeLoaded = true
        } catch (t: Throwable) {
            isNativeLoaded = false
            loadError = t
        }
    }

    // --- Public safe wrappers ---

    fun initEngine(): Boolean =
        if (isNativeLoaded) runCatching { nativeInitEngine() }.getOrDefault(false) else false

    fun destroyEngine() {
        if (isNativeLoaded) runCatching { nativeDestroyEngine() }
    }

    fun openTrack(path: String, subsong: Int = -1, offsetMs: Long = 0L, durationMs: Long = 0L): Boolean =
        if (isNativeLoaded) runCatching { nativeOpenTrack(path, subsong, offsetMs, durationMs) }.getOrDefault(false) else false

    fun preloadNextTrack(path: String, subsong: Int = -1, offsetMs: Long = 0L, durationMs: Long = 0L): Boolean =
        if (isNativeLoaded) runCatching { nativePreloadNextTrack(path, subsong, offsetMs, durationMs) }.getOrDefault(false) else false

    fun play() {
        if (isNativeLoaded) runCatching { nativePlay() }
    }

    fun pause() {
        if (isNativeLoaded) runCatching { nativePause() }
    }

    fun stop() {
        if (isNativeLoaded) runCatching { nativeStop() }
    }

    fun seekMs(positionMs: Long): Boolean =
        if (isNativeLoaded) runCatching { nativeSeekMs(positionMs) }.getOrDefault(false) else false

    fun setVolume(volume: Float) {
        if (isNativeLoaded) runCatching { nativeSetVolume(volume.coerceIn(0f, 1f)) }
    }

    fun setOutputConfig(
        backend: OutputBackend,
        sampleRateHz: Int,
        bufferSizeFrames: Int,
        bitDepth: Int,
        exclusiveMode: Boolean,
    ) {
        if (isNativeLoaded) {
            runCatching {
                nativeSetOutputConfig(backend.ordinal, sampleRateHz, bufferSizeFrames, bitDepth, exclusiveMode)
            }
        }
    }

    fun setFadingConfig(fadeOnPauseMs: Int, fadeOnSeekMs: Int, crossfadeMs: Int) {
        if (isNativeLoaded) {
            runCatching { nativeSetFadingConfig(fadeOnPauseMs, fadeOnSeekMs, crossfadeMs) }
        }
    }

    fun setReplayGain(gainDb: Float, peak: Float, preventClipping: Boolean) {
        if (isNativeLoaded) {
            runCatching { nativeSetReplayGain(gainDb, peak, preventClipping) }
        }
    }

    fun getPositionMs(): Long =
        if (isNativeLoaded) runCatching { nativeGetPositionMs() }.getOrDefault(0L) else 0L

    fun getDurationMs(): Long =
        if (isNativeLoaded) runCatching { nativeGetDurationMs() }.getOrDefault(0L) else 0L

    fun getPlaybackState(): PlaybackStatus {
        if (!isNativeLoaded) return PlaybackStatus.STOPPED
        val code = runCatching { nativeGetPlaybackState() }.getOrDefault(0)
        return PlaybackStatus.entries.getOrNull(code) ?: PlaybackStatus.STOPPED
    }

    fun getAudioAnalysis(
        spectrumSize: Int = 64,
        waveformSize: Int = 128,
        timestampMs: Long = System.currentTimeMillis(),
    ): AudioAnalysisFrame {
        if (!isNativeLoaded) {
            return AudioAnalysisFrame(timestampMs = timestampMs)
        }
        val spectrum = FloatArray(spectrumSize)
        val waveLeft = FloatArray(waveformSize)
        val waveRight = FloatArray(waveformSize)
        val levels = FloatArray(6) { idx -> if (idx < 4) -60f else 0f }
        val ok = runCatching {
            nativeGetAudioAnalysis(spectrum, waveLeft, waveRight, levels)
        }.getOrDefault(false)
        if (!ok) return AudioAnalysisFrame(timestampMs = timestampMs)
        return AudioAnalysisFrame(
            timestampMs = timestampMs,
            sampleRate = levels[4].toInt().takeIf { it > 0 } ?: 48000,
            channels = levels[5].toInt().takeIf { it > 0 } ?: 2,
            spectrumMagnitudes = spectrum.toList(),
            waveformLeft = waveLeft.toList(),
            waveformRight = waveRight.toList(),
            vuLeftDb = levels[0],
            vuRightDb = levels[1],
            peakLeftDb = levels[2],
            peakRightDb = levels[3],
        )
    }

    fun pullAudioTrackPcm(outPcm: FloatArray, frames: Int): Int =
        if (isNativeLoaded) runCatching { nativePullAudioTrackPcm(outPcm, frames) }.getOrDefault(0) else 0

    fun setDspChainJson(json: String): Boolean =
        if (isNativeLoaded) runCatching { nativeSetDspChainJson(json) }.getOrDefault(false) else false

    fun setEqualiserJson(json: String): Boolean =
        if (isNativeLoaded) runCatching { nativeSetEqualiserJson(json) }.getOrDefault(false) else false

    fun listDecoders(): String =
        if (isNativeLoaded) runCatching { nativeListDecoders() }.getOrDefault("[]") else "[]"

    fun listArchiveEntries(archivePath: String): String =
        if (isNativeLoaded) runCatching { nativeListArchiveEntries(archivePath) }.getOrDefault("[]") else "[]"

    fun startConversion(jobJson: String): Boolean =
        if (isNativeLoaded) runCatching { nativeStartConversion(jobJson) }.getOrDefault(false) else false

    fun getConversionProgressJson(jobId: String): String =
        if (isNativeLoaded) runCatching { nativeGetConversionProgressJson(jobId) }.getOrDefault("{}") else "{}"

    fun cancelConversion(jobId: String) {
        if (isNativeLoaded) runCatching { nativeCancelConversion(jobId) }
    }

    fun readTagsJson(path: String, subsong: Int = -1): String =
        if (isNativeLoaded) runCatching { nativeReadTagsJson(path, subsong) }.getOrDefault("") else ""

    fun writeTagsJson(path: String, tagsJson: String): Boolean =
        if (isNativeLoaded) runCatching { nativeWriteTagsJson(path, tagsJson) }.getOrDefault(false) else false

    fun readEmbeddedArt(path: String): ByteArray? =
        if (isNativeLoaded) runCatching { nativeReadEmbeddedArt(path) }.getOrNull() else null

    fun writeEmbeddedArt(path: String, data: ByteArray, mimeType: String): Boolean =
        if (isNativeLoaded) runCatching { nativeWriteEmbeddedArt(path, data, mimeType) }.getOrDefault(false) else false

    fun removeEmbeddedArt(path: String): Boolean =
        if (isNativeLoaded) runCatching { nativeRemoveEmbeddedArt(path) }.getOrDefault(false) else false

    fun scanReplayGainJson(paths: Array<String>, isAlbum: Boolean, writeTags: Boolean): String =
        if (isNativeLoaded) runCatching { nativeScanReplayGainJson(paths, isAlbum, writeTags) }.getOrDefault("[]") else "[]"

    fun generateWaveBar(
        path: String,
        subsong: Int = -1,
        offsetMs: Long = 0L,
        durationMs: Long = 0L,
        bucketCount: Int = 256,
    ): FloatArray? =
        if (isNativeLoaded) {
            runCatching { nativeGenerateWaveBar(path, subsong, offsetMs, durationMs, bucketCount) }.getOrNull()
        } else null

    fun verifyTrackJson(path: String, subsong: Int = -1, offsetMs: Long = 0L, durationMs: Long = 0L): String =
        if (isNativeLoaded) runCatching { nativeVerifyTrackJson(path, subsong, offsetMs, durationMs) }.getOrDefault("") else ""

    // --- Exact JNI contract (matched by native/engine/src/jni/FoonixJni.cpp) ---

    private external fun nativeInitEngine(): Boolean
    private external fun nativeDestroyEngine()

    private external fun nativeOpenTrack(path: String, subsong: Int, offsetMs: Long, durationMs: Long): Boolean
    private external fun nativePreloadNextTrack(path: String, subsong: Int, offsetMs: Long, durationMs: Long): Boolean
    private external fun nativePlay()
    private external fun nativePause()
    private external fun nativeStop()
    private external fun nativeSeekMs(positionMs: Long): Boolean
    private external fun nativeSetVolume(volume: Float)
    private external fun nativeSetOutputConfig(
        backendId: Int,
        sampleRateHz: Int,
        bufferSizeFrames: Int,
        bitDepth: Int,
        exclusiveMode: Boolean,
    )
    private external fun nativeSetFadingConfig(fadeOnPauseMs: Int, fadeOnSeekMs: Int, crossfadeMs: Int)
    private external fun nativeSetReplayGain(gainDb: Float, peak: Float, preventClipping: Boolean)
    private external fun nativeGetPositionMs(): Long
    private external fun nativeGetDurationMs(): Long
    private external fun nativeGetPlaybackState(): Int
    private external fun nativeGetAudioAnalysis(
        outSpectrum: FloatArray,
        outWaveLeft: FloatArray,
        outWaveRight: FloatArray,
        outLevels: FloatArray,
    ): Boolean
    private external fun nativePullAudioTrackPcm(outPcm: FloatArray, frames: Int): Int

    private external fun nativeSetDspChainJson(json: String): Boolean
    private external fun nativeSetEqualiserJson(json: String): Boolean

    private external fun nativeListDecoders(): String
    private external fun nativeListArchiveEntries(archivePath: String): String

    private external fun nativeStartConversion(jobJson: String): Boolean
    private external fun nativeGetConversionProgressJson(jobId: String): String
    private external fun nativeCancelConversion(jobId: String)

    private external fun nativeReadTagsJson(path: String, subsong: Int): String
    private external fun nativeWriteTagsJson(path: String, tagsJson: String): Boolean
    private external fun nativeReadEmbeddedArt(path: String): ByteArray?
    private external fun nativeWriteEmbeddedArt(path: String, data: ByteArray, mimeType: String): Boolean
    private external fun nativeRemoveEmbeddedArt(path: String): Boolean
    private external fun nativeScanReplayGainJson(paths: Array<String>, isAlbum: Boolean, writeTags: Boolean): String
    private external fun nativeGenerateWaveBar(
        path: String,
        subsong: Int,
        offsetMs: Long,
        durationMs: Long,
        bucketCount: Int,
    ): FloatArray?
    private external fun nativeVerifyTrackJson(path: String, subsong: Int, offsetMs: Long, durationMs: Long): String
}

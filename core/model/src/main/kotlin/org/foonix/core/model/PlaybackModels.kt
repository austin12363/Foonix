package org.foonix.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class PlaybackMode {
    DEFAULT,
    REPEAT_PLAYLIST,
    REPEAT_ALBUM,
    REPEAT_TRACK,
    SHUFFLE_TRACKS,
    SHUFFLE_ALBUMS,
    RANDOM,
}

@Serializable
enum class PlaybackStatus {
    STOPPED,
    PLAYING,
    PAUSED,
    BUFFERING,
    ERROR,
}

@Serializable
data class PlaybackState(
    val status: PlaybackStatus = PlaybackStatus.STOPPED,
    val currentTrack: Track? = null,
    val playlistId: Long? = null,
    val playlistIndex: Int = -1,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1.0f,
    val isMuted: Boolean = false,
    val playbackMode: PlaybackMode = PlaybackMode.DEFAULT,
    val playbackRate: Float = 1.0f,
    val pitchSemitones: Float = 0.0f,
    val stopAfterCurrent: Boolean = false,
    val activeOutputBackend: OutputBackend = OutputBackend.AAUDIO_LOW_LATENCY,
    val errorMessage: String? = null,
)

@Serializable
enum class OutputBackend {
    AAUDIO_LOW_LATENCY,
    AAUDIO_BALANCED,
    USB_DAC_HIGH_RES,
    OPENSL_ES,
    AUDIO_TRACK,
}

@Serializable
data class OutputConfig(
    val backend: OutputBackend = OutputBackend.AAUDIO_LOW_LATENCY,
    val sampleRateHz: Int = 0,
    val bufferSizeFrames: Int = 0,
    val bitDepth: Int = 0,
    val exclusiveMode: Boolean = false,
    val gaplessEnabled: Boolean = true,
    val fadeOnPauseMs: Int = 150,
    val fadeOnSeekMs: Int = 50,
    val replayGainMode: ReplayGainMode = ReplayGainMode.OFF,
    val replayGainPreampDb: Float = 0f,
    val replayGainNoInfoPreampDb: Float = 0f,
    val replayGainPreventClipping: Boolean = true,
    val ditherEnabled: Boolean = false,
    val usbDeviceId: Int? = null,
)

@Serializable
enum class ReplayGainMode {
    OFF,
    TRACK,
    ALBUM,
    TRACK_PEAK_ONLY,
    ALBUM_PEAK_ONLY,
}

@Serializable
data class DspNodeConfig(
    val id: String,
    val type: String,
    val displayName: String,
    val enabled: Boolean = true,
    val params: Map<String, String> = emptyMap(),
)

@Serializable
data class DspChainConfig(
    val id: String = "default",
    val name: String = "Default",
    val enabled: Boolean = true,
    val nodes: List<DspNodeConfig> = emptyList(),
    val updatedAtMs: Long = 0L,
)

@Serializable
data class EqBand(
    val frequencyHz: Float,
    val gainDb: Float = 0f,
    val qFactor: Float = 1.41f,
)

@Serializable
data class EqualiserConfig(
    val id: String = "default",
    val name: String = "Flat",
    val enabled: Boolean = false,
    val preampDb: Float = 0f,
    val bands: List<EqBand> = DEFAULT_FREQUENCIES.map { EqBand(frequencyHz = it) },
) {
    companion object {
        val DEFAULT_FREQUENCIES: List<Float> = listOf(
            31.5f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f,
        )
    }
}

@Serializable
data class AudioAnalysisFrame(
    val timestampMs: Long = 0L,
    val sampleRate: Int = 48000,
    val channels: Int = 2,
    val spectrumMagnitudes: List<Float> = emptyList(),
    val waveformLeft: List<Float> = emptyList(),
    val waveformRight: List<Float> = emptyList(),
    val vuLeftDb: Float = -60f,
    val vuRightDb: Float = -60f,
    val peakLeftDb: Float = -60f,
    val peakRightDb: Float = -60f,
)

@Serializable
data class ReplayGainResult(
    val trackKey: String,
    val trackGainDb: Float,
    val trackPeak: Float,
    val albumGainDb: Float? = null,
    val albumPeak: Float? = null,
    val loudnessLufs: Float = -18f,
    val truePeakDb: Float = 0f,
    val writtenToTag: Boolean = false,
    val error: String? = null,
)

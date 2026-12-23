package org.foonix.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ConversionMode {
    SINGLE_FILE_PER_TRACK,
    MULTI_TRACK_IMAGE_CUE,
    SINGLE_MERGED_FILE,
    GENERATE_PREVIEW,
}

@Serializable
enum class ConflictPolicy {
    ASK,
    OVERWRITE,
    SKIP,
    RENAME,
}

@Serializable
enum class ConversionStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

@Serializable
data class EncoderProfile(
    val id: String,
    val name: String,
    val codec: String,
    val container: String,
    val extension: String,
    val isLossless: Boolean,
    val bitrateKbps: Int = 0,
    val qualityLevel: Float = 0f,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val channels: Int = 0,
    val vbr: Boolean = true,
    val extraArgs: String = "",
    val isBuiltIn: Boolean = false,
)

@Serializable
data class ConversionRequest(
    val id: String,
    val tracks: List<Track>,
    val encoderProfile: EncoderProfile,
    val outputDirectory: String,
    val outputPattern: String = "[%album artist% - ]%album%/[%track%. ]%title%",
    val mode: ConversionMode = ConversionMode.SINGLE_FILE_PER_TRACK,
    val conflictPolicy: ConflictPolicy = ConflictPolicy.RENAME,
    val preserveTags: Boolean = true,
    val preserveCoverArt: Boolean = true,
    val applyReplayGain: Boolean = false,
    val applyDspChain: Boolean = false,
    val dspChainId: String? = null,
    val targetSampleRateHz: Int = 0,
    val targetBitDepth: Int = 0,
    val ditherEnabled: Boolean = false,
    val parallelWorkers: Int = 2,
    val previewDurationMs: Long = 30_000L,
)

@Serializable
data class ConversionJob(
    val id: String,
    val request: ConversionRequest,
    val status: ConversionStatus = ConversionStatus.QUEUED,
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val skippedCount: Int = 0,
    val currentFile: String = "",
    val overallProgress: Float = 0f,
    val startedAtMs: Long = 0L,
    val finishedAtMs: Long = 0L,
    val errorMessages: List<String> = emptyList(),
)

@Serializable
data class ConversionProgress(
    val jobId: String,
    val trackKey: String,
    val outputPath: String,
    val status: ConversionStatus,
    val trackProgress: Float = 0f,
    val overallProgress: Float = 0f,
    val completedTracks: Int = 0,
    val totalTracks: Int = 0,
    val speedFactor: Float = 0f,
    val error: String? = null,
)

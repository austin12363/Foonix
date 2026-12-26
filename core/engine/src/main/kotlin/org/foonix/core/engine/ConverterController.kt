package org.foonix.core.engine

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.foonix.core.model.ConflictPolicy
import org.foonix.core.model.ConversionJob
import org.foonix.core.model.ConversionMode
import org.foonix.core.model.ConversionProgress
import org.foonix.core.model.ConversionRequest
import org.foonix.core.model.ConversionStatus
import org.foonix.core.model.Track
import org.foonix.core.scripting.FormatContext
import org.foonix.core.scripting.TitleFormatter
import org.foonix.core.storage.CueParser
import java.io.File

@Serializable
data class PlannedConversionItem(
    val trackKey: String,
    val sourcePath: String,
    val subsong: Int,
    val offsetMs: Long,
    val durationMs: Long,
    val outputPath: String,
    val skipped: Boolean = false,
    val rgGainDb: Float? = null,
    val rgPeak: Float? = null,
)

@Serializable
data class NativeConversionPayload(
    val jobId: String,
    val codec: String,
    val container: String,
    val extension: String,
    val isLossless: Boolean,
    val bitrateKbps: Int,
    val qualityLevel: Float,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val channels: Int,
    val vbr: Boolean,
    val extraArgs: String,
    val mode: String,
    val preserveTags: Boolean,
    val preserveCoverArt: Boolean,
    val applyReplayGain: Boolean,
    val applyDspChain: Boolean,
    val dspChainId: String?,
    val dspChainJson: String = "",
    val ditherEnabled: Boolean,
    val parallelWorkers: Int,
    val previewDurationMs: Long,
    val items: List<PlannedConversionItem>,
)

interface ConversionEngineAdapter {
    fun startConversion(jobJson: String): Boolean
    fun getConversionProgressJson(jobId: String): String
    fun cancelConversion(jobId: String)
}

object DefaultConversionEngineAdapter : ConversionEngineAdapter {
    override fun startConversion(jobJson: String): Boolean = FoonixNativeBridge.startConversion(jobJson)
    override fun getConversionProgressJson(jobId: String): String = FoonixNativeBridge.getConversionProgressJson(jobId)
    override fun cancelConversion(jobId: String) = FoonixNativeBridge.cancelConversion(jobId)
}

class ConverterController(
    private val titleFormatter: TitleFormatter = TitleFormatter(),
    private val engine: ConversionEngineAdapter = DefaultConversionEngineAdapter,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val fileExists: (String) -> Boolean = { File(it).exists() },
    private val dspChainResolver: ((String?) -> String)? = null,
    private val sourcePathResolver: ((Track) -> String)? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _activeJob = MutableStateFlow<ConversionJob?>(null)
    val activeJob: StateFlow<ConversionJob?> = _activeJob.asStateFlow()

    private val _progress = MutableStateFlow<ConversionProgress?>(null)
    val progress: StateFlow<ConversionProgress?> = _progress.asStateFlow()

    private var pollJob: Job? = null

    fun resolveOutputPath(
        request: ConversionRequest,
        track: Track,
        listIndex: Int = 1,
        listTotal: Int = request.tracks.size,
    ): String {
        val ctx = FormatContext(listIndex = listIndex, listTotal = listTotal)
        val sanitizedRelative = request.outputPattern
            .replace('\\', '/')
            .split('/')
            .map { patternSegment ->
                val evaluated = titleFormatter.format(patternSegment, track, ctx)
                sanitizeSegment(evaluated)
            }
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("/")
            .ifBlank { sanitizeSegment(track.fileName.ifBlank { "track_$listIndex" }) }

        val ext = request.encoderProfile.extension.trimStart('.').lowercase()
        val withExt = if (ext.isNotEmpty() && !sanitizedRelative.lowercase().endsWith(".$ext")) {
            "$sanitizedRelative.$ext"
        } else sanitizedRelative

        val base = request.outputDirectory.trimEnd('/', '\\')
        return if (base.isEmpty()) withExt else "$base/$withExt"
    }

    fun applyConflictPolicy(
        candidatePath: String,
        policy: ConflictPolicy,
        occupiedPaths: Set<String> = emptySet(),
    ): Pair<String, Boolean> {
        val exists = candidatePath in occupiedPaths || fileExists(candidatePath)
        if (!exists) return candidatePath to false
        return when (policy) {
            ConflictPolicy.OVERWRITE -> candidatePath to false
            ConflictPolicy.SKIP -> candidatePath to true
            ConflictPolicy.ASK -> candidatePath to true
            ConflictPolicy.RENAME -> {
                val dot = candidatePath.lastIndexOf('.')
                val slash = candidatePath.lastIndexOf('/')
                val hasExt = dot > slash
                val stem = if (hasExt) candidatePath.substring(0, dot) else candidatePath
                val ext = if (hasExt) candidatePath.substring(dot) else ""
                var counter = 1
                var renamed = "$stem ($counter)$ext"
                while (renamed in occupiedPaths || fileExists(renamed)) {
                    counter++
                    renamed = "$stem ($counter)$ext"
                }
                renamed to false
            }
        }
    }

    fun planConversion(request: ConversionRequest): List<PlannedConversionItem> {
        val occupied = mutableSetOf<String>()
        if (request.mode == ConversionMode.MULTI_TRACK_IMAGE_CUE ||
            request.mode == ConversionMode.SINGLE_MERGED_FILE
        ) {
            val anchor = request.tracks.firstOrNull() ?: return emptyList()
            val rawPath = resolveOutputPath(request, anchor, 1, request.tracks.size)
            val (finalPath, skipped) = applyConflictPolicy(rawPath, request.conflictPolicy, occupied)
            occupied.add(finalPath)
            return request.tracks.map { track ->
                val resolvedSrc = runCatching { sourcePathResolver?.invoke(track) ?: track.path }.getOrDefault(track.path)
                val rgGain = if (request.applyReplayGain) (track.replayGainAlbumGain ?: track.replayGainTrackGain) else null
                val rgPeak = if (request.applyReplayGain) (track.replayGainAlbumPeak ?: track.replayGainTrackPeak) else null
                PlannedConversionItem(
                    trackKey = track.uniqueKey,
                    sourcePath = resolvedSrc,
                    subsong = track.subsong,
                    offsetMs = track.offsetMs,
                    durationMs = track.durationMs,
                    outputPath = finalPath,
                    skipped = skipped,
                    rgGainDb = rgGain,
                    rgPeak = rgPeak,
                )
            }
        }

        return request.tracks.mapIndexed { index, track ->
            val rawPath = resolveOutputPath(request, track, index + 1, request.tracks.size)
            val (finalPath, skipped) = applyConflictPolicy(rawPath, request.conflictPolicy, occupied)
            if (!skipped) occupied.add(finalPath)
            val resolvedSrc = runCatching { sourcePathResolver?.invoke(track) ?: track.path }.getOrDefault(track.path)
            val rgGain = if (request.applyReplayGain) (track.replayGainAlbumGain ?: track.replayGainTrackGain) else null
            val rgPeak = if (request.applyReplayGain) (track.replayGainAlbumPeak ?: track.replayGainTrackPeak) else null
            PlannedConversionItem(
                trackKey = track.uniqueKey,
                sourcePath = resolvedSrc,
                subsong = track.subsong,
                offsetMs = track.offsetMs,
                durationMs = track.durationMs,
                outputPath = finalPath,
                skipped = skipped,
                rgGainDb = rgGain,
                rgPeak = rgPeak,
            )
        }
    }

    fun buildAlbumCueSheet(request: ConversionRequest, outputAudioPath: String): String {
        val audioFileName = File(outputAudioPath).name
        val fileType = when (request.encoderProfile.extension.lowercase().trimStart('.')) {
            "mp3" -> "MP3"
            "aiff", "aif" -> "AIFF"
            else -> "WAVE"
        }
        return CueParser.write(
            tracks = request.tracks,
            audioFileName = audioFileName,
            fileType = fileType,
        )
    }

    fun start(request: ConversionRequest): ConversionJob {
        val planned = planConversion(request)
        val skippedCount = planned.count { it.skipped }
        val activeItems = planned.filterNot { it.skipped }

        val now = System.currentTimeMillis()
        if (activeItems.isEmpty()) {
            val doneJob = ConversionJob(
                id = request.id,
                request = request,
                status = ConversionStatus.COMPLETED,
                skippedCount = skippedCount,
                overallProgress = 1f,
                startedAtMs = now,
                finishedAtMs = now,
            )
            _activeJob.value = doneJob
            _progress.value = ConversionProgress(
                jobId = request.id,
                trackKey = "",
                outputPath = "",
                status = ConversionStatus.COMPLETED,
                overallProgress = 1f,
                totalTracks = request.tracks.size,
            )
            return doneJob
        }

        // Ensure destination directories exist before invoking native FFmpeg muxer
        activeItems.map { File(it.outputPath).parentFile }.distinct().forEach { dir ->
            runCatching { dir?.mkdirs() }
        }
        val resolvedDspJson = if (request.applyDspChain) {
            runCatching { dspChainResolver?.invoke(request.dspChainId).orEmpty() }.getOrDefault("")
        } else ""

        val payload = NativeConversionPayload(
            jobId = request.id,
            codec = request.encoderProfile.codec,
            container = request.encoderProfile.container,
            extension = request.encoderProfile.extension,
            isLossless = request.encoderProfile.isLossless,
            bitrateKbps = request.encoderProfile.bitrateKbps,
            qualityLevel = request.encoderProfile.qualityLevel,
            sampleRateHz = request.targetSampleRateHz.takeIf { it > 0 } ?: request.encoderProfile.sampleRateHz,
            bitDepth = request.targetBitDepth.takeIf { it > 0 } ?: request.encoderProfile.bitDepth,
            channels = request.encoderProfile.channels,
            vbr = request.encoderProfile.vbr,
            extraArgs = request.encoderProfile.extraArgs,
            mode = request.mode.name,
            preserveTags = request.preserveTags,
            preserveCoverArt = request.preserveCoverArt,
            applyReplayGain = request.applyReplayGain,
            applyDspChain = request.applyDspChain,
            dspChainId = request.dspChainId,
            dspChainJson = resolvedDspJson,
            ditherEnabled = request.ditherEnabled,
            parallelWorkers = request.parallelWorkers.coerceIn(1, 8),
            previewDurationMs = request.previewDurationMs,
            items = activeItems,
        )

        val started = engine.startConversion(json.encodeToString(payload))
        val job = ConversionJob(
            id = request.id,
            request = request,
            status = if (started) ConversionStatus.RUNNING else ConversionStatus.FAILED,
            skippedCount = skippedCount,
            startedAtMs = now,
            finishedAtMs = if (started) 0L else now,
            errorMessages = if (started) emptyList() else listOf("Native conversion engine unavailable or rejected job."),
        )
        _activeJob.value = job

        if (started) {
            if (request.mode == ConversionMode.MULTI_TRACK_IMAGE_CUE) {
                val targetAudio = activeItems.first().outputPath
                val cuePath = targetAudio.substringBeforeLast('.') + ".cue"
                val cueText = buildAlbumCueSheet(request, targetAudio)
                runCatching {
                    val cueFile = File(cuePath)
                    cueFile.parentFile?.mkdirs()
                    cueFile.writeText(cueText, Charsets.UTF_8)
                }
            }
            startPolling(request.id)
        }
        return job
    }

    fun cancel() {
        val id = _activeJob.value?.id ?: return
        pollJob?.cancel()
        engine.cancelConversion(id)
        _activeJob.value = _activeJob.value?.copy(
            status = ConversionStatus.CANCELLED,
            finishedAtMs = System.currentTimeMillis(),
        )
        _progress.value = _progress.value?.copy(status = ConversionStatus.CANCELLED)
    }

    private fun startPolling(jobId: String) {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val raw = engine.getConversionProgressJson(jobId)
                if (raw.isNotBlank() && raw != "{}") {
                    val parsed = runCatching { json.decodeFromString<ConversionProgress>(raw) }.getOrNull()
                    if (parsed != null) {
                        _progress.value = parsed
                        _activeJob.value = _activeJob.value?.copy(
                            status = parsed.status,
                            completedCount = parsed.completedTracks,
                            overallProgress = parsed.overallProgress,
                            currentFile = parsed.outputPath,
                            finishedAtMs = if (parsed.status in TERMINAL_STATUSES) System.currentTimeMillis() else 0L,
                            errorMessages = if (!parsed.error.isNullOrBlank()) listOf(parsed.error!!) else emptyList(),
                        )
                        if (parsed.status in TERMINAL_STATUSES) break
                    }
                }
                delay(200L)
            }
        }
    }

    private fun sanitizeSegment(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trimEnd('.')

    companion object {
        private val TERMINAL_STATUSES = setOf(
            ConversionStatus.COMPLETED,
            ConversionStatus.FAILED,
            ConversionStatus.CANCELLED,
        )
    }
}

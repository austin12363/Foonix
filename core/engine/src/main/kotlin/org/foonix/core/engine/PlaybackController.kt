package org.foonix.core.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.foonix.core.database.TrackRepository
import org.foonix.core.model.AudioAnalysisFrame
import org.foonix.core.model.DspChainConfig
import org.foonix.core.model.DspNodeConfig
import org.foonix.core.model.EqualiserConfig
import org.foonix.core.model.OutputBackend
import org.foonix.core.model.OutputConfig
import org.foonix.core.model.PlaybackMode
import org.foonix.core.model.PlaybackState
import org.foonix.core.model.PlaybackStatus
import org.foonix.core.model.QueueItem
import org.foonix.core.model.ReplayGainMode
import org.foonix.core.model.Track
import kotlin.random.Random

/**
 * Abstraction over [FoonixNativeBridge] enabling deterministic JVM unit tests.
 */
interface NativeEngineAdapter {
    fun initEngine(): Boolean
    fun destroyEngine()
    fun openTrack(track: Track): Boolean
    fun preloadNextTrack(track: Track): Boolean
    fun play()
    fun pause()
    fun stop()
    fun seekMs(positionMs: Long): Boolean
    fun setVolume(volume: Float)
    fun setOutputConfig(config: OutputConfig)
    fun setFadingConfig(fadeOnPauseMs: Int, fadeOnSeekMs: Int, crossfadeMs: Int)
    fun setReplayGain(gainDb: Float, peak: Float, preventClipping: Boolean)
    fun getPositionMs(): Long
    fun getDurationMs(): Long
    fun getPlaybackState(): PlaybackStatus = PlaybackStatus.PLAYING
    fun getAudioAnalysis(): AudioAnalysisFrame
    fun setDspChainJson(json: String): Boolean
    fun setEqualiserJson(json: String): Boolean
    fun pullAudioTrackPcm(outPcm: FloatArray, frames: Int): Int
}

object DefaultNativeEngineAdapter : NativeEngineAdapter {
    override fun initEngine(): Boolean = FoonixNativeBridge.initEngine()
    override fun destroyEngine() = FoonixNativeBridge.destroyEngine()
    override fun openTrack(track: Track): Boolean =
        FoonixNativeBridge.openTrack(track.path, track.subsong, track.offsetMs, track.durationMs)
    override fun preloadNextTrack(track: Track): Boolean =
        FoonixNativeBridge.preloadNextTrack(track.path, track.subsong, track.offsetMs, track.durationMs)
    override fun play() = FoonixNativeBridge.play()
    override fun pause() = FoonixNativeBridge.pause()
    override fun stop() = FoonixNativeBridge.stop()
    override fun seekMs(positionMs: Long): Boolean = FoonixNativeBridge.seekMs(positionMs)
    override fun setVolume(volume: Float) = FoonixNativeBridge.setVolume(volume)
    override fun setOutputConfig(config: OutputConfig) {
        FoonixNativeBridge.setOutputConfig(
            backend = config.backend,
            sampleRateHz = config.sampleRateHz,
            bufferSizeFrames = config.bufferSizeFrames,
            bitDepth = config.bitDepth,
            exclusiveMode = config.exclusiveMode,
        )
        FoonixNativeBridge.setFadingConfig(config.fadeOnPauseMs, config.fadeOnSeekMs, 0)
    }
    override fun setFadingConfig(fadeOnPauseMs: Int, fadeOnSeekMs: Int, crossfadeMs: Int) =
        FoonixNativeBridge.setFadingConfig(fadeOnPauseMs, fadeOnSeekMs, crossfadeMs)
    override fun setReplayGain(gainDb: Float, peak: Float, preventClipping: Boolean) =
        FoonixNativeBridge.setReplayGain(gainDb, peak, preventClipping)
    override fun getPositionMs(): Long = FoonixNativeBridge.getPositionMs()
    override fun getDurationMs(): Long = FoonixNativeBridge.getDurationMs()
    override fun getPlaybackState(): PlaybackStatus = FoonixNativeBridge.getPlaybackState()
    override fun getAudioAnalysis(): AudioAnalysisFrame = FoonixNativeBridge.getAudioAnalysis()
    override fun setDspChainJson(json: String): Boolean = FoonixNativeBridge.setDspChainJson(json)
    override fun setEqualiserJson(json: String): Boolean = FoonixNativeBridge.setEqualiserJson(json)
    override fun pullAudioTrackPcm(outPcm: FloatArray, frames: Int): Int =
        FoonixNativeBridge.pullAudioTrackPcm(outPcm, frames)
}

class PlaybackController(
    private val engine: NativeEngineAdapter = DefaultNativeEngineAdapter,
    private val trackRepository: TrackRepository? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val random: Random = Random.Default,
    private val startPolling: Boolean = true,
    private val trackPathResolver: ((Track) -> Track)? = null,
    private val onAudioFocusRequest: ((Boolean) -> Boolean)? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _playlist = MutableStateFlow<List<Track>>(emptyList())
    val playlist: StateFlow<List<Track>> = _playlist.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueItem>>(emptyList())
    val queue: StateFlow<List<QueueItem>> = _queue.asStateFlow()

    private val _outputConfig = MutableStateFlow(OutputConfig())
    val outputConfig: StateFlow<OutputConfig> = _outputConfig.asStateFlow()

    private val _dspChain = MutableStateFlow(defaultDspChainConfig())
    val dspChain: StateFlow<DspChainConfig> = _dspChain.asStateFlow()

    private val _equaliser = MutableStateFlow(EqualiserConfig())
    val equaliser: StateFlow<EqualiserConfig> = _equaliser.asStateFlow()

    private val _analysisFrame = MutableStateFlow(AudioAnalysisFrame())
    val analysisFrame: StateFlow<AudioAnalysisFrame> = _analysisFrame.asStateFlow()

    private val _sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingMs: StateFlow<Long?> = _sleepTimerRemainingMs.asStateFlow()

    private val _followCursor = MutableStateFlow(true)
    val followCursor: StateFlow<Boolean> = _followCursor.asStateFlow()

    private var activePlaylistId: Long? = null
    private var nextQueueId: Long = 1L
    private var shuffleOrder: List<Int> = emptyList()
    private var shufflePointer: Int = -1
    private val history = ArrayDeque<Int>()
    private var cursorIndex: Int = -1
    private var analysisJob: Job? = null
    private var audioTrackJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var statsRecordedForKey: String? = null
    private var crossfadeMs: Int = 0

    init {
        engine.initEngine()
        engine.setOutputConfig(_outputConfig.value)
    }

    fun release() {
        analysisJob?.cancel()
        stopAudioTrackPump()
        sleepTimerJob?.cancel()
        onAudioFocusRequest?.invoke(false)
        engine.stop()
        engine.destroyEngine()
    }

    fun updateCurrentTrack(updated: Track) {
        _playlist.update { list ->
            list.map { if (it.uniqueKey == updated.uniqueKey) updated else it }
        }
        _state.update { st ->
            if (st.currentTrack?.uniqueKey == updated.uniqueKey) st.copy(currentTrack = updated) else st
        }
    }

    fun setCrossfadeMs(ms: Int) {
        crossfadeMs = ms.coerceIn(0, 10_000)
        val cfg = _outputConfig.value
        engine.setFadingConfig(cfg.fadeOnPauseMs, cfg.fadeOnSeekMs, crossfadeMs)
    }

    fun loadPlaylist(playlistId: Long?, tracks: List<Track>, startIndex: Int = -1) {
        activePlaylistId = playlistId
        _playlist.value = tracks
        history.clear()
        rebuildShuffleOrder(anchorIndex = startIndex)
        if (startIndex in tracks.indices) {
            playTrackAt(startIndex)
        } else if (tracks.isEmpty()) {
            stop()
        } else {
            preloadNext()
        }
    }

    fun setFollowCursor(enabled: Boolean) {
        _followCursor.value = enabled
    }

    fun selectCursor(index: Int) {
        if (index in _playlist.value.indices) {
            cursorIndex = index
            if (_followCursor.value && _state.value.status == PlaybackStatus.STOPPED) {
                _state.update { it.copy(playlistIndex = index, currentTrack = _playlist.value[index]) }
            }
        }
    }

    fun playTrackAt(index: Int, autoPlay: Boolean = true): Boolean {
        val tracks = _playlist.value
        if (index !in tracks.indices) return false
        val previousIndex = _state.value.playlistIndex
        if (previousIndex in tracks.indices && previousIndex != index) {
            history.addLast(previousIndex)
            if (history.size > MAX_HISTORY) history.removeFirst()
        }
        val track = tracks[index]
        cursorIndex = index
        return openAndStart(track, index, autoPlay)
    }

    fun playTrack(track: Track, autoPlay: Boolean = true): Boolean {
        val idx = _playlist.value.indexOfFirst { it.uniqueKey == track.uniqueKey }
        if (idx >= 0) return playTrackAt(idx, autoPlay)
        _playlist.value = listOf(track)
        activePlaylistId = null
        rebuildShuffleOrder(0)
        return openAndStart(track, 0, autoPlay)
    }

    private fun openAndStart(track: Track, index: Int, autoPlay: Boolean): Boolean {
        val resolvedTrack = runCatching { trackPathResolver?.invoke(track) ?: track }.getOrDefault(track)
        applyReplayGainFor(resolvedTrack)
        val opened = engine.openTrack(resolvedTrack)
        statsRecordedForKey = null
        val duration = engine.getDurationMs().takeIf { it > 0L } ?: track.durationMs
        if (!opened) {
            stopAnalysisLoop()
            stopAudioTrackPump()
            _state.update {
                it.copy(
                    status = PlaybackStatus.ERROR,
                    currentTrack = track,
                    playlistId = activePlaylistId,
                    playlistIndex = index,
                    positionMs = 0L,
                    durationMs = duration,
                    errorMessage = "Unable to open audio file: ${track.fileNameWithExt.ifBlank { track.title }}",
                )
            }
            return false
        }
        _state.update {
            it.copy(
                status = if (autoPlay) PlaybackStatus.PLAYING else PlaybackStatus.PAUSED,
                currentTrack = track,
                playlistId = activePlaylistId,
                playlistIndex = index,
                positionMs = 0L,
                durationMs = duration,
                errorMessage = null,
            )
        }
        if (shuffleOrder.isNotEmpty()) {
            shufflePointer = shuffleOrder.indexOf(index).takeIf { it >= 0 } ?: 0
        }
        if (autoPlay) {
            val focusOk = onAudioFocusRequest?.invoke(true) ?: true
            if (focusOk) {
                engine.play()
                startAudioTrackPumpIfNeeded()
                startAnalysisLoop()
                recordPlayIfNeeded(track)
            } else {
                _state.update { it.copy(status = PlaybackStatus.PAUSED) }
            }
        }
        preloadNext()
        return true
    }

    fun play() {
        val current = _state.value.currentTrack
        if (current == null) {
            val targetIdx = if (_followCursor.value && cursorIndex in _playlist.value.indices) {
                cursorIndex
            } else 0
            if (_playlist.value.isNotEmpty()) {
                playTrackAt(targetIdx, autoPlay = true)
            }
            return
        }
        val focusOk = onAudioFocusRequest?.invoke(true) ?: true
        if (!focusOk) return
        engine.play()
        _state.update { it.copy(status = PlaybackStatus.PLAYING, errorMessage = null) }
        startAudioTrackPumpIfNeeded()
        startAnalysisLoop()
    }

    fun pause() {
        engine.pause()
        stopAudioTrackPump()
        _state.update {
            if (it.status == PlaybackStatus.PLAYING) it.copy(status = PlaybackStatus.PAUSED) else it
        }
        stopAnalysisLoop()
    }

    fun togglePlayPause() {
        if (_state.value.status == PlaybackStatus.PLAYING) pause() else play()
    }

    fun stop() {
        engine.stop()
        stopAudioTrackPump()
        stopAnalysisLoop()
        onAudioFocusRequest?.invoke(false)
        _state.update {
            it.copy(
                status = PlaybackStatus.STOPPED,
                positionMs = 0L,
                stopAfterCurrent = false,
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        engine.seekMs(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped, isMuted = clamped == 0f) }
        engine.setVolume(clamped)
    }

    fun toggleMute() {
        val nowMuted = !_state.value.isMuted
        _state.update { it.copy(isMuted = nowMuted) }
        engine.setVolume(if (nowMuted) 0f else _state.value.volume)
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        _state.update { it.copy(playbackMode = mode) }
        rebuildShuffleOrder(_state.value.playlistIndex)
        preloadNext()
    }

    fun cyclePlaybackMode(): PlaybackMode {
        val modes = PlaybackMode.entries
        val next = modes[(modes.indexOf(_state.value.playbackMode) + 1) % modes.size]
        setPlaybackMode(next)
        return next
    }

    fun setStopAfterCurrent(enabled: Boolean) {
        _state.update { it.copy(stopAfterCurrent = enabled) }
        preloadNext()
    }

    fun setOutputConfig(config: OutputConfig) {
        val backendChanged = _outputConfig.value.backend != config.backend
        _outputConfig.value = config
        _state.update { it.copy(activeOutputBackend = config.backend) }
        engine.setOutputConfig(config)
        engine.setFadingConfig(config.fadeOnPauseMs, config.fadeOnSeekMs, crossfadeMs)
        _state.value.currentTrack?.let(::applyReplayGainFor)
        if (backendChanged && _state.value.status == PlaybackStatus.PLAYING) {
            if (config.backend == OutputBackend.AUDIO_TRACK) startAudioTrackPumpIfNeeded()
            else stopAudioTrackPump()
        }
    }

    fun setOutputBackend(backend: OutputBackend) {
        setOutputConfig(_outputConfig.value.copy(backend = backend))
    }

    fun setDspChain(chain: DspChainConfig): Boolean {
        _dspChain.value = chain
        return engine.setDspChainJson(json.encodeToString(chain))
    }

    fun setEqualiser(config: EqualiserConfig): Boolean {
        _equaliser.value = config
        return engine.setEqualiserJson(json.encodeToString(config))
    }

    fun pullAudioTrackPcm(outPcm: FloatArray, frames: Int): Int =
        engine.pullAudioTrackPcm(outPcm, frames)

    // --- Queue management ---

    fun enqueue(track: Track, playlistId: Long? = null, playlistItemIndex: Int = -1): QueueItem {
        val item = QueueItem(
            queueId = nextQueueId++,
            track = track,
            playlistId = playlistId,
            playlistItemIndex = playlistItemIndex,
            addedAtMs = System.currentTimeMillis(),
        )
        _queue.update { it + item }
        preloadNext()
        return item
    }

    fun enqueueNext(track: Track, playlistId: Long? = null, playlistItemIndex: Int = -1): QueueItem {
        val item = QueueItem(
            queueId = nextQueueId++,
            track = track,
            playlistId = playlistId,
            playlistItemIndex = playlistItemIndex,
            addedAtMs = System.currentTimeMillis(),
        )
        _queue.update { listOf(item) + it }
        preloadNext()
        return item
    }

    fun removeFromQueue(queueId: Long) {
        _queue.update { list -> list.filterNot { it.queueId == queueId } }
        preloadNext()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _queue.update { current ->
            if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) {
                return@update current
            }
            val mutable = current.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            mutable
        }
        preloadNext()
    }

    fun clearQueue() {
        _queue.value = emptyList()
        preloadNext()
    }

    // --- Navigation & Track completion ---

    fun next(): Boolean {
        if (_queue.value.isNotEmpty()) {
            val head = _queue.value.first()
            _queue.update { it.drop(1) }
            val idx = if (head.playlistItemIndex in _playlist.value.indices) {
                head.playlistItemIndex
            } else {
                _playlist.value.indexOfFirst { it.uniqueKey == head.track.uniqueKey }
            }
            return openAndStart(head.track, idx, autoPlay = true)
        }
        val nextIdx = computeNextIndex(fromCompletion = false) ?: run {
            stop()
            return false
        }
        return playTrackAt(nextIdx, autoPlay = true)
    }

    fun previous(): Boolean {
        if (_state.value.positionMs > PREVIOUS_RESTART_THRESHOLD_MS) {
            seekTo(0L)
            return true
        }
        if (history.isNotEmpty()) {
            val prevIdx = history.removeLast()
            if (prevIdx in _playlist.value.indices) {
                val track = _playlist.value[prevIdx]
                cursorIndex = prevIdx
                return openAndStart(track, prevIdx, autoPlay = true)
            }
        }
        val tracks = _playlist.value
        if (tracks.isEmpty()) return false
        val currentIdx = _state.value.playlistIndex.coerceAtLeast(0)
        val prevIdx = if (currentIdx > 0) currentIdx - 1 else tracks.lastIndex
        return playTrackAt(prevIdx, autoPlay = true)
    }

    fun onTrackCompleted(): Boolean {
        if (_state.value.stopAfterCurrent) {
            stop()
            return false
        }
        if (_queue.value.isNotEmpty()) {
            return next()
        }
        val nextIdx = computeNextIndex(fromCompletion = true) ?: run {
            stop()
            return false
        }
        return playTrackAt(nextIdx, autoPlay = true)
    }

    // --- Sleep timer ---

    fun startSleepTimer(durationMs: Long) {
        sleepTimerJob?.cancel()
        if (durationMs <= 0L) {
            _sleepTimerRemainingMs.value = null
            return
        }
        _sleepTimerRemainingMs.value = durationMs
        sleepTimerJob = scope.launch {
            var remaining = durationMs
            while (remaining > 0L && isActive) {
                val step = minOf(1000L, remaining)
                delay(step)
                remaining -= step
                _sleepTimerRemainingMs.value = remaining
            }
            if (isActive && remaining <= 0L) {
                _sleepTimerRemainingMs.value = null
                pause()
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerRemainingMs.value = null
    }

    // --- Internal helpers ---

    internal fun computeNextIndex(fromCompletion: Boolean): Int? {
        val tracks = _playlist.value
        if (tracks.isEmpty()) return null
        val current = _state.value.playlistIndex
        return when (_state.value.playbackMode) {
            PlaybackMode.REPEAT_TRACK -> {
                if (fromCompletion && current in tracks.indices) current
                else if (current + 1 in tracks.indices) current + 1 else 0
            }
            PlaybackMode.DEFAULT -> {
                val next = current + 1
                if (next in tracks.indices) next else null
            }
            PlaybackMode.REPEAT_PLAYLIST -> {
                val next = current + 1
                if (next in tracks.indices) next else 0
            }
            PlaybackMode.REPEAT_ALBUM -> {
                if (current !in tracks.indices) return 0
                val album = tracks[current].album
                val albumIndices = tracks.indices.filter { tracks[it].album == album }
                if (albumIndices.isEmpty()) return null
                val pos = albumIndices.indexOf(current)
                albumIndices[(pos + 1) % albumIndices.size]
            }
            PlaybackMode.SHUFFLE_TRACKS, PlaybackMode.SHUFFLE_ALBUMS -> {
                if (shuffleOrder.size != tracks.size) rebuildShuffleOrder(current)
                if (shuffleOrder.isEmpty()) return null
                val nextPtr = shufflePointer + 1
                if (nextPtr in shuffleOrder.indices) {
                    shufflePointer = nextPtr
                    shuffleOrder[nextPtr]
                } else {
                    rebuildShuffleOrder(current)
                    shufflePointer = if (shuffleOrder.size > 1) 1 else 0
                    shuffleOrder.getOrNull(shufflePointer)
                }
            }
            PlaybackMode.RANDOM -> {
                if (tracks.size == 1) 0
                else {
                    var candidate = random.nextInt(tracks.size)
                    if (candidate == current) candidate = (candidate + 1) % tracks.size
                    candidate
                }
            }
        }
    }

    private fun rebuildShuffleOrder(anchorIndex: Int) {
        val tracks = _playlist.value
        if (tracks.isEmpty()) {
            shuffleOrder = emptyList()
            shufflePointer = -1
            return
        }
        val mode = _state.value.playbackMode
        shuffleOrder = when (mode) {
            PlaybackMode.SHUFFLE_ALBUMS -> {
                val grouped = tracks.indices.groupBy {
                    val t = tracks[it]
                    "${t.effectiveAlbumArtist}\u0000${t.album}"
                }
                val keys = grouped.keys.toMutableList()
                keys.shuffle(random)
                keys.flatMap { key ->
                    grouped[key].orEmpty().sortedBy {
                        val t = tracks[it]
                        (t.discNumber.toIntOrNull() ?: 0) * 1000 + (t.trackNumber.toIntOrNull() ?: 0)
                    }
                }
            }
            else -> {
                val order = tracks.indices.toMutableList()
                order.shuffle(random)
                if (anchorIndex in order.indices) {
                    order.remove(anchorIndex)
                    order.add(0, anchorIndex)
                }
                order
            }
        }
        shufflePointer = if (anchorIndex in tracks.indices) {
            shuffleOrder.indexOf(anchorIndex).coerceAtLeast(0)
        } else -1
    }

    private fun preloadNext() {
        if (!_outputConfig.value.gaplessEnabled || _state.value.stopAfterCurrent) return
        val rawNext = _queue.value.firstOrNull()?.track
            ?: peekNextTrack()
            ?: return
        val resolvedNext = runCatching { trackPathResolver?.invoke(rawNext) ?: rawNext }.getOrDefault(rawNext)
        engine.preloadNextTrack(resolvedNext)
    }

    private fun peekNextTrack(): Track? {
        val savedPtr = shufflePointer
        val nextIdx = computeNextIndex(fromCompletion = true)
        shufflePointer = savedPtr
        return nextIdx?.let { _playlist.value.getOrNull(it) }
    }

    private fun applyReplayGainFor(track: Track) {
        val cfg = _outputConfig.value
        val (gainDb, peak) = when (cfg.replayGainMode) {
            ReplayGainMode.OFF -> 0f to 1f
            ReplayGainMode.TRACK -> {
                val g = track.replayGainTrackGain
                val p = track.replayGainTrackPeak ?: 1f
                if (g != null) (g + cfg.replayGainPreampDb) to p else cfg.replayGainNoInfoPreampDb to 1f
            }
            ReplayGainMode.ALBUM -> {
                val g = track.replayGainAlbumGain ?: track.replayGainTrackGain
                val p = track.replayGainAlbumPeak ?: track.replayGainTrackPeak ?: 1f
                if (g != null) (g + cfg.replayGainPreampDb) to p else cfg.replayGainNoInfoPreampDb to 1f
            }
            ReplayGainMode.TRACK_PEAK_ONLY -> 0f to (track.replayGainTrackPeak ?: 1f)
            ReplayGainMode.ALBUM_PEAK_ONLY -> 0f to (track.replayGainAlbumPeak ?: track.replayGainTrackPeak ?: 1f)
        }
        engine.setReplayGain(gainDb, peak, cfg.replayGainPreventClipping)
    }

    private fun recordPlayIfNeeded(track: Track) {
        if (statsRecordedForKey == track.uniqueKey) return
        statsRecordedForKey = track.uniqueKey
        val repo = trackRepository ?: return
        scope.launch {
            runCatching { repo.recordPlay(track) }
        }
    }

    private fun startAudioTrackPumpIfNeeded() {
        if (_outputConfig.value.backend != OutputBackend.AUDIO_TRACK || !startPolling) {
            stopAudioTrackPump()
            return
        }
        if (audioTrackJob?.isActive == true) return
        audioTrackJob = scope.launch(Dispatchers.IO) {
            val sr = _outputConfig.value.sampleRateHz.takeIf { it > 0 }
                ?: _state.value.currentTrack?.sampleRate?.takeIf { it > 0 }
                ?: 48_000
            val channels = 2
            val minBuf = AudioTrack.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_FLOAT,
            ).coerceAtLeast(4096 * 4 * channels)
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val framesPerPull = 1024
            val pcm = FloatArray(framesPerPull * channels)
            try {
                track.play()
                while (isActive &&
                    _state.value.status == PlaybackStatus.PLAYING &&
                    _outputConfig.value.backend == OutputBackend.AUDIO_TRACK
                ) {
                    val got = engine.pullAudioTrackPcm(pcm, framesPerPull)
                    if (got > 0) {
                        track.write(pcm, 0, got * channels, AudioTrack.WRITE_BLOCKING)
                    } else {
                        delay(5L)
                    }
                }
            } finally {
                runCatching { track.pause() }
                runCatching { track.flush() }
                runCatching { track.release() }
            }
        }
    }

    private fun stopAudioTrackPump() {
        audioTrackJob?.cancel()
        audioTrackJob = null
    }

    internal fun pollAnalysisOnceForTest(sawPlayingAlready: Boolean): Boolean {
        val nativeState = engine.getPlaybackState()
        val sawPlaying = sawPlayingAlready || nativeState == PlaybackStatus.PLAYING
        if (sawPlaying && nativeState == PlaybackStatus.STOPPED) {
            onTrackCompleted()
            return false
        }
        val pos = engine.getPositionMs()
        val dur = engine.getDurationMs()
        if (pos > 0L || dur > 0L) {
            _state.update {
                it.copy(
                    positionMs = pos,
                    durationMs = if (dur > 0L) dur else it.durationMs,
                )
            }
        }
        _analysisFrame.value = engine.getAudioAnalysis()
        return sawPlaying
    }

    private fun startAnalysisLoop() {
        if (!startPolling) return
        if (analysisJob?.isActive == true) return
        analysisJob = scope.launch {
            var sawNativePlaying = false
            while (isActive && _state.value.status == PlaybackStatus.PLAYING) {
                sawNativePlaying = pollAnalysisOnceForTest(sawNativePlaying)
                if (_state.value.status != PlaybackStatus.PLAYING) break
                delay(ANALYSIS_FRAME_INTERVAL_MS)
            }
        }
    }

    private fun stopAnalysisLoop() {
        analysisJob?.cancel()
        analysisJob = null
    }

    companion object {
        private const val ANALYSIS_FRAME_INTERVAL_MS = 16L // ~60fps
        private const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L
        private const val MAX_HISTORY = 256

        fun defaultDspChainConfig(): DspChainConfig = DspChainConfig(
            id = "default",
            name = "Default",
            enabled = true,
            nodes = listOf(
                DspNodeConfig("eq", "equaliser", "Equaliser", enabled = false),
                DspNodeConfig("soxr", "sox_resampler", "SoX Resampler", enabled = false),
                DspNodeConfig("soundtouch", "soundtouch", "SoundTouch (Tempo / Pitch)", enabled = false),
                DspNodeConfig("skipsilence", "skipsilence", "Skip Silence", enabled = false),
                DspNodeConfig("downmix_mono", "downmix_mono", "Downmix to Mono", enabled = false),
                DspNodeConfig("limiter", "limiter", "Peak Limiter", enabled = true),
            ),
        )
    }
}

package org.foonix.player

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.foonix.core.database.EncoderProfileRepository
import org.foonix.core.database.FoonixDatabase
import org.foonix.core.database.PlaylistRepository
import org.foonix.core.database.PreferenceRepository
import org.foonix.core.database.TrackRepository
import org.foonix.core.database.toDomain
import org.foonix.core.database.toEntity
import org.foonix.core.engine.ConverterController
import org.foonix.core.engine.FoonixNativeBridge
import org.foonix.core.engine.PlaybackController
import org.foonix.core.engine.ReplayGainController
import org.foonix.core.engine.TagLibReaderAdapter
import org.foonix.core.engine.TrackVerifierController
import org.foonix.core.engine.WaveBarController
import org.foonix.core.model.ConversionProgress
import org.foonix.core.model.LibraryDirectory
import org.foonix.core.model.PlaybackStatus
import org.foonix.core.model.ScrobbleEntry
import org.foonix.core.model.Track
import org.foonix.core.plugins.DiscordPresenceService
import org.foonix.core.plugins.DiscoveredExternalPlugin
import org.foonix.core.plugins.ExternalPluginHost
import org.foonix.core.plugins.FileOpsEngine
import org.foonix.core.plugins.LyricsProviderService
import org.foonix.core.plugins.NowPlayingExporter
import org.foonix.core.plugins.PluginManager
import org.foonix.core.plugins.PluginRegistry
import org.foonix.core.plugins.RadioBrowserService
import org.foonix.core.plugins.RunServicesExecutor
import org.foonix.core.plugins.ScrobblerService
import org.foonix.core.scripting.QueryEvaluator
import org.foonix.core.scripting.TitleFormatter
import org.foonix.core.storage.CoverArtRepository
import org.foonix.core.storage.EmbeddedArtExtractor
import org.foonix.core.storage.LibraryScanner
import org.foonix.core.storage.StorageAccessManager
import java.io.File
import java.util.concurrent.TimeUnit

data class ScanProgressState(
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val currentPath: String = "",
    val cueFilesFound: Int = 0,
    val archivesFound: Int = 0,
    val lastError: String? = null,
)

class FoonixAppContainer(val context: Context) {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // Core scripting
    val titleFormatter: TitleFormatter = TitleFormatter()
    val queryEvaluator: QueryEvaluator = QueryEvaluator()

    // Room database & repositories
    val database: FoonixDatabase = FoonixDatabase.create(context)
    val trackRepository: TrackRepository = TrackRepository(database)
    val playlistRepository: PlaylistRepository = PlaylistRepository(database)
    val encoderProfileRepository: EncoderProfileRepository = EncoderProfileRepository(database)
    val preferenceRepository: PreferenceRepository = PreferenceRepository(database)

    // Storage & Metadata
    val storageAccessManager: StorageAccessManager = StorageAccessManager(context)
    val tagLibReader: TagLibReaderAdapter = TagLibReaderAdapter()
    val libraryScanner: LibraryScanner = LibraryScanner(tagReader = tagLibReader)
    val coverArtRepository: CoverArtRepository = CoverArtRepository(
        context = context,
        embeddedExtractor = EmbeddedArtExtractor { path -> tagLibReader.readEmbeddedArt(path) },
        httpClient = httpClient,
    )

    // Native Engine & Controllers
    val playbackController: PlaybackController = PlaybackController(
        trackRepository = trackRepository,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )
    val converterController: ConverterController = ConverterController(
        titleFormatter = titleFormatter,
        scope = appScope,
    )
    val replayGainController: ReplayGainController = ReplayGainController()
    val waveBarController: WaveBarController = WaveBarController(
        waveformCacheDao = database.waveformCacheDao(),
    )
    val trackVerifierController: TrackVerifierController = TrackVerifierController()

    // Plugins (all 41 built-in + companion APKs & sandboxed manifests)
    val pluginRegistry: PluginRegistry = PluginRegistry
    val pluginManager: PluginManager = PluginManager(
        pluginStateDao = database.pluginStateDao(),
        registry = pluginRegistry,
    )
    val externalPluginHost: ExternalPluginHost = ExternalPluginHost(registry = pluginRegistry)

    // Plugin services & tools
    val scrobblerService: ScrobblerService = ScrobblerService(
        queueDao = database.scrobbleQueueDao(),
        httpClient = httpClient,
    )
    val lyricsProviderService: LyricsProviderService = LyricsProviderService(
        cacheDao = database.lyricsCacheDao(),
        httpClient = httpClient,
        embeddedLyricsReader = { track ->
            track.tagValues("LYRICS").firstOrNull()
                ?: track.tagValues("UNSYNCEDLYRICS").firstOrNull()
        },
    )
    val radioBrowserService: RadioBrowserService = RadioBrowserService(
        favoriteDao = database.radioFavoriteDao(),
        httpClient = httpClient,
    )
    val fileOpsEngine: FileOpsEngine = FileOpsEngine(titleFormatter = titleFormatter)
    val nowPlayingExporter: NowPlayingExporter = NowPlayingExporter(titleFormatter = titleFormatter)
    val runServicesExecutor: RunServicesExecutor = RunServicesExecutor(titleFormatter = titleFormatter)
    val discordPresenceService: DiscordPresenceService = DiscordPresenceService(httpClient = httpClient)

    // Shared observable app states
    private val _scanProgress = MutableStateFlow(ScanProgressState())
    val scanProgress: StateFlow<ScanProgressState> = _scanProgress.asStateFlow()

    private val _discoveredCompanionPlugins = MutableStateFlow<List<DiscoveredExternalPlugin>>(emptyList())
    val discoveredCompanionPlugins: StateFlow<List<DiscoveredExternalPlugin>> = _discoveredCompanionPlugins.asStateFlow()

    private val _conversionTrackProgress = MutableStateFlow<List<ConversionProgress>>(emptyList())
    val conversionTrackProgress: StateFlow<List<ConversionProgress>> = _conversionTrackProgress.asStateFlow()

    private val _pendingScrobbles = MutableStateFlow<List<ScrobbleEntry>>(emptyList())
    val pendingScrobbles: StateFlow<List<ScrobbleEntry>> = _pendingScrobbles.asStateFlow()

    private var lastWidgetTrackKey: String? = null
    private var lastWidgetPlaying: Boolean? = null

    val isNativeEngineAvailable: Boolean
        get() = FoonixNativeBridge.isNativeLoaded

    init {
        appScope.launch {
            runCatching { database.ensureSeeded() }
            runCatching { pluginManager.loadPersistedStates() }
            runCatching { refreshExternalPlugins() }
            runCatching { refreshPendingScrobbles() }
        }

        // Mirror conversion progress list for queue screen
        appScope.launch {
            converterController.progress.collect { item ->
                if (item != null) {
                    _conversionTrackProgress.update { list ->
                        val idx = list.indexOfFirst { it.trackKey == item.trackKey && item.trackKey.isNotBlank() }
                        if (idx >= 0) {
                            list.toMutableList().apply { this[idx] = item }
                        } else if (item.trackKey.isNotBlank()) {
                            list + item
                        } else {
                            list
                        }
                    }
                }
            }
        }

        // Keep NowPlayingExporter + AppWidget synchronized with playback state
        appScope.launch {
            playbackController.state.collect { state ->
                nowPlayingExporter.updateState(state)
                val key = state.currentTrack?.uniqueKey
                val isPlaying = state.status == PlaybackStatus.PLAYING
                if (key != lastWidgetTrackKey || isPlaying != lastWidgetPlaying) {
                    lastWidgetTrackKey = key
                    lastWidgetPlaying = isPlaying
                    nowPlayingExporter.sendBroadcast(context, state)
                    FoonixAppWidget.updateAll(context, state, titleFormatter)
                }
            }
        }
    }

    fun refreshExternalPlugins() {
        val sandboxDir = File(context.filesDir, "plugins")
        externalPluginHost.loadSandboxedDirectory(sandboxDir)
        _discoveredCompanionPlugins.value = externalPluginHost.discoverCompanionApks(context)
        pluginManager.refreshFromRegistry()
    }

    suspend fun refreshPendingScrobbles() {
        _pendingScrobbles.value = runCatching {
            database.scrobbleQueueDao().getPending().map { it.toDomain() }
        }.getOrDefault(emptyList())
    }

    suspend fun scanAllLibraryDirectories(
        onProgress: (ScanProgressState) -> Unit = {},
    ): ScanProgressState {
        if (_scanProgress.value.isScanning) return _scanProgress.value
        val startState = ScanProgressState(isScanning = true, currentPath = "Preparing…")
        _scanProgress.value = startState
        onProgress(startState)

        return try {
            val dirs = database.libraryDirDao().getAll().map { it.toDomain() }.filter { it.isEnabled }
            val existingByKey = trackRepository.getAllTracks().associateBy { it.uniqueKey }
            var totalAdded = 0
            var totalCues = 0
            var totalArchives = 0

            for (dir in dirs) {
                val scanningState = ScanProgressState(
                    isScanning = true,
                    scannedCount = totalAdded,
                    currentPath = dir.name.ifBlank { dir.path },
                    cueFilesFound = totalCues,
                    archivesFound = totalArchives,
                )
                _scanProgress.value = scanningState
                onProgress(scanningState)

                val tracks: List<Track>
                if (dir.isSaf && !dir.treeUri.isNullOrBlank()) {
                    val docTree = storageAccessManager.documentTreeFromUri(Uri.parse(dir.treeUri))
                    tracks = if (docTree != null) {
                        libraryScanner.scanDocumentTree(docTree, libraryId = dir.id)
                    } else emptyList()
                } else {
                    val result = libraryScanner.scanDirectory(dir, existingByKey)
                    tracks = result.addedOrUpdated
                    totalCues += result.cueFilesFound
                    totalArchives += result.archivesFound
                }

                if (tracks.isNotEmpty()) {
                    trackRepository.upsertTracks(tracks)
                    totalAdded += tracks.size
                }
                database.libraryDirDao().upsert(
                    dir.copy(
                        lastScannedMs = System.currentTimeMillis(),
                        trackCount = tracks.size,
                    ).toEntity(),
                )
            }

            val done = ScanProgressState(
                isScanning = false,
                scannedCount = totalAdded,
                currentPath = "",
                cueFilesFound = totalCues,
                archivesFound = totalArchives,
            )
            _scanProgress.value = done
            onProgress(done)
            done
        } catch (t: Throwable) {
            val err = ScanProgressState(isScanning = false, lastError = t.message ?: "Scan failed")
            _scanProgress.value = err
            onProgress(err)
            err
        }
    }

    suspend fun addLibraryDirectory(directory: LibraryDirectory): Long {
        return trackRepository.saveLibraryDir(directory)
    }

    fun release() {
        nowPlayingExporter.stopHttpServer()
        playbackController.release()
        database.close()
    }
}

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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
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
    val totalLibraryTracks: Int = 0,
    val currentPath: String = "",
    val statusText: String = "",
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
    val libraryScanner: LibraryScanner = LibraryScanner(
        tagReader = tagLibReader,
        archiveEntryLister = { archivePath -> listArchiveEntryNames(archivePath) },
    )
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

    fun listArchiveEntryNames(archivePath: String): List<String> {
        val raw = FoonixNativeBridge.listArchiveEntries(archivePath)
        if (raw.isBlank() || raw == "[]") return emptyList()
        return runCatching {
            Json.parseToJsonElement(raw).jsonArray.mapNotNull { el ->
                runCatching { el.jsonPrimitive.content }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    suspend fun scanAllLibraryDirectories(
        onProgress: (ScanProgressState) -> Unit = {},
    ): ScanProgressState {
        if (_scanProgress.value.isScanning) return _scanProgress.value

        val dirs = database.libraryDirDao().getAll().map { it.toDomain() }.filter { it.isEnabled }
        val hasAllFiles = storageAccessManager.hasAllFilesAccess()
        val hasMedia = storageAccessManager.hasMediaAudioPermission()
        if (dirs.isEmpty() && !hasAllFiles && !hasMedia) {
            val err = ScanProgressState(
                isScanning = false,
                totalLibraryTracks = runCatching { database.trackDao().count() }.getOrDefault(0),
                lastError = "Grant storage permission or add a music folder to scan.",
            )
            _scanProgress.value = err
            onProgress(err)
            return err
        }

        val startState = ScanProgressState(
            isScanning = true,
            currentPath = "Preparing…",
            statusText = "Preparing library scan…",
        )
        _scanProgress.value = startState
        onProgress(startState)

        return try {
            val existingByKey = trackRepository.getAllTracks().associateBy { it.uniqueKey }.toMutableMap()
            var totalAdded = 0
            var totalCues = 0
            var totalArchives = 0

            suspend fun upsertChunked(tracks: List<Track>) {
                tracks.chunked(200).forEach { chunk ->
                    trackRepository.upsertTracks(chunk)
                    chunk.forEach { existingByKey[it.uniqueKey] = it }
                }
            }

            if (dirs.isEmpty()) {
                // No explicit folders configured — scan MediaStore audio first (works on both
                // READ_MEDIA_AUDIO and MANAGE_EXTERNAL_STORAGE).
                if (hasMedia || hasAllFiles) {
                    val msProgress = ScanProgressState(
                        isScanning = true,
                        scannedCount = totalAdded,
                        currentPath = "Device MediaStore",
                        statusText = "Scanning MediaStore audio…",
                    )
                    _scanProgress.value = msProgress
                    onProgress(msProgress)

                    val msResult = libraryScanner.scanMediaStore(
                        context = context,
                        filterDirPath = null,
                        existingByKey = existingByKey,
                        libraryId = 0L,
                        onFileScanned = { count, name ->
                            val p = ScanProgressState(
                                isScanning = true,
                                scannedCount = totalAdded + count,
                                currentPath = name,
                                statusText = "Scanning MediaStore…",
                            )
                            _scanProgress.value = p
                            onProgress(p)
                        },
                    )
                    if (msResult.addedOrUpdated.isNotEmpty()) {
                        upsertChunked(msResult.addedOrUpdated)
                        totalAdded += msResult.addedOrUpdated.size
                    }
                }

                // With All Files Access, also scan standard folders to pick up CUE sheets,
                // tracker/game music, and audio inside archives missed by MediaStore.
                if (hasAllFiles) {
                    val standardRoots = listOf(
                        "/storage/emulated/0/Music",
                        "/storage/emulated/0/Download",
                        "/storage/emulated/0/Audiobooks",
                    ).map(::File).filter { it.exists() && it.isDirectory && it.listFiles() != null }

                    for (stdDir in standardRoots) {
                        val pseudoDir = LibraryDirectory(
                            id = 0L,
                            name = stdDir.name,
                            path = stdDir.absolutePath,
                        )
                        val result = libraryScanner.scanDirectory(
                            directory = pseudoDir,
                            existingByKey = existingByKey,
                            onFileScanned = { count, name ->
                                val p = ScanProgressState(
                                    isScanning = true,
                                    scannedCount = totalAdded + count,
                                    currentPath = name,
                                    statusText = "Scanning ${stdDir.name}…",
                                    cueFilesFound = totalCues,
                                    archivesFound = totalArchives,
                                )
                                _scanProgress.value = p
                                onProgress(p)
                            },
                        )
                        totalCues += result.cueFilesFound
                        totalArchives += result.archivesFound
                        if (result.addedOrUpdated.isNotEmpty()) {
                            upsertChunked(result.addedOrUpdated)
                            totalAdded += result.addedOrUpdated.size
                        }
                    }
                }
            } else {
                for (dir in dirs) {
                    val dirLabel = dir.name.ifBlank { dir.path }
                    val scanningState = ScanProgressState(
                        isScanning = true,
                        scannedCount = totalAdded,
                        currentPath = dirLabel,
                        statusText = "Scanning $dirLabel…",
                        cueFilesFound = totalCues,
                        archivesFound = totalArchives,
                    )
                    _scanProgress.value = scanningState
                    onProgress(scanningState)

                    val posixFile = if (!dir.path.startsWith("content://")) File(dir.path) else null
                    val posixEntries = runCatching {
                        if (posixFile != null && posixFile.exists() && posixFile.isDirectory) {
                            posixFile.listFiles()
                        } else null
                    }.getOrNull()
                    val canUsePosix = posixEntries != null && (hasAllFiles || posixEntries.isNotEmpty())

                    val tracks: List<Track>
                    if (canUsePosix) {
                        // Path A: Direct native POSIX scan (fastest, supports CUE & archives)
                        val result = libraryScanner.scanDirectory(
                            directory = dir,
                            existingByKey = existingByKey,
                            onFileScanned = { count, name ->
                                val p = ScanProgressState(
                                    isScanning = true,
                                    scannedCount = totalAdded + count,
                                    currentPath = name,
                                    statusText = "Scanning $dirLabel…",
                                    cueFilesFound = totalCues,
                                    archivesFound = totalArchives,
                                )
                                _scanProgress.value = p
                                onProgress(p)
                            },
                        )
                        tracks = result.addedOrUpdated
                        totalCues += result.cueFilesFound
                        totalArchives += result.archivesFound
                        result.removedPaths.forEach { removedPath ->
                            val cleanPath = removedPath.substringBefore('#')
                            database.trackDao().deleteByPath(cleanPath)
                            existingByKey.remove(removedPath)
                        }
                    } else if (!dir.treeUri.isNullOrBlank()) {
                        // Path B: SAF DocumentFile fallback (SD cards & scoped storage)
                        val docTree = runCatching {
                            storageAccessManager.documentTreeFromUri(Uri.parse(dir.treeUri))
                        }.getOrNull()
                        tracks = if (docTree != null) {
                            libraryScanner.scanDocumentTree(
                                context = context,
                                root = docTree,
                                libraryId = dir.id,
                                existingByKey = existingByKey,
                                onFileScanned = { count, name ->
                                    val p = ScanProgressState(
                                        isScanning = true,
                                        scannedCount = totalAdded + count,
                                        currentPath = name,
                                        statusText = "Scanning $dirLabel (SAF)…",
                                    )
                                    _scanProgress.value = p
                                    onProgress(p)
                                },
                            )
                        } else {
                            emptyList()
                        }
                    } else if (hasMedia) {
                        // Path C: MediaStore fallback scoped to this directory path
                        val msResult = libraryScanner.scanMediaStore(
                            context = context,
                            filterDirPath = dir.path,
                            existingByKey = existingByKey,
                            libraryId = dir.id,
                            onFileScanned = { count, name ->
                                val p = ScanProgressState(
                                    isScanning = true,
                                    scannedCount = totalAdded + count,
                                    currentPath = name,
                                    statusText = "Scanning $dirLabel (MediaStore)…",
                                )
                                _scanProgress.value = p
                                onProgress(p)
                            },
                        )
                        tracks = msResult.addedOrUpdated
                    } else {
                        tracks = emptyList()
                    }

                    if (tracks.isNotEmpty()) {
                        upsertChunked(tracks)
                        totalAdded += tracks.size
                    }
                    val actualCount = database.trackDao().getByLibraryId(dir.id).size
                    database.libraryDirDao().upsert(
                        dir.copy(
                            lastScannedMs = System.currentTimeMillis(),
                            trackCount = actualCount,
                        ).toEntity(),
                    )
                }
            }

            val totalLibrary = database.trackDao().count()
            val done = ScanProgressState(
                isScanning = false,
                scannedCount = totalAdded,
                totalLibraryTracks = totalLibrary,
                currentPath = "",
                statusText = "Found $totalLibrary tracks",
                cueFilesFound = totalCues,
                archivesFound = totalArchives,
            )
            _scanProgress.value = done
            onProgress(done)
            done
        } catch (t: Throwable) {
            val err = ScanProgressState(
                isScanning = false,
                totalLibraryTracks = runCatching { database.trackDao().count() }.getOrDefault(0),
                lastError = t.message ?: "Scan failed",
            )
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

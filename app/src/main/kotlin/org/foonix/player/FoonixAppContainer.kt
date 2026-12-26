package org.foonix.player

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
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
import org.foonix.core.model.DspChainConfig
import org.foonix.core.model.EqualiserConfig
import org.foonix.core.model.LibraryDirectory
import org.foonix.core.model.OutputConfig
import org.foonix.core.model.PlaybackStatus
import org.foonix.core.model.ScrobbleEntry
import org.foonix.core.model.ScrobbleServiceType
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
import org.foonix.core.plugins.ScrobblerAccountConfig
import org.foonix.core.plugins.ScrobblerService
import org.foonix.core.scripting.QueryEvaluator
import org.foonix.core.scripting.TitleFormatter
import org.foonix.core.storage.CoverArtRepository
import org.foonix.core.storage.EmbeddedArtExtractor
import org.foonix.core.storage.LibraryScanner
import org.foonix.core.storage.LibraryWatcher
import org.foonix.core.storage.StorageAccessManager
import org.foonix.feature.player.ArtworkSet
import org.foonix.feature.tools.DiscordPresenceConfig
import org.foonix.feature.tools.NowPlayingExportConfig
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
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
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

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

    // Native Engine & Controllers (with transparent content:// staging for SAF URIs)
    val playbackController: PlaybackController = PlaybackController(
        trackRepository = trackRepository,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        trackPathResolver = { track ->
            if (track.path.startsWith("content://")) {
                val staged = stageContentUriToFile(track.path, track.codec.lowercase())
                if (staged != null) track.copy(path = staged) else track
            } else track
        },
        onAudioFocusRequest = { gain -> audioFocusHandler?.invoke(gain) ?: true },
    )
    val converterController: ConverterController = ConverterController(
        titleFormatter = titleFormatter,
        scope = appScope,
        dspChainResolver = { id ->
            val current = playbackController.dspChain.value
            val chosen = if (id == null || id == current.id) current
            else _savedDspChains.value.firstOrNull { it.id == id } ?: current
            json.encodeToString(chosen)
        },
        sourcePathResolver = { track ->
            if (track.path.startsWith("content://")) {
                stageContentUriToFile(track.path, track.codec.lowercase()) ?: track.path
            } else track.path
        },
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

    private val _savedDspChains = MutableStateFlow<List<DspChainConfig>>(listOf(PlaybackController.defaultDspChainConfig()))
    val savedDspChains: StateFlow<List<DspChainConfig>> = _savedDspChains.asStateFlow()

    @Volatile
    var audioFocusHandler: ((Boolean) -> Boolean)? = null

    @Volatile
    var activeScrobbleConfigs: Map<ScrobbleServiceType, ScrobblerAccountConfig> = emptyMap()

    @Volatile
    var activeNowPlayingExportConfig: NowPlayingExportConfig = NowPlayingExportConfig()

    @Volatile
    var activeDiscordConfig: DiscordPresenceConfig = DiscordPresenceConfig()

    private var lastWidgetTrackKey: String? = null
    private var lastWidgetPlaying: Boolean? = null
    private var scrobbleStartedForKey: String? = null
    private var scrobbledKey: String? = null
    private var trackPlayStartedMs: Long = 0L
    private var watcherJob: Job? = null

    val isNativeEngineAvailable: Boolean
        get() = FoonixNativeBridge.isNativeLoaded

    init {
        appScope.launch {
            runCatching { database.ensureSeeded() }
            runCatching { restorePersistedSettings() }
            runCatching { pluginManager.loadPersistedStates() }
            runCatching { refreshExternalPlugins() }
            runCatching { refreshPendingScrobbles() }
            runCatching { refreshSavedDspChains() }
            runCatching { restartLibraryWatcher() }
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

        // Synchronize NowPlayingExporter, AppWidget, Scrobbler & Discord with playback state
        appScope.launch {
            playbackController.state.collect { state ->
                nowPlayingExporter.updateState(state)
                val track = state.currentTrack
                val key = track?.uniqueKey
                val isPlaying = state.status == PlaybackStatus.PLAYING

                if (key != lastWidgetTrackKey || isPlaying != lastWidgetPlaying) {
                    lastWidgetTrackKey = key
                    lastWidgetPlaying = isPlaying
                    nowPlayingExporter.sendBroadcast(context, state)
                    FoonixAppWidget.updateAll(context, state, titleFormatter)

                    val exportCfg = activeNowPlayingExportConfig
                    if (exportCfg.fileExportEnabled && exportCfg.outputFilePath.isNotBlank()) {
                        nowPlayingExporter.exportToFile(state, File(exportCfg.outputFilePath), exportCfg.scriptTemplate)
                    }

                    val discCfg = activeDiscordConfig
                    if (discCfg.enabled && discCfg.relayGatewayUrl.startsWith("http")) {
                        runCatching {
                            discordPresenceService.pushPresence(discCfg.relayGatewayUrl, state, discCfg.authToken)
                        }
                    }

                    if (track != null && isPlaying && key != scrobbleStartedForKey) {
                        scrobbleStartedForKey = key
                        scrobbledKey = null
                        trackPlayStartedMs = System.currentTimeMillis()
                        activeScrobbleConfigs.values.filter { it.enabled }.forEach { cfg ->
                            runCatching { scrobblerService.sendNowPlaying(track, cfg) }
                        }
                    }
                }

                // Trigger scrobble once played >= 50% or >= 4 minutes
                if (track != null && isPlaying && key != scrobbledKey && scrobblerService.shouldScrobble(state.durationMs, state.positionMs)) {
                    scrobbledKey = key
                    val enabled = activeScrobbleConfigs.values.filter { it.enabled }
                    if (enabled.isNotEmpty()) {
                        enabled.forEach { cfg ->
                            val entry = scrobblerService.createEntry(cfg.service, track, trackPlayStartedMs / 1000L)
                            runCatching { scrobblerService.enqueueOrSend(entry, cfg) }
                        }
                        runCatching { refreshPendingScrobbles() }
                    }
                }
            }
        }
    }

    private suspend fun restorePersistedSettings() {
        preferenceRepository.get("output_config_json", "").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<OutputConfig>(raw) }.getOrNull()?.let {
                playbackController.setOutputConfig(it)
            }
        }
        preferenceRepository.get("dsp_chain_json", "").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<DspChainConfig>(raw) }.getOrNull()?.let {
                playbackController.setDspChain(it)
            }
        }
        preferenceRepository.get("equaliser_config_json", "").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<EqualiserConfig>(raw) }.getOrNull()?.let {
                playbackController.setEqualiser(it)
            }
        }
        preferenceRepository.get("follow_cursor", "true").let {
            playbackController.setFollowCursor(it == "true")
        }
        preferenceRepository.get("crossfade_ms", "0").toIntOrNull()?.let {
            playbackController.setCrossfadeMs(it)
        }
        preferenceRepository.get("now_playing_export_json", "").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<NowPlayingExportConfig>(raw) }.getOrNull()?.let {
                activeNowPlayingExportConfig = it
                if (it.httpServerEnabled) nowPlayingExporter.startHttpServer(it.httpPort)
            }
        }
        preferenceRepository.get("discord_config_json", "").takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { json.decodeFromString<DiscordPresenceConfig>(raw) }.getOrNull()?.let {
                activeDiscordConfig = it
            }
        }
    }

    suspend fun refreshSavedDspChains() {
        val dbChains = runCatching {
            database.dspChainDao().observeAll()
        }.getOrNull()
        if (dbChains != null) {
            // Snapshot from current preference list or default
            val defaultChain = PlaybackController.defaultDspChainConfig()
            val list = buildList {
                add(defaultChain)
                val stored = preferenceRepository.get("saved_dsp_chains_json", "")
                if (stored.isNotBlank()) {
                    runCatching { json.decodeFromString<List<DspChainConfig>>(stored) }.getOrNull()?.let { addAll(it) }
                }
            }.distinctBy { it.id }
            _savedDspChains.value = list
        }
    }

    suspend fun saveNamedDspChain(chain: DspChainConfig) {
        database.dspChainDao().upsert(chain.toEntity())
        val updated = (_savedDspChains.value.filterNot { it.id == chain.id } + chain).distinctBy { it.id }
        _savedDspChains.value = updated
        preferenceRepository.set("saved_dsp_chains_json", json.encodeToString(updated))
    }

    fun persistOutputConfig(cfg: OutputConfig) {
        playbackController.setOutputConfig(cfg)
        appScope.launch { preferenceRepository.set("output_config_json", json.encodeToString(cfg)) }
    }

    fun persistDspChain(chain: DspChainConfig) {
        playbackController.setDspChain(chain)
        appScope.launch { preferenceRepository.set("dsp_chain_json", json.encodeToString(chain)) }
    }

    fun persistEqualiser(eq: EqualiserConfig) {
        playbackController.setEqualiser(eq)
        appScope.launch { preferenceRepository.set("equaliser_config_json", json.encodeToString(eq)) }
    }

    fun stageContentUriToFile(uriStr: String, extHint: String = "audio"): String? {
        return runCatching {
            val cacheDir = File(context.cacheDir, "stream_cache").apply { mkdirs() }
            val ext = extHint.trimStart('.').lowercase().takeIf { it.isNotBlank() && it.length <= 5 } ?: "audio"
            val hash = MessageDigest.getInstance("SHA-256").digest(uriStr.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)
            val target = File(cacheDir, "$hash.$ext")
            if (target.exists() && target.length() > 0L) {
                target.setLastModified(System.currentTimeMillis())
                return target.absolutePath
            }
            // Trim LRU cache to 200 MB before staging
            val maxBytes = 200L * 1024L * 1024L
            var total = cacheDir.listFiles()?.sumOf { it.length() } ?: 0L
            if (total > maxBytes) {
                cacheDir.listFiles()?.sortedBy { it.lastModified() }?.forEach { f ->
                    if (total <= maxBytes / 2) return@forEach
                    total -= f.length()
                    f.delete()
                }
            }
            context.contentResolver.openInputStream(Uri.parse(uriStr))?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (target.length() > 0L) target.absolutePath else null
        }.getOrNull()
    }

    suspend fun loadArtworkSet(track: Track): ArtworkSet = withContext(Dispatchers.IO) {
        val frontFile = coverArtRepository.getCoverArtFile(track, allowRemoteLookup = false)
        val typed = coverArtRepository.findTypedFolderCovers(track.directoryPath)
        ArtworkSet(
            frontUri = (frontFile ?: typed["front"])?.let { Uri.fromFile(it).toString() },
            backUri = typed["back"]?.let { Uri.fromFile(it).toString() },
            discUri = typed["disc"]?.let { Uri.fromFile(it).toString() },
            artistUri = typed["artist"]?.let { Uri.fromFile(it).toString() },
        )
    }

    suspend fun writeTracksTagsToDiskAndDb(tracks: List<Track>): Pair<Int, Int> = withContext(Dispatchers.IO) {
        var diskOk = 0
        var diskFailed = 0
        for (t in tracks) {
            if (!t.path.startsWith("content://") && !t.isArchiveTrack && !t.isCueTrack) {
                val payload = json.encodeToString(
                    mapOf(
                        "title" to t.title,
                        "artist" to t.artistDisplay,
                        "albumArtist" to t.albumArtist,
                        "album" to t.album,
                        "genre" to t.genreDisplay,
                        "date" to t.date,
                        "trackNumber" to t.trackNumber,
                        "trackTotal" to t.trackTotal,
                        "discNumber" to t.discNumber,
                        "composer" to t.composer,
                        "comment" to t.comment,
                    ),
                )
                if (tagLibReader.writeTags(t.path, payload)) diskOk++ else diskFailed++
            }
            playbackController.updateCurrentTrack(t)
        }
        trackRepository.upsertTracks(tracks)
        diskOk to diskFailed
    }

    suspend fun lookupMusicBrainzTags(track: Track): Track? = withContext(Dispatchers.IO) {
        runCatching {
            val q = buildString {
                if (track.title.isNotBlank()) append("recording:\"${track.title}\"")
                if (track.primaryArtist.isNotBlank()) {
                    if (isNotEmpty()) append(" AND ")
                    append("artist:\"${track.primaryArtist}\"")
                }
            }.ifBlank { return@runCatching null }
            val url = "https://musicbrainz.org/ws/2/recording/?query=${URLEncoder.encode(q, "UTF-8")}&limit=1&fmt=json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Foonix/0.16.2 (https://github.com/austin12363/Foonix)")
                .build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                resp.body?.string().orEmpty()
            }
            val root = json.parseToJsonElement(body).jsonObject
            val rec = root["recordings"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@runCatching null
            val mbTitle = rec["title"]?.jsonPrimitive?.content.orEmpty()
            val mbArtist = rec["artist-credit"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("name")?.jsonPrimitive?.content.orEmpty()
            val rel = rec["releases"]?.jsonArray?.firstOrNull()?.jsonObject
            val mbAlbum = rel?.get("title")?.jsonPrimitive?.content.orEmpty()
            val mbDate = rel?.get("date")?.jsonPrimitive?.content.orEmpty()
            track.copy(
                title = mbTitle.ifBlank { track.title },
                artists = if (mbArtist.isNotBlank()) listOf(mbArtist) else track.artists,
                album = mbAlbum.ifBlank { track.album },
                date = mbDate.ifBlank { track.date },
                year = mbDate.take(4).toIntOrNull() ?: track.year,
            )
        }.getOrNull()
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    suspend fun restartLibraryWatcher() {
        watcherJob?.cancel()
        if (!storageAccessManager.hasAllFilesAccess()) return
        val dirs = database.libraryDirDao().getAll()
            .map { it.toDomain() }
            .filter { it.isEnabled && it.watchEnabled && !it.path.startsWith("content://") }
            .map { File(it.path) }
            .filter { it.exists() && it.isDirectory }
        if (dirs.isEmpty()) return
        watcherJob = appScope.launch {
            runCatching {
                LibraryWatcher(dirs).observeChanges()
                    .debounce(2_000L)
                    .collect { scanAllLibraryDirectories() }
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
        watcherJob?.cancel()
        nowPlayingExporter.stopHttpServer()
        playbackController.release()
        database.close()
    }
}

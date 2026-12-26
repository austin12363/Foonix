package org.foonix.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.foonix.core.database.toDomain
import org.foonix.core.database.toEntity
import org.foonix.core.model.Album
import org.foonix.core.model.Artist
import org.foonix.core.model.ConversionRequest
import org.foonix.core.model.FylLayout
import org.foonix.core.model.FylWidgetNode
import org.foonix.core.model.LibraryDirectory
import org.foonix.core.model.LyricsDocument
import org.foonix.core.model.PlaybackStatus
import org.foonix.core.model.RadioStation
import org.foonix.core.model.ReplayGainResult
import org.foonix.core.model.ScrobbleServiceType
import org.foonix.core.model.ThemeConfig
import org.foonix.core.model.Track
import org.foonix.core.model.TrackVerificationResult
import org.foonix.core.model.WaveBarData
import org.foonix.core.plugins.ScrobblerAccountConfig
import org.foonix.core.storage.CueParser
import org.foonix.core.storage.PlaylistCodec
import org.foonix.feature.library.defaultListDirectoryEntries
import org.foonix.feature.converter.ConversionQueueScreen
import org.foonix.feature.converter.ConverterDefaults
import org.foonix.feature.converter.ConverterSetupScreen
import org.foonix.feature.layout.AlbumArtColorExtractor
import org.foonix.feature.layout.FoonixPresets
import org.foonix.feature.layout.FoonixTheme
import org.foonix.feature.layout.FylCodec
import org.foonix.feature.layout.LayoutEditorScreen
import org.foonix.feature.layout.LayoutMiniPreview
import org.foonix.feature.layout.LayoutRenderer
import org.foonix.feature.library.AlbumGalleryScreen
import org.foonix.feature.library.DirectoryBrowserEntry
import org.foonix.feature.library.DirectoryBrowserScreen
import org.foonix.feature.library.DirectoryEntryKind
import org.foonix.feature.library.FilterPanelsScreen
import org.foonix.feature.library.GlobalSearchScreen
import org.foonix.feature.library.LibraryTreeScreen
import org.foonix.feature.library.QuickSetupWizard
import org.foonix.feature.player.ArtworkPanel
import org.foonix.feature.player.ArtworkSet
import org.foonix.feature.player.LyricsView
import org.foonix.feature.player.MiniPlayerBar
import org.foonix.feature.player.NowPlayingSheet
import org.foonix.feature.player.QuickDspOutputSheet
import org.foonix.feature.player.ScriptDisplayWidget
import org.foonix.feature.player.WaveBarSeekbar
import org.foonix.feature.playlist.AutoPlaylistEditorDialog
import org.foonix.feature.playlist.PlaylistIoSheet
import org.foonix.feature.playlist.PlaylistScreen
import org.foonix.feature.playlist.QueueViewerScreen
import org.foonix.feature.playlist.SelectionInfoDialog
import org.foonix.feature.settings.ExternalPluginInfo
import org.foonix.feature.settings.FooyinPluginEntry
import org.foonix.feature.settings.SettingsPage
import org.foonix.feature.settings.SettingsScreen
import org.foonix.feature.settings.SettingsUiState
import org.foonix.feature.tools.DiscordPresenceConfig
import org.foonix.feature.tools.DiscordPresenceScreen
import org.foonix.feature.tools.FileOpsScreen
import org.foonix.feature.tools.NowPlayingExportConfig
import org.foonix.feature.tools.NowPlayingExportScreen
import org.foonix.feature.tools.QuickTaggerScreen
import org.foonix.feature.tools.RadioBrowserScreen
import org.foonix.feature.tools.ReplayGainScreen
import org.foonix.feature.tools.RunServicesScreen
import org.foonix.feature.tools.ScrobbleAccountConfig
import org.foonix.feature.tools.ScrobblerScreen
import org.foonix.feature.tools.TagEditorScreen
import org.foonix.feature.tools.TrackVerifierScreen
import org.foonix.feature.visualiser.OscilloscopeVisualiser
import org.foonix.feature.visualiser.SpectrogramVisualiser
import org.foonix.feature.visualiser.SpectrumVisualiser
import org.foonix.feature.visualiser.VisualiserHostScreen
import org.foonix.feature.visualiser.VuMeterVisualiser
import java.io.File
import java.util.Locale

private enum class AppRoute(val title: String, val icon: ImageVector) {
    HOME("Home", Icons.Default.Home),
    LIBRARY_TREE("Library Tree", Icons.Default.AccountTree),
    FILTERS("Filter Panels", Icons.Default.FilterList),
    FOLDERS("Folders", Icons.Default.Folder),
    GALLERY("Album Gallery", Icons.Default.Album),
    SEARCH("Search", Icons.Default.Search),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Filled.PlaylistPlay),
    QUEUE("Queue", Icons.AutoMirrored.Filled.QueueMusic),
    VISUALISER("Visualiser", Icons.Default.GraphicEq),
    CONVERTER("Converter", Icons.Default.Transform),
    CONVERSION_QUEUE("Conversion Queue", Icons.Default.Transform),
    TAG_EDITOR("Tag Editor", Icons.Default.Edit),
    QUICK_TAGGER("QuickTagger", Icons.AutoMirrored.Filled.Label),
    FILE_OPS("FileOps", Icons.Default.Folder),
    REPLAY_GAIN("ReplayGain", Icons.Default.Equalizer),
    RADIO("RadioBrowser", Icons.Default.Radio),
    SCROBBLER("Scrobbler", Icons.Default.Public),
    NOW_PLAYING_EXPORT("NowPlaying Export", Icons.Default.Share),
    RUN_SERVICES("RunServices", Icons.AutoMirrored.Filled.OpenInNew),
    DISCORD("Discord Presence", Icons.Default.Build),
    TRACK_VERIFIER("TrackVerifier", Icons.Default.CheckCircle),
    LAYOUT_EDITOR("Layout Editor", Icons.Default.Dashboard),
    SETTINGS("Settings", Icons.Default.Settings),
}

class MainActivity : AppCompatActivity() {

    private val container: FoonixAppContainer
        get() = (application as FoonixApplication).container

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // Permission & SAF state triggers
    private val permissionTick = mutableStateOf(0)
    private var lastHadAllFilesAccess = false
    private var volumeKeyLongPressEnabled = true
    private var volumeKeySkipDelayMs = 450L
    private var volumeKeySkipTriggered = false
    private val keyHandler = Handler(Looper.getMainLooper())
    private var pendingVolumeRunnable: Runnable? = null

    private val activeLayoutState = mutableStateOf(FoonixPresets.Simple)
    private val currentRouteState = mutableStateOf(AppRoute.HOME)
    private val statusMessageState = mutableStateOf<String?>(null)
    private val converterOutputDirState = mutableStateOf("/storage/emulated/0/Music/Converted")
    private var pendingArtworkEmbedTracks: List<Track> = emptyList()

    private val converterOutputDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            container.storageAccessManager.persistTreePermission(uri)
            val resolved = resolveTreePathHint(uri)
            if (!resolved.startsWith("content://")) {
                converterOutputDirState.value = resolved
                statusMessageState.value = "Converter output: $resolved"
            } else {
                statusMessageState.value = "Selected SAF folder; using internal Music/Converted fallback for native encoder"
            }
        }
    }

    private val artworkImagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent(),
    ) { uri ->
        val targets = pendingArtworkEmbedTracks
        pendingArtworkEmbedTracks = emptyList()
        if (uri != null && targets.isNotEmpty()) {
            lifecycleScope.launch(Dispatchers.IO) {
                val bytes = runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                val mime = contentResolver.getType(uri) ?: "image/jpeg"
                if (bytes != null && bytes.isNotEmpty()) {
                    var ok = 0
                    targets.forEach { t ->
                        if (container.tagLibReader.writeEmbeddedArt(t.path, bytes, mime)) ok++
                    }
                    withContext(Dispatchers.Main) {
                        statusMessageState.value = "Embedded artwork into $ok/${targets.size} tracks"
                    }
                }
            }
        }
    }

    private val playlistImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                val text = readUriText(uri) ?: return@launch
                val name = DocumentFile.fromSingleUri(this@MainActivity, uri)?.name ?: "Imported.m3u8"
                val fmt = PlaylistCodec.detectFormat(name)
                val imported = PlaylistCodec.read(text, fmt)
                if (imported.isNotEmpty()) {
                    val plId = container.playlistRepository.createPlaylist(name.substringBeforeLast('.'))
                    val ids = container.trackRepository.upsertTracks(imported)
                    container.playlistRepository.replaceItems(plId, ids)
                    withContext(Dispatchers.Main) {
                        statusMessageState.value = "Imported ${imported.size} tracks into '${name.substringBeforeLast('.')}'"
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        statusMessageState.value = "No tracks found in playlist file"
                    }
                }
            }
        }
    }

    private val requestMediaAudioPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionTick.value++
        if (granted) {
            Toast.makeText(this, getString(R.string.storage_status_granted), Toast.LENGTH_SHORT).show()
            LibraryScanService.start(this)
        }
    }

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* optional */ }

    private val openDocumentTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            container.storageAccessManager.persistTreePermission(uri)
            val doc = DocumentFile.fromTreeUri(this, uri)
            val name = doc?.name ?: uri.lastPathSegment ?: "Music"
            lifecycleScope.launch {
                val pathHint = resolveTreePathHint(uri)
                val hasAllFiles = container.storageAccessManager.hasAllFilesAccess()
                container.addLibraryDirectory(
                    LibraryDirectory(
                        name = name,
                        path = pathHint,
                        treeUri = uri.toString(),
                        isSaf = !hasAllFiles || pathHint.startsWith("content://"),
                        isEnabled = true,
                        watchEnabled = true,
                    ),
                )
                permissionTick.value++
                LibraryScanService.start(this@MainActivity)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lastHadAllFilesAccess = container.storageAccessManager.hasAllFilesAccess()

        // Ensure playback service is started for MediaSession / lockscreen integration
        runCatching { startService(Intent(this, FoonixPlaybackService::class.java)) }

        // Request POST_NOTIFICATIONS on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // Load saved layout
        lifecycleScope.launch {
            val savedLayoutId = container.preferenceRepository.get(PREF_ACTIVE_LAYOUT_ID, "simple")
            val customJson = container.preferenceRepository.get(PREF_CUSTOM_LAYOUT_JSON, "")
            val resolved = if (customJson.isNotBlank()) {
                FylCodec.decode(customJson).getOrNull()
            } else null
            activeLayoutState.value = resolved ?: FoonixPresets.byId(savedLayoutId) ?: FoonixPresets.Simple
        }

        handleIntent(intent)

        setContent {
            FoonixAppRoot(
                container = container,
                permissionTick = permissionTick.value,
                activeLayout = activeLayoutState.value,
                currentRoute = currentRouteState.value,
                onRouteChange = { currentRouteState.value = it },
                onLayoutChange = { layout ->
                    activeLayoutState.value = layout
                    lifecycleScope.launch {
                        container.preferenceRepository.set(PREF_ACTIVE_LAYOUT_ID, layout.id)
                        container.preferenceRepository.set(PREF_CUSTOM_LAYOUT_JSON, FylCodec.encode(layout))
                    }
                },
                onRequestMediaPermission = {
                    requestMediaAudioPermission.launch(container.storageAccessManager.runtimeAudioPermission())
                },
                onRequestAllFilesAccess = {
                    runCatching {
                        startActivity(container.storageAccessManager.createAllFilesAccessIntent())
                    }
                },
                onPickFolder = { openDocumentTreeLauncher.launch(null) },
                converterOutputDir = converterOutputDirState.value,
                onPickConverterOutputDir = { converterOutputDirLauncher.launch(null) },
                onPickEmbedArtwork = { targets ->
                    pendingArtworkEmbedTracks = targets
                    artworkImagePickerLauncher.launch("image/*")
                },
                onImportPlaylist = {
                    playlistImportLauncher.launch(arrayOf("*/*"))
                },
                onStartScan = {
                    val hasAll = container.storageAccessManager.hasAllFilesAccess()
                    val hasMedia = container.storageAccessManager.hasMediaAudioPermission()
                    if (!hasAll && !hasMedia && container.storageAccessManager.persistedTreeUris().isEmpty()) {
                        statusMessageState.value = "Grant storage permission or add a music folder first"
                        requestMediaAudioPermission.launch(container.storageAccessManager.runtimeAudioPermission())
                    } else {
                        LibraryScanService.start(this)
                    }
                },
                onStartConversion = { request ->
                    container.converterController.start(request)
                    ConverterForegroundService.start(this)
                    currentRouteState.value = AppRoute.CONVERSION_QUEUE
                },
                onUpdateLocale = { tag ->
                    lifecycleScope.launch {
                        container.preferenceRepository.set(FoonixApplication.PREF_APP_LOCALE, tag)
                    }
                    val locales = if (tag.isBlank()) {
                        LocaleListCompat.getEmptyLocaleList()
                    } else {
                        LocaleListCompat.forLanguageTags(tag)
                    }
                    AppCompatDelegate.setApplicationLocales(locales)
                },
                onKeepScreenOnChanged = { enabled ->
                    if (enabled) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                },
                onHardwareKeysChanged = { enabled -> volumeKeyLongPressEnabled = enabled },
                statusMessage = statusMessageState.value,
                onClearStatusMessage = { statusMessageState.value = null },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val nowHasAllFiles = container.storageAccessManager.hasAllFilesAccess()
        val justGrantedAllFiles = !lastHadAllFilesAccess && nowHasAllFiles
        lastHadAllFilesAccess = nowHasAllFiles
        permissionTick.value++
        if (justGrantedAllFiles) {
            lifecycleScope.launch {
                if (container.trackRepository.getAllTracks().isEmpty()) {
                    LibraryScanService.start(this@MainActivity)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (volumeKeyLongPressEnabled &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            if (event?.repeatCount == 0) {
                volumeKeySkipTriggered = false
                val runnable = Runnable {
                    volumeKeySkipTriggered = true
                    if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                        container.playbackController.next()
                    } else {
                        container.playbackController.previous()
                    }
                }
                pendingVolumeRunnable = runnable
                keyHandler.postDelayed(runnable, volumeKeySkipDelayMs)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (volumeKeyLongPressEnabled &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            pendingVolumeRunnable?.let { keyHandler.removeCallbacks(it) }
            pendingVolumeRunnable = null
            if (volumeKeySkipTriggered) {
                volumeKeySkipTriggered = false
                return true
            }
            // Adjust in-app volume step for short press
            val current = container.playbackController.state.value.volume
            val delta = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) 0.05f else -0.05f
            container.playbackController.setVolume((current + delta).coerceIn(0f, 1f))
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        val path = uri.path.orEmpty()
        val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)

        lifecycleScope.launch(Dispatchers.IO) {
            when (ext) {
                "fyl" -> {
                    val text = readUriText(uri) ?: return@launch
                    FylCodec.decode(text).onSuccess { layout ->
                        withContext(Dispatchers.Main) {
                            activeLayoutState.value = layout
                            currentRouteState.value = AppRoute.HOME
                            statusMessageState.value = "Imported layout: ${layout.name}"
                        }
                        container.preferenceRepository.set(PREF_ACTIVE_LAYOUT_ID, layout.id)
                        container.preferenceRepository.set(PREF_CUSTOM_LAYOUT_JSON, FylCodec.encode(layout))
                    }
                }
                "cue", "m3u", "m3u8", "pls", "xspf", "fpl" -> {
                    val text = readUriText(uri) ?: return@launch
                    val format = PlaylistCodec.detectFormat(path)
                    val baseDir = File(path).parent.orEmpty()
                    val tracks = PlaylistCodec.read(text, format, baseDir)
                    if (tracks.isNotEmpty()) {
                        withContext(Dispatchers.Main) {
                            container.playbackController.loadPlaylist(null, tracks, startIndex = 0)
                            statusMessageState.value = "Loaded ${tracks.size} tracks"
                        }
                    }
                }
                else -> {
                    val resolvedPath = if (uri.scheme == "file" && path.isNotBlank()) path else uri.toString()
                    val track = container.tagLibReader.readTags(resolvedPath)
                        ?: Track(
                            path = resolvedPath,
                            title = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.').orEmpty(),
                            codec = ext.uppercase(Locale.ROOT),
                        )
                    withContext(Dispatchers.Main) {
                        container.playbackController.playTrack(track, autoPlay = true)
                    }
                }
            }
        }
    }

    private fun readUriText(uri: Uri): String? = runCatching {
        contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
    }.getOrNull()

    private fun resolveTreePathHint(uri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }
            .getOrElse { uri.lastPathSegment.orEmpty() }
        if (docId.startsWith("primary:")) {
            val rel = docId.removePrefix("primary:").trimStart('/')
            return if (rel.isEmpty()) "/storage/emulated/0" else "/storage/emulated/0/$rel".trimEnd('/')
        }
        val colonIdx = docId.indexOf(':')
        if (colonIdx > 0) {
            val volumeId = docId.substring(0, colonIdx)
            val rel = docId.substring(colonIdx + 1).trimStart('/')
            val volumeRoot = File("/storage/$volumeId")
            if (volumeRoot.exists()) {
                return if (rel.isEmpty()) volumeRoot.absolutePath else "${volumeRoot.absolutePath}/$rel".trimEnd('/')
            }
        }
        return uri.toString()
    }

    companion object {
        private const val PREF_ACTIVE_LAYOUT_ID = "active_layout_id"
        private const val PREF_CUSTOM_LAYOUT_JSON = "custom_layout_json"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FoonixAppRoot(
    container: FoonixAppContainer,
    permissionTick: Int,
    activeLayout: FylLayout,
    currentRoute: AppRoute,
    onRouteChange: (AppRoute) -> Unit,
    onLayoutChange: (FylLayout) -> Unit,
    onRequestMediaPermission: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onPickFolder: () -> Unit,
    converterOutputDir: String,
    onPickConverterOutputDir: () -> Unit,
    onPickEmbedArtwork: (List<Track>) -> Unit,
    onImportPlaylist: () -> Unit,
    onStartScan: () -> Unit,
    onStartConversion: (ConversionRequest) -> Unit,
    onUpdateLocale: (String) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    onHardwareKeysChanged: (Boolean) -> Unit,
    statusMessage: String?,
    onClearStatusMessage: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val context = androidx.compose.ui.platform.LocalContext.current

    val allTracks by container.trackRepository.observeAllTracks().collectAsState(initial = emptyList())
    val libraryDirs by container.trackRepository.observeLibraryDirs().collectAsState(initial = emptyList())
    val playlists by container.playlistRepository.observePlaylists().collectAsState(initial = emptyList())
    val autoPlaylists by container.playlistRepository.observeAutoPlaylists().collectAsState(initial = emptyList())
    val encoderProfiles by container.encoderProfileRepository.observeProfiles().collectAsState(initial = emptyList())
    val savedDspChains by container.savedDspChains.collectAsState()
    val playbackState by container.playbackController.state.collectAsState()
    val queue by container.playbackController.queue.collectAsState()
    val outputConfig by container.playbackController.outputConfig.collectAsState()
    val dspChain by container.playbackController.dspChain.collectAsState()
    val equaliser by container.playbackController.equaliser.collectAsState()
    val analysisFrame by container.playbackController.analysisFrame.collectAsState()
    val sleepTimerRemainingMs by container.playbackController.sleepTimerRemainingMs.collectAsState()
    val followCursor by container.playbackController.followCursor.collectAsState()
    val pluginStates by container.pluginManager.states.collectAsState()
    val externalPlugins by container.discoveredCompanionPlugins.collectAsState()
    val radioFavorites by container.radioBrowserService.observeFavorites().collectAsState(initial = emptyList())
    val pendingScrobbles by container.pendingScrobbles.collectAsState()
    val scanProgress by container.scanProgress.collectAsState()
    val prefs by container.preferenceRepository.observeAll().collectAsState(initial = emptyMap())

    var themeConfig by remember { mutableStateOf(ThemeConfig()) }
    var onboardingCompleted by remember { mutableStateOf<Boolean?>(null) }
    var wasScanning by remember { mutableStateOf(false) }
    var activePlaylistId by remember { mutableStateOf<Long?>(null) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var showQuickDsp by remember { mutableStateOf(false) }
    var showAutoPlaylistDialog by remember { mutableStateOf(false) }
    var showPlaylistIoSheet by remember { mutableStateOf(false) }
    var selectionInfoTracks by remember { mutableStateOf<List<Track>?>(null) }
    var toolTargetTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var currentLyrics by remember { mutableStateOf<LyricsDocument?>(null) }
    var currentWaveBar by remember { mutableStateOf<WaveBarData?>(null) }
    var currentArtworkSet by remember { mutableStateOf(ArtworkSet()) }
    var extractedAccentHex by remember { mutableStateOf<String?>(null) }
    var radioResults by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var replayGainResults by remember { mutableStateOf<List<ReplayGainResult>>(emptyList()) }
    var isScanningRg by remember { mutableStateOf(false) }
    var verifyResults by remember { mutableStateOf<List<TrackVerificationResult>>(emptyList()) }
    var isVerifying by remember { mutableStateOf(false) }
    var settingsInitialPage by remember { mutableStateOf<SettingsPage?>(null) }
    var isVisualiserFullscreen by remember { mutableStateOf(false) }
    var scrobbleAccounts by remember {
        mutableStateOf(ScrobbleServiceType.entries.map { ScrobbleAccountConfig(it) })
    }
    var nowPlayingExportCfg by remember { mutableStateOf(NowPlayingExportConfig()) }
    var discordCfg by remember { mutableStateOf(DiscordPresenceConfig()) }
    var keepScreenOn by remember { mutableStateOf(false) }
    var doubleTapVolNext by remember { mutableStateOf(true) }

    val json = remember { Json { ignoreUnknownKeys = true; encodeDefaults = true } }

    // Load persisted onboarding status immediately so fresh installs show QuickSetupWizard
    LaunchedEffect(Unit) {
        val raw = container.preferenceRepository.get("onboarding_completed", "")
        onboardingCompleted = (raw == "true")
    }

    // Sync onboarding & theme preferences once DB emits
    LaunchedEffect(prefs) {
        if (prefs.isNotEmpty()) {
            onboardingCompleted = prefs["onboarding_completed"] == "true"
            prefs["theme_config_json"]?.let { raw ->
                runCatching { json.decodeFromString<ThemeConfig>(raw) }.getOrNull()?.let {
                    themeConfig = it
                }
            }
        }
    }

    // Surface scan completion / error as a Toast when a scan finishes
    LaunchedEffect(scanProgress.isScanning, scanProgress.lastError, scanProgress.totalLibraryTracks) {
        if (wasScanning && !scanProgress.isScanning) {
            val msg = scanProgress.lastError
                ?: "Scan complete: ${scanProgress.totalLibraryTracks} tracks in library"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
        wasScanning = scanProgress.isScanning
    }

    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            Toast.makeText(context, statusMessage, Toast.LENGTH_SHORT).show()
            onClearStatusMessage()
        }
    }

    val activePlaylistTracks by (activePlaylistId?.let { id ->
        remember(id) { container.playlistRepository.observeTracks(id) }
    } ?: remember { kotlinx.coroutines.flow.flowOf(allTracks) }).collectAsState(initial = allTracks)

    val activePlaylistObj = playlists.firstOrNull { it.id == activePlaylistId }
    val activeAutoPlaylist = remember(activePlaylistId, autoPlaylists) {
        activePlaylistId?.let { id -> autoPlaylists.firstOrNull { it.playlistId == id } }
    }
    val autoEvaluatedTracks = remember(activeAutoPlaylist, allTracks) {
        activeAutoPlaylist?.let { ap ->
            runCatching { container.queryEvaluator.evaluate(ap.query, allTracks) }.getOrNull()
        }
    }
    val displayedTracks = when {
        activeAutoPlaylist != null && autoEvaluatedTracks != null -> autoEvaluatedTracks
        activePlaylistId != null && activePlaylistObj?.isAuto != true -> activePlaylistTracks
        else -> allTracks
    }

    // Load WaveBar + Lyrics + real ArtworkSet (+ dynamic accent tint) when current track changes
    val currentTrack = playbackState.currentTrack
    LaunchedEffect(currentTrack?.uniqueKey, themeConfig.showCoverArtBlur) {
        val track = currentTrack
        if (track == null) {
            currentLyrics = null
            currentWaveBar = null
            currentArtworkSet = ArtworkSet()
            extractedAccentHex = null
        } else {
            val art = container.loadArtworkSet(track)
            currentArtworkSet = art
            if (themeConfig.showCoverArtBlur && !art.frontUri.isNullOrBlank()) {
                extractedAccentHex = withContext(Dispatchers.IO) {
                    runCatching {
                        val file = File(Uri.parse(art.frontUri).path.orEmpty())
                        val bmp = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                        if (bmp != null) {
                            val c = AlbumArtColorExtractor.extractAccentFromBitmap(bmp)
                            bmp.recycle()
                            c?.let {
                                val argb = ((it.alpha * 255f).toInt() shl 24) or
                                    ((it.red * 255f).toInt() shl 16) or
                                    ((it.green * 255f).toInt() shl 8) or
                                    (it.blue * 255f).toInt()
                                String.format("#%06X", 0xFFFFFF and argb)
                            }
                        } else null
                    }.getOrNull()
                }
            } else {
                extractedAccentHex = null
            }
            currentWaveBar = container.waveBarController.getOrGenerate(track)
            currentLyrics = container.lyricsProviderService.findLyrics(track, allowNetwork = false)
        }
    }

    // Derived albums & artists for AlbumGalleryScreen (with folder cover art URIs)
    val albums = remember(allTracks) {
        allTracks.groupBy { "${it.effectiveAlbumArtist}|${it.album}" }
            .map { (key, list) ->
                val first = list.first()
                val coverFile = if (first.directoryPath.isNotBlank()) {
                    container.coverArtRepository.findFolderCover(first.directoryPath)
                } else null
                Album(
                    id = key,
                    title = first.album.ifBlank { "Unknown Album" },
                    albumArtist = first.effectiveAlbumArtist.ifBlank { "Unknown Artist" },
                    year = first.year,
                    date = first.date,
                    trackCount = list.size,
                    totalDurationMs = list.sumOf { it.durationMs },
                    coverUri = coverFile?.let { Uri.fromFile(it).toString() },
                    genres = list.flatMap { it.genres }.distinct(),
                )
            }
            .sortedBy { it.title.lowercase() }
    }
    val artists = remember(allTracks) {
        allTracks.groupBy { it.effectiveAlbumArtist.ifBlank { "Unknown Artist" } }
            .map { (name, list) ->
                Artist(
                    name = name,
                    albumCount = list.map { it.album }.distinct().size,
                    trackCount = list.size,
                    totalDurationMs = list.sumOf { it.durationMs },
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    val hasMediaPerm = remember(permissionTick) { container.storageAccessManager.hasMediaAudioPermission() }
    val hasAllFiles = remember(permissionTick) { container.storageAccessManager.hasAllFilesAccess() }
    val sleepMinutes = sleepTimerRemainingMs?.let { ((it + 59_999L) / 60_000L).toInt() }
    val rootPaths = remember(libraryDirs) {
        libraryDirs.map { it.path }.filter { it.isNotBlank() }.ifEmpty { listOf("/storage/emulated/0/Music") }
    }

    val playTrackList: (List<Track>, Int) -> Unit = { tracks, idx ->
        container.playbackController.loadPlaylist(activePlaylistId, tracks, idx)
    }

    val managedPluginEntries: List<FooyinPluginEntry> = remember(pluginStates) {
        pluginStates.values.map { st ->
            FooyinPluginEntry(
                descriptor = st.toDescriptor(),
                upstreamName = st.plugin.upstreamId,
            )
        }
    }
    val externalPluginUiList: List<ExternalPluginInfo> = remember(externalPlugins) {
        externalPlugins.map { ext ->
            ExternalPluginInfo(
                packageName = ext.packageName,
                name = ext.label,
                version = "1.0",
                kind = if (ext.isCompanionApk) "Companion APK" else "Script Plugin",
                enabled = true,
            )
        }
    }

    val listDirectoryHybrid: (String) -> List<DirectoryBrowserEntry> = remember(libraryDirs) {
        { path ->
            val posix = defaultListDirectoryEntries(path)
            if (posix.isNotEmpty()) {
                posix
            } else {
                val matchingDir = libraryDirs.firstOrNull {
                    !it.treeUri.isNullOrBlank() && (it.path == path || path.startsWith(it.path))
                }
                val treeUriStr = matchingDir?.treeUri ?: if (path.startsWith("content://")) path else null
                val doc = treeUriStr?.let {
                    runCatching { container.storageAccessManager.documentTreeFromUri(Uri.parse(it)) }.getOrNull()
                }
                if (doc == null) {
                    emptyList()
                } else {
                    doc.listFiles().mapNotNull { child ->
                        val name = child.name ?: return@mapNotNull null
                        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        val kind = when {
                            child.isDirectory -> DirectoryEntryKind.FOLDER
                            ext in org.foonix.core.storage.LibraryScanner.ARCHIVE_EXTENSIONS -> DirectoryEntryKind.ARCHIVE
                            ext == "cue" -> DirectoryEntryKind.CUE_SHEET
                            ext in org.foonix.core.storage.LibraryScanner.AUDIO_EXTENSIONS -> DirectoryEntryKind.AUDIO_FILE
                            else -> return@mapNotNull null
                        }
                        DirectoryBrowserEntry(
                            name = name,
                            path = child.uri.toString(),
                            kind = kind,
                            sizeBytes = if (child.isFile) child.length() else 0L,
                        )
                    }.sortedWith(compareBy({ it.kind.ordinal }, { it.name.lowercase() }))
                }
            }
        }
    }
    val listArchiveBrowserEntries: (String) -> List<DirectoryBrowserEntry> = remember {
        { archivePath ->
            container.listArchiveEntryNames(archivePath).mapNotNull { entry ->
                val ext = entry.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext !in org.foonix.core.storage.LibraryScanner.AUDIO_EXTENSIONS) return@mapNotNull null
                DirectoryBrowserEntry(
                    name = entry.substringAfterLast('/'),
                    path = "$archivePath::$entry",
                    kind = DirectoryEntryKind.AUDIO_FILE,
                    parentContainerPath = archivePath,
                )
            }
        }
    }
    val listCueBrowserTracks: (String) -> List<DirectoryBrowserEntry> = remember {
        { cuePath ->
            val cueFile = File(cuePath)
            val sheet = runCatching { CueParser.parseFile(cueFile) }.getOrNull() ?: return@remember emptyList()
            CueParser.toSubsongTracks(sheet, cuePath).map { sub ->
                DirectoryBrowserEntry(
                    name = "${sub.trackNumber.padStart(2, '0')} - ${sub.title.ifBlank { sub.fileName }}",
                    path = sub.path,
                    kind = DirectoryEntryKind.AUDIO_FILE,
                    parentContainerPath = cuePath,
                )
            }
        }
    }

    val effectiveThemeConfig = remember(themeConfig, extractedAccentHex) {
        if (themeConfig.showCoverArtBlur && !extractedAccentHex.isNullOrBlank()) {
            themeConfig.copy(accentColorHex = extractedAccentHex!!)
        } else themeConfig
    }

    FoonixTheme(config = effectiveThemeConfig) {
        if (onboardingCompleted == null) {
            Surface(modifier = Modifier.fillMaxSize()) {}
            return@FoonixTheme
        }
        if (onboardingCompleted == false && allTracks.isEmpty() && libraryDirs.isEmpty()) {
            QuickSetupWizard(
                hasStoragePermission = hasMediaPerm,
                hasAllFilesAccess = hasAllFiles,
                selectedDirectories = libraryDirs,
                presets = FoonixPresets.allPresets,
                onRequestMediaPermission = onRequestMediaPermission,
                onRequestAllFilesAccess = onRequestAllFilesAccess,
                onAddDirectory = onPickFolder,
                onRemoveDirectory = { dir ->
                    scope.launch { container.trackRepository.removeLibraryDir(dir.id) }
                },
                onFinish = { presetId ->
                    FoonixPresets.byId(presetId)?.let(onLayoutChange)
                    scope.launch {
                        container.preferenceRepository.set("onboarding_completed", "true")
                    }
                    onboardingCompleted = true
                    if (libraryDirs.isNotEmpty() || hasAllFiles || hasMediaPerm) onStartScan()
                },
                presetPreview = { preset, mod -> LayoutMiniPreview(preset, modifier = mod) },
            )
            return@FoonixTheme
        }

        val widgetRegistry: @Composable (FylWidgetNode, Modifier) -> Unit = { node, mod ->
            when (node.type) {
                "PlaylistView", "PlaylistTabs" -> PlaylistScreen(
                    playlists = playlists,
                    activePlaylistId = activePlaylistId,
                    tracks = displayedTracks,
                    currentTrackKey = currentTrack?.uniqueKey,
                    onSelectPlaylist = { activePlaylistId = it },
                    onCreatePlaylist = { name ->
                        scope.launch { activePlaylistId = container.playlistRepository.createPlaylist(name) }
                    },
                    onRenamePlaylist = { id, newName ->
                        scope.launch {
                            container.database.playlistDao().getById(id)?.let { existing ->
                                container.database.playlistDao().update(existing.copy(name = newName, updatedAtMs = System.currentTimeMillis()))
                            }
                        }
                    },
                    onToggleLockPlaylist = { id ->
                        scope.launch {
                            container.database.playlistDao().getById(id)?.let { existing ->
                                container.database.playlistDao().update(existing.copy(isLocked = !existing.isLocked))
                            }
                        }
                    },
                    onDeletePlaylist = { id ->
                        scope.launch {
                            container.playlistRepository.deletePlaylist(id)
                            if (activePlaylistId == id) activePlaylistId = null
                        }
                    },
                    onOpenAutoPlaylistEditor = { showAutoPlaylistDialog = true },
                    onOpenPlaylistIo = { showPlaylistIoSheet = true },
                    onPlayTrack = playTrackList,
                    onEnqueueTracks = { list -> list.forEach { container.playbackController.enqueue(it) } },
                    onEditTags = { list -> toolTargetTracks = list; onRouteChange(AppRoute.TAG_EDITOR) },
                    onConvertTracks = { list -> toolTargetTracks = list; onRouteChange(AppRoute.CONVERTER) },
                    onFileOps = { list -> toolTargetTracks = list; onRouteChange(AppRoute.FILE_OPS) },
                    onScanReplayGain = { list -> toolTargetTracks = list; onRouteChange(AppRoute.REPLAY_GAIN) },
                    onVerifyTracks = { list -> toolTargetTracks = list; onRouteChange(AppRoute.TRACK_VERIFIER) },
                    onShowTrackInfo = { list -> selectionInfoTracks = list },
                    onScanLibrary = onStartScan,
                    onAddFolder = onPickFolder,
                    modifier = mod,
                )
                "PlaylistOrganiser" -> PlaylistScreen(
                    playlists = playlists,
                    activePlaylistId = activePlaylistId,
                    tracks = displayedTracks,
                    currentTrackKey = currentTrack?.uniqueKey,
                    onSelectPlaylist = { activePlaylistId = it },
                    onCreatePlaylist = { name ->
                        scope.launch { activePlaylistId = container.playlistRepository.createPlaylist(name) }
                    },
                    onPlayTrack = playTrackList,
                    modifier = mod,
                )
                "QueueViewer" -> QueueViewerScreen(
                    queue = queue,
                    onMoveItem = { from, to -> container.playbackController.moveQueueItem(from, to) },
                    onRemoveItem = { item -> container.playbackController.removeFromQueue(item.queueId) },
                    onClearQueue = { container.playbackController.clearQueue() },
                    onItemClick = { item, _ -> container.playbackController.playTrack(item.track) },
                    modifier = mod,
                )
                "LibraryTree" -> LibraryTreeScreen(
                    tracks = allTracks,
                    onPlayTracks = playTrackList,
                    onEnqueueTracks = { list -> list.forEach { container.playbackController.enqueue(it) } },
                    modifier = mod,
                )
                "LibraryFilters" -> FilterPanelsScreen(
                    tracks = allTracks,
                    onPlayTracks = playTrackList,
                    modifier = mod,
                )
                "DirectoryBrowser" -> DirectoryBrowserScreen(
                    rootPaths = rootPaths,
                    onPlayFile = { entry, siblings ->
                        val audioSiblings = siblings.filter { it.kind == DirectoryEntryKind.AUDIO_FILE }
                        val mapped = audioSiblings.map {
                            Track(path = it.path, title = it.name.substringBeforeLast('.'))
                        }
                        val idx = audioSiblings.indexOfFirst { it.path == entry.path }.coerceAtLeast(0)
                        if (mapped.isNotEmpty()) playTrackList(mapped, idx)
                    },
                    onListDirectory = listDirectoryHybrid,
                    onListArchiveEntries = listArchiveBrowserEntries,
                    onListCueTracks = listCueBrowserTracks,
                    modifier = mod,
                )
                "AlbumGallery" -> AlbumGalleryScreen(
                    albums = albums,
                    artists = artists,
                    onAlbumClick = { album ->
                        val tracks = allTracks.filter { "${it.effectiveAlbumArtist}|${it.album}" == album.id }
                        if (tracks.isNotEmpty()) playTrackList(tracks, 0)
                    },
                    onArtistClick = { artist ->
                        val tracks = allTracks.filter { it.effectiveAlbumArtist == artist.name }
                        if (tracks.isNotEmpty()) playTrackList(tracks, 0)
                    },
                    modifier = mod,
                )
                "SearchBar" -> GlobalSearchScreen(
                    tracks = allTracks,
                    onPlayTracks = playTrackList,
                    onSaveAutoPlaylist = { name, query ->
                        scope.launch {
                            val id = container.playlistRepository.createPlaylist(name, isAuto = true)
                            container.playlistRepository.saveAutoPlaylist(
                                org.foonix.core.model.AutoPlaylist(
                                    playlistId = id,
                                    name = name,
                                    query = query,
                                ),
                            )
                        }
                    },
                    modifier = mod,
                )
                "ArtworkPanel" -> ArtworkPanel(artwork = currentArtworkSet, modifier = mod)
                "LyricsView" -> LyricsView(
                    lyrics = currentLyrics,
                    positionMs = playbackState.positionMs,
                    onSeekTo = { container.playbackController.seekTo(it) },
                    onFetchOnline = {
                        currentTrack?.let { t ->
                            scope.launch {
                                currentLyrics = container.lyricsProviderService.findLyrics(t, allowNetwork = true)
                            }
                        }
                    },
                    onSaveLyrics = { doc ->
                        scope.launch { container.lyricsProviderService.saveCustomLyrics(doc) }
                        currentLyrics = doc
                    },
                    modifier = mod,
                )
                "WaveBar" -> WaveBarSeekbar(
                    positionMs = playbackState.positionMs,
                    durationMs = playbackState.durationMs,
                    waveBarData = currentWaveBar,
                    onSeekTo = { container.playbackController.seekTo(it) },
                    modifier = mod,
                )
                "ScriptDisplay" -> ScriptDisplayWidget(
                    track = currentTrack,
                    script = node.properties["Script"] ?: "[%artist% — ]%title%",
                    isPlaying = playbackState.status == PlaybackStatus.PLAYING,
                    positionMs = playbackState.positionMs,
                    modifier = mod,
                )
                "Spectrum" -> SpectrumVisualiser(frame = analysisFrame, modifier = mod)
                "Spectrogram" -> SpectrogramVisualiser(frame = analysisFrame, modifier = mod)
                "Oscilloscope" -> OscilloscopeVisualiser(frame = analysisFrame, modifier = mod)
                "VUMeter" -> VuMeterVisualiser(frame = analysisFrame, modifier = mod)
                "ProjectM" -> org.foonix.feature.visualiser.ProjectMVisualiser(frame = analysisFrame, modifier = mod)
                "PlayerControls" -> MiniPlayerBar(
                    playbackState = playbackState,
                    coverArtUri = currentArtworkSet.frontUri,
                    onPlayPause = { container.playbackController.togglePlayPause() },
                    onNext = { container.playbackController.next() },
                    onPrevious = { container.playbackController.previous() },
                    onClick = { showNowPlaying = true },
                    modifier = mod,
                )
                else -> Surface(modifier = mod) {
                    Box(Modifier.padding(16.dp)) {
                        Text(node.title.ifBlank { node.type }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        )
                        Text(
                            text = stringResource(R.string.foonix_based_on),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                        )
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        AppRoute.entries.forEach { route ->
                            NavigationDrawerItem(
                                label = { Text(route.title) },
                                icon = { Icon(route.icon, contentDescription = null) },
                                selected = currentRoute == route,
                                onClick = {
                                    onRouteChange(route)
                                    scope.launch { drawerState.close() }
                                },
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }
                }
            },
        ) {
            Box(Modifier.fillMaxSize()) {
                Scaffold(
                    topBar = {
                        if (!isVisualiserFullscreen) {
                            TopAppBar(
                                title = {
                                    Text(
                                        if (currentRoute == AppRoute.HOME) {
                                            "${stringResource(R.string.app_name)} · ${activeLayout.name}"
                                        } else currentRoute.title,
                                    )
                                },
                                navigationIcon = {
                                    if (currentRoute == AppRoute.HOME) {
                                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.nav_open_drawer))
                                        }
                                    } else {
                                        IconButton(onClick = { onRouteChange(AppRoute.HOME) }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.nav_navigate_up))
                                        }
                                    }
                                },
                                actions = {
                                    IconButton(onClick = onStartScan) {
                                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.action_scan_library))
                                    }
                                    IconButton(onClick = { onRouteChange(AppRoute.SEARCH) }) {
                                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.nav_search))
                                    }
                                    IconButton(onClick = { onRouteChange(AppRoute.SETTINGS) }) {
                                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.nav_settings))
                                    }
                                },
                            )
                        }
                    },
                    bottomBar = {
                        if (currentRoute != AppRoute.HOME && !isVisualiserFullscreen) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                coverArtUri = currentArtworkSet.frontUri,
                                onPlayPause = { container.playbackController.togglePlayPause() },
                                onNext = { container.playbackController.next() },
                                onPrevious = { container.playbackController.previous() },
                                onClick = { showNowPlaying = true },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        AnimatedVisibility(visible = scanProgress.isScanning) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(
                                        text = buildString {
                                            append(scanProgress.statusText.ifBlank { "Scanning library…" })
                                            append(" · ")
                                            append(scanProgress.scannedCount)
                                            if (scanProgress.currentPath.isNotBlank()) {
                                                append(" · ")
                                                append(scanProgress.currentPath)
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                        AnimatedContent(
                            targetState = currentRoute,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "routeTransition",
                        ) { route ->
                        when (route) {
                            AppRoute.HOME -> LayoutRenderer(
                                layout = activeLayout,
                                widgetRegistry = widgetRegistry,
                                bottomControlsSlot = {
                                    MiniPlayerBar(
                                        playbackState = playbackState,
                                        coverArtUri = currentArtworkSet.frontUri,
                                        onPlayPause = { container.playbackController.togglePlayPause() },
                                        onNext = { container.playbackController.next() },
                                        onPrevious = { container.playbackController.previous() },
                                        onClick = { showNowPlaying = true },
                                    )
                                },
                            )
                            AppRoute.LIBRARY_TREE -> LibraryTreeScreen(
                                tracks = allTracks,
                                onPlayTracks = playTrackList,
                                onEnqueueTracks = { list -> list.forEach { container.playbackController.enqueue(it) } },
                            )
                            AppRoute.FILTERS -> FilterPanelsScreen(
                                tracks = allTracks,
                                onPlayTracks = playTrackList,
                            )
                            AppRoute.FOLDERS -> DirectoryBrowserScreen(
                                rootPaths = rootPaths,
                                onPlayFile = { entry, siblings ->
                                    val audio = siblings.filter { it.kind == DirectoryEntryKind.AUDIO_FILE }
                                    val tracks = audio.map { Track(path = it.path, title = it.name.substringBeforeLast('.')) }
                                    val idx = audio.indexOfFirst { it.path == entry.path }.coerceAtLeast(0)
                                    if (tracks.isNotEmpty()) playTrackList(tracks, idx)
                                },
                                onListDirectory = listDirectoryHybrid,
                                onListArchiveEntries = listArchiveBrowserEntries,
                                onListCueTracks = listCueBrowserTracks,
                            )
                            AppRoute.GALLERY -> AlbumGalleryScreen(
                                albums = albums,
                                artists = artists,
                                onAlbumClick = { album ->
                                    val tracks = allTracks.filter { "${it.effectiveAlbumArtist}|${it.album}" == album.id }
                                    if (tracks.isNotEmpty()) playTrackList(tracks, 0)
                                },
                                onArtistClick = { artist ->
                                    val tracks = allTracks.filter { it.effectiveAlbumArtist == artist.name }
                                    if (tracks.isNotEmpty()) playTrackList(tracks, 0)
                                },
                            )
                            AppRoute.SEARCH -> GlobalSearchScreen(
                                tracks = allTracks,
                                onPlayTracks = playTrackList,
                                onSaveAutoPlaylist = { name, query ->
                                    scope.launch {
                                        val id = container.playlistRepository.createPlaylist(name, isAuto = true)
                                        container.playlistRepository.saveAutoPlaylist(
                                            org.foonix.core.model.AutoPlaylist(playlistId = id, name = name, query = query),
                                        )
                                    }
                                },
                            )
                            AppRoute.PLAYLISTS -> widgetRegistry(
                                FylWidgetNode(id = "route_playlist", type = "PlaylistView"),
                                Modifier.fillMaxSize(),
                            )
                            AppRoute.QUEUE -> widgetRegistry(
                                FylWidgetNode(id = "route_queue", type = "QueueViewer"),
                                Modifier.fillMaxSize(),
                            )
                            AppRoute.VISUALISER -> VisualiserHostScreen(
                                analysisFrameFlow = container.playbackController.analysisFrame,
                                waveBarData = currentWaveBar,
                                positionMs = playbackState.positionMs,
                                durationMs = playbackState.durationMs,
                                onSeek = { container.playbackController.seekTo(it) },
                                isFullscreen = isVisualiserFullscreen,
                                onToggleFullscreen = { isVisualiserFullscreen = !isVisualiserFullscreen },
                            )
                            AppRoute.CONVERTER -> ConverterSetupScreen(
                                sourceTracks = toolTargetTracks.ifEmpty { displayedTracks },
                                profiles = encoderProfiles.ifEmpty { ConverterDefaults.builtInProfiles },
                                initialOutputDirectory = converterOutputDir,
                                availableDspChains = savedDspChains,
                                onPickOutputDirectory = onPickConverterOutputDir,
                                onSaveProfile = { profile ->
                                    scope.launch { container.encoderProfileRepository.saveProfile(profile) }
                                },
                                onDeleteProfile = { profile ->
                                    scope.launch { container.encoderProfileRepository.deleteCustomProfile(profile.id) }
                                },
                                onStartConversion = onStartConversion,
                            )
                            AppRoute.CONVERSION_QUEUE -> ConversionQueueScreen(
                                jobFlow = container.converterController.activeJob,
                                trackProgressFlow = container.conversionTrackProgress,
                                onCancel = { container.converterController.cancel() },
                            )
                            AppRoute.TAG_EDITOR -> TagEditorScreen(
                                tracks = toolTargetTracks.ifEmpty { currentTrack?.let(::listOf).orEmpty() },
                                onSaveTags = { updated ->
                                    scope.launch {
                                        val (ok, fail) = container.writeTracksTagsToDiskAndDb(updated)
                                        Toast.makeText(context, "Saved tags ($ok written to file, $fail failed)", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onEmbedArtwork = { targets -> onPickEmbedArtwork(targets) },
                                onExtractArtwork = { targets ->
                                    scope.launch(Dispatchers.IO) {
                                        val first = targets.firstOrNull() ?: return@launch
                                        val bytes = container.tagLibReader.readEmbeddedArt(first.path)
                                        if (bytes != null && bytes.isNotEmpty() && first.directoryPath.isNotBlank()) {
                                            val out = File(first.directoryPath, "cover.jpg")
                                            runCatching { out.writeBytes(bytes) }
                                            withContext(Dispatchers.Main) {
                                                Toast.makeText(context, "Extracted artwork to ${out.name}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                onRemoveArtwork = { targets ->
                                    scope.launch(Dispatchers.IO) {
                                        var ok = 0
                                        targets.forEach { if (container.tagLibReader.removeEmbeddedArt(it.path)) ok++ }
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(context, "Removed artwork from $ok/${targets.size} files", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onLookupMusicBrainz = { targets ->
                                    scope.launch {
                                        val enriched = targets.mapNotNull { container.lookupMusicBrainzTags(it) }
                                        if (enriched.isNotEmpty()) {
                                            container.writeTracksTagsToDiskAndDb(enriched)
                                            Toast.makeText(context, "Updated ${enriched.size} track(s) from MusicBrainz", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "No MusicBrainz match found", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                            )
                            AppRoute.QUICK_TAGGER -> QuickTaggerScreen(
                                selectedTrackCount = toolTargetTracks.ifEmpty { currentTrack?.let(::listOf).orEmpty() }.size,
                                onApplyTag = { field, value, append ->
                                    val targets = toolTargetTracks.ifEmpty { currentTrack?.let(::listOf).orEmpty() }
                                    val updated = targets.map { t ->
                                        val existing = t.extraTags[field].orEmpty()
                                        val next = if (append) (existing + value).distinct() else listOf(value)
                                        t.copy(extraTags = t.extraTags + (field to next))
                                    }
                                    scope.launch {
                                        container.writeTracksTagsToDiskAndDb(updated)
                                        Toast.makeText(context, "Applied $field=$value to ${updated.size} track(s)", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                            AppRoute.FILE_OPS -> FileOpsScreen(
                                tracks = toolTargetTracks.ifEmpty { displayedTracks },
                                onExecute = { preset, _ ->
                                    val targets = toolTargetTracks.ifEmpty { displayedTracks }
                                    scope.launch(Dispatchers.IO) {
                                        val plan = container.fileOpsEngine.plan(preset, targets)
                                        val res = container.fileOpsEngine.execute(plan, preset.removeEmptyFolders)
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(context, "FileOps done: ${res.succeeded} ok, ${res.failed} failed", Toast.LENGTH_SHORT).show()
                                        }
                                        container.scanAllLibraryDirectories()
                                    }
                                },
                            )
                            AppRoute.REPLAY_GAIN -> ReplayGainScreen(
                                trackCount = toolTargetTracks.ifEmpty { displayedTracks }.size,
                                results = replayGainResults,
                                isScanning = isScanningRg,
                                onScanTracksAndAlbums = {
                                    val targets = toolTargetTracks.ifEmpty { displayedTracks }
                                    scope.launch {
                                        isScanningRg = true
                                        replayGainResults = container.replayGainController.scanTracks(targets, isAlbum = true, writeTags = false)
                                        isScanningRg = false
                                    }
                                },
                                onWriteTags = {
                                    val targets = toolTargetTracks.ifEmpty { displayedTracks }
                                    scope.launch {
                                        isScanningRg = true
                                        replayGainResults = container.replayGainController.scanTracks(targets, isAlbum = true, writeTags = true)
                                        isScanningRg = false
                                    }
                                },
                            )
                            AppRoute.RADIO -> RadioBrowserScreen(
                                stations = radioResults,
                                favoriteStations = radioFavorites,
                                onSearch = { query, _ ->
                                    scope.launch {
                                        container.radioBrowserService.searchStations(query = query)
                                            .onSuccess { radioResults = it }
                                    }
                                },
                                onPlayStation = { station ->
                                    container.playbackController.playTrack(
                                        Track(
                                            path = station.streamUrl,
                                            title = station.name,
                                            artists = listOf(station.country.ifBlank { "Radio" }),
                                            codec = station.codec,
                                            bitrate = station.bitrateKbps,
                                        ),
                                    )
                                },
                                onToggleFavorite = { station ->
                                    scope.launch {
                                        if (station.isFavorite) {
                                            container.radioBrowserService.removeFavorite(station.id)
                                        } else {
                                            container.radioBrowserService.addFavorite(station)
                                        }
                                    }
                                },
                                onAddCustomStation = { station ->
                                    scope.launch { container.radioBrowserService.addFavorite(station) }
                                },
                            )
                            AppRoute.SCROBBLER -> ScrobblerScreen(
                                accounts = scrobbleAccounts,
                                pendingQueue = pendingScrobbles,
                                onSaveAccount = { acc ->
                                    scrobbleAccounts = scrobbleAccounts.map { if (it.service == acc.service) acc else it }
                                    container.activeScrobbleConfigs = scrobbleAccounts.associate { a ->
                                        a.service to ScrobblerAccountConfig(
                                            service = a.service,
                                            enabled = a.enabled,
                                            sessionKeyOrToken = a.apiTokenOrKey,
                                        )
                                    }
                                },
                                onRetryQueue = {
                                    scope.launch {
                                        val map = scrobbleAccounts.associate { a ->
                                            a.service to ScrobblerAccountConfig(
                                                service = a.service,
                                                enabled = a.enabled,
                                                sessionKeyOrToken = a.apiTokenOrKey,
                                            )
                                        }
                                        container.activeScrobbleConfigs = map
                                        val sent = container.scrobblerService.flushQueue(map)
                                        container.refreshPendingScrobbles()
                                        Toast.makeText(context, "Flushed $sent scrobble(s)", Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                            AppRoute.NOW_PLAYING_EXPORT -> NowPlayingExportScreen(
                                initialConfig = nowPlayingExportCfg,
                                onSave = { cfg ->
                                    nowPlayingExportCfg = cfg
                                    container.activeNowPlayingExportConfig = cfg
                                    scope.launch { container.preferenceRepository.set("now_playing_export_json", json.encodeToString(cfg)) }
                                    if (cfg.httpServerEnabled) {
                                        container.nowPlayingExporter.startHttpServer(cfg.httpPort)
                                    } else {
                                        container.nowPlayingExporter.stopHttpServer()
                                    }
                                },
                            )
                            AppRoute.RUN_SERVICES -> RunServicesScreen(
                                onRunPreset = { preset ->
                                    val targets = toolTargetTracks.ifEmpty { currentTrack?.let(::listOf).orEmpty() }
                                    container.runServicesExecutor.execute(context, preset, targets)
                                },
                            )
                            AppRoute.DISCORD -> DiscordPresenceScreen(
                                initialConfig = discordCfg,
                                onSave = { cfg ->
                                    discordCfg = cfg
                                    container.activeDiscordConfig = cfg
                                    scope.launch { container.preferenceRepository.set("discord_config_json", json.encodeToString(cfg)) }
                                    if (cfg.enabled && cfg.relayGatewayUrl.startsWith("http")) {
                                        scope.launch {
                                            container.discordPresenceService.pushPresence(
                                                relayUrl = cfg.relayGatewayUrl,
                                                playbackState = playbackState,
                                                authToken = cfg.authToken,
                                            )
                                        }
                                    }
                                },
                            )
                            AppRoute.TRACK_VERIFIER -> TrackVerifierScreen(
                                trackCount = toolTargetTracks.ifEmpty { displayedTracks }.size,
                                results = verifyResults,
                                isVerifying = isVerifying,
                                onStartVerify = {
                                    val targets = toolTargetTracks.ifEmpty { displayedTracks }
                                    scope.launch {
                                        isVerifying = true
                                        verifyResults = container.trackVerifierController.verifyTracks(targets)
                                        isVerifying = false
                                    }
                                },
                            )
                            AppRoute.LAYOUT_EDITOR -> LayoutEditorScreen(
                                activeLayout = activeLayout,
                                onLayoutChange = onLayoutChange,
                                presets = FoonixPresets.allPresets,
                            )
                            AppRoute.SETTINGS -> SettingsScreen(
                                state = SettingsUiState(
                                    outputConfig = outputConfig,
                                    themeConfig = themeConfig,
                                    dspChain = dspChain,
                                    savedDspChains = savedDspChains,
                                    eqConfig = equaliser,
                                    libraryDirs = libraryDirs,
                                    plugins = managedPluginEntries,
                                    externalPlugins = externalPluginUiList,
                                    hasAllFilesAccess = hasAllFiles,
                                    hasReadMediaAudio = hasMediaPerm,
                                    stopAfterCurrent = playbackState.stopAfterCurrent,
                                    followCursor = followCursor,
                                    keepScreenOn = keepScreenOn,
                                    sleepTimerMinutes = sleepMinutes ?: 0,
                                    doubleTapVolumeNext = doubleTapVolNext,
                                ),
                                sampleTrack = currentTrack ?: allTracks.firstOrNull(),
                                initialPage = settingsInitialPage,
                                onUpdateOutputConfig = { container.persistOutputConfig(it) },
                                onUpdateThemeConfig = { next ->
                                    themeConfig = next
                                    scope.launch {
                                        container.preferenceRepository.set("theme_config_json", json.encodeToString(next))
                                    }
                                },
                                onUpdateDspChain = { container.persistDspChain(it) },
                                onSaveNamedDspChain = { chain ->
                                    scope.launch { container.saveNamedDspChain(chain) }
                                    Toast.makeText(context, "Saved DSP chain: ${chain.name}", Toast.LENGTH_SHORT).show()
                                },
                                onUpdateEq = { container.persistEqualiser(it) },
                                onTogglePlugin = { id, enabled ->
                                    scope.launch { container.pluginManager.setEnabled(id, enabled) }
                                },
                                onUpdatePluginSetting = { id, key, value ->
                                    scope.launch { container.pluginManager.setSetting(id, key, value) }
                                },
                                onRescanExternalPlugins = { container.refreshExternalPlugins() },
                                onAddLibraryFolder = onPickFolder,
                                onRemoveLibraryFolder = { dir ->
                                    scope.launch {
                                        container.trackRepository.removeLibraryDir(dir.id)
                                        container.restartLibraryWatcher()
                                    }
                                },
                                onRescanLibrary = onStartScan,
                                onRequestAllFilesAccess = onRequestAllFilesAccess,
                                onRequestMediaAudioPermission = onRequestMediaPermission,
                                onOpenLayoutEditor = { onRouteChange(AppRoute.LAYOUT_EDITOR) },
                                onApplyPreset = { presetId ->
                                    FoonixPresets.byId(presetId)?.let { preset ->
                                        onLayoutChange(preset)
                                        Toast.makeText(context, "Applied layout: ${preset.name}", Toast.LENGTH_SHORT).show()
                                        onRouteChange(AppRoute.HOME)
                                    }
                                },
                                onUpdateFollowCursor = { enabled ->
                                    container.playbackController.setFollowCursor(enabled)
                                    scope.launch { container.preferenceRepository.set("follow_cursor", enabled.toString()) }
                                },
                                onUpdateStopAfterCurrent = { enabled ->
                                    container.playbackController.setStopAfterCurrent(enabled)
                                },
                                onUpdateCrossfadeMs = { ms ->
                                    container.playbackController.setCrossfadeMs(ms)
                                    scope.launch { container.preferenceRepository.set("crossfade_ms", ms.toString()) }
                                },
                                onUpdateHardwareKeys = { enabled ->
                                    doubleTapVolNext = enabled
                                    onHardwareKeysChanged(enabled)
                                },
                                onUpdateKeepScreenOn = { enabled ->
                                    keepScreenOn = enabled
                                    onKeepScreenOnChanged(enabled)
                                },
                                onStartSleepTimer = { mins ->
                                    if (mins <= 0) container.playbackController.cancelSleepTimer()
                                    else container.playbackController.startSleepTimer(mins * 60_000L)
                                },
                                onUpdateLocale = onUpdateLocale,
                            )
                        }
                        }
                    }
                    }
                }

                // Expandable Now Playing sheet
                AnimatedVisibility(
                    visible = showNowPlaying,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it }),
                ) {
                    NowPlayingSheet(
                        playbackState = playbackState,
                        artwork = currentArtworkSet,
                        waveBarData = currentWaveBar,
                        sleepTimerRemainingMinutes = sleepMinutes,
                        gaplessEnabled = outputConfig.gaplessEnabled,
                        onCollapse = { showNowPlaying = false },
                        onPlayPause = { container.playbackController.togglePlayPause() },
                        onPrevious = { container.playbackController.previous() },
                        onNext = { container.playbackController.next() },
                        onSeekTo = { container.playbackController.seekTo(it) },
                        onCyclePlaybackMode = { container.playbackController.cyclePlaybackMode() },
                        onToggleStopAfterCurrent = {
                            container.playbackController.setStopAfterCurrent(!playbackState.stopAfterCurrent)
                        },
                        onRatingChange = { r ->
                            currentTrack?.let { t ->
                                val updated = t.copy(rating = r)
                                container.playbackController.updateCurrentTrack(updated)
                                scope.launch { container.trackRepository.upsertTracks(listOf(updated)) }
                            }
                        },
                        onToggleFavorite = {
                            currentTrack?.let { t ->
                                val nextRating = if (t.rating >= 4.5f) 0f else 5f
                                val updated = t.copy(rating = nextRating)
                                container.playbackController.updateCurrentTrack(updated)
                                scope.launch { container.trackRepository.upsertTracks(listOf(updated)) }
                            }
                        },
                        onVolumeChange = { container.playbackController.setVolume(it) },
                        onSetSleepTimerMinutes = { mins ->
                            if (mins == null || mins <= 0) container.playbackController.cancelSleepTimer()
                            else container.playbackController.startSleepTimer(mins * 60_000L)
                        },
                        onOpenQueue = {
                            showNowPlaying = false
                            onRouteChange(AppRoute.QUEUE)
                        },
                        onOpenLyrics = {
                            currentTrack?.let { t ->
                                scope.launch {
                                    currentLyrics = container.lyricsProviderService.findLyrics(t, allowNetwork = true)
                                }
                            }
                        },
                        onOpenQuickDsp = { showQuickDsp = true },
                        lyricsContent = {
                            LyricsView(
                                lyrics = currentLyrics,
                                positionMs = playbackState.positionMs,
                                onSeekTo = { container.playbackController.seekTo(it) },
                                onFetchOnline = {
                                    currentTrack?.let { t ->
                                        scope.launch {
                                            currentLyrics = container.lyricsProviderService.findLyrics(t, allowNetwork = true)
                                        }
                                    }
                                },
                                onSaveLyrics = { doc ->
                                    scope.launch { container.lyricsProviderService.saveCustomLyrics(doc) }
                                    currentLyrics = doc
                                },
                            )
                        },
                        visualiserContent = {
                            SpectrumVisualiser(frame = analysisFrame, modifier = Modifier.fillMaxSize())
                        },
                    )
                }

                if (showQuickDsp) {
                    QuickDspOutputSheet(
                        equaliser = equaliser,
                        eqPresets = listOf(equaliser),
                        outputConfig = outputConfig,
                        dspChain = dspChain,
                        onToggleEqualiser = { en -> container.playbackController.setEqualiser(equaliser.copy(enabled = en)) },
                        onSelectEqPreset = { container.playbackController.setEqualiser(it) },
                        onReplayGainModeChange = { mode ->
                            container.playbackController.setOutputConfig(outputConfig.copy(replayGainMode = mode))
                        },
                        onOutputBackendChange = { backend -> container.playbackController.setOutputBackend(backend) },
                        onToggleDspNode = { nodeId, enabled ->
                            val updated = dspChain.copy(
                                nodes = dspChain.nodes.map { n ->
                                    if (n.id == nodeId) n.copy(enabled = enabled) else n
                                },
                            )
                            container.playbackController.setDspChain(updated)
                        },
                        onDismiss = { showQuickDsp = false },
                    )
                }

                if (showAutoPlaylistDialog) {
                    AutoPlaylistEditorDialog(
                        libraryTracks = allTracks,
                        onSave = { ap ->
                            scope.launch {
                                val id = if (ap.playlistId > 0L) ap.playlistId
                                else container.playlistRepository.createPlaylist(ap.name, isAuto = true)
                                container.playlistRepository.saveAutoPlaylist(ap.copy(playlistId = id))
                            }
                            showAutoPlaylistDialog = false
                        },
                        onDismiss = { showAutoPlaylistDialog = false },
                    )
                }

                if (showPlaylistIoSheet) {
                    val activeName = playlists.firstOrNull { it.id == activePlaylistId }?.name ?: "Playlist"
                    PlaylistIoSheet(
                        playlistName = activeName,
                        trackCount = displayedTracks.size,
                        onImport = {
                            showPlaylistIoSheet = false
                            onImportPlaylist()
                        },
                        onExport = { fmt, _ ->
                            showPlaylistIoSheet = false
                            scope.launch(Dispatchers.IO) {
                                val format = org.foonix.core.storage.PlaylistCodec.detectFormat("p.${fmt.ext}")
                                val content = org.foonix.core.storage.PlaylistCodec.write(displayedTracks, format, activeName)
                                val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$activeName.${fmt.ext}")
                                runCatching { outFile.writeText(content, Charsets.UTF_8) }
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "Exported ${outFile.name}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onDismiss = { showPlaylistIoSheet = false },
                    )
                }

                selectionInfoTracks?.let { tracks ->
                    SelectionInfoDialog(
                        tracks = tracks,
                        onDismiss = { selectionInfoTracks = null },
                    )
                }
            }
        }
    }
}

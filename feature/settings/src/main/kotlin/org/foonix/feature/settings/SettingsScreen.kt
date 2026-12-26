package org.foonix.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.foonix.core.model.DspChainConfig
import org.foonix.core.model.EqualiserConfig
import org.foonix.core.model.LibraryDirectory
import org.foonix.core.model.OutputBackend
import org.foonix.core.model.OutputConfig
import org.foonix.core.model.ReplayGainMode
import org.foonix.core.model.ThemeConfig
import org.foonix.core.model.ThemeMode
import org.foonix.core.model.Track
import org.foonix.core.scripting.TitleFormatter

enum class SettingsPage(val title: String, val subtitle: String, val icon: ImageVector) {
    GENERAL("General & Startup", "Resume queue, start tab, behavior", Icons.Default.Settings),
    LIBRARY("Library & Folders", "Folders, watcher, auto-scan, excludes", Icons.Default.Folder),
    STORAGE("Storage Permissions", "All Files Access vs SAF fallback", Icons.Default.Security),
    PLAYBACK("Playback", "Gapless, crossfade, ReplayGain, fades", Icons.Default.PlayCircle),
    OUTPUT("Audio Output", "AAudio, USB DAC, sample rate, buffer", Icons.Default.Speaker),
    DSP_EQ("DSP Chain & Equaliser", "Reorderable DSP & 10/18/31-band EQ", Icons.Default.Equalizer),
    PLUGINS("Plugins Manager", "All 41 Fooyin v0.16.2 plugins & SDK", Icons.Default.Extension),
    LAYOUT_THEME("Layout & Theme", "Presets, Material You, AMOLED, accent", Icons.Default.Palette),
    SCRIPTING("Scripting", "Live title-formatting tester & cheat sheet", Icons.Default.Code),
    CONVERTER("Converter Defaults", "Default encoder, output path, workers", Icons.Default.Transform),
    LYRICS_SCROBBLER("Lyrics & Scrobbler", "LRCLIB sync, scrobbling defaults", Icons.Default.Lyrics),
    HARDWARE_KEYS("Hardware Media & Volume", "Double-tap & long-press mappings", Icons.Default.Headphones),
    SLEEP_WAKELOCK("Sleep Timer & WakeLock", "Keep screen on, timer countdown", Icons.Default.Timer),
    LANGUAGE("Language", "System Default + 30 Fooyin locales", Icons.Default.Language),
    ABOUT("About & Licenses", "Fooyin v0.16.2, GPL-3.0, native libs", Icons.Default.Info),
}

data class SettingsUiState(
    val outputConfig: OutputConfig = OutputConfig(),
    val themeConfig: ThemeConfig = ThemeConfig(),
    val dspChain: DspChainConfig = defaultDspChain,
    val savedDspChains: List<DspChainConfig> = listOf(defaultDspChain),
    val eqConfig: EqualiserConfig = EqualiserConfig(),
    val libraryDirs: List<LibraryDirectory> = emptyList(),
    val plugins: List<FooyinPluginEntry> = PluginCatalog41.allPlugins,
    val externalPlugins: List<ExternalPluginInfo> = emptyList(),
    val hasAllFilesAccess: Boolean = false,
    val hasReadMediaAudio: Boolean = false,
    val resumePlaybackOnStart: Boolean = true,
    val watchLibraryChanges: Boolean = true,
    val autoScanOnStartup: Boolean = true,
    val excludePatterns: String = "*.tmp;*.part;System Volume Information",
    val crossfadeMs: Int = 0,
    val fadeOnStopMs: Int = 150,
    val stopAfterCurrent: Boolean = false,
    val followCursor: Boolean = true,
    val keepScreenOn: Boolean = false,
    val sleepTimerMinutes: Int = 0,
    val doubleTapVolumeNext: Boolean = true,
    val longPressVolumeSeek: Boolean = false,
    val defaultConverterCodec: String = "FLAC (Level 5)",
    val defaultConverterDir: String = "/storage/emulated/0/Music/Converted",
    val lyricsAutoFetch: Boolean = true,
    val scrobblerAutoQueue: Boolean = true,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState = SettingsUiState(),
    sampleTrack: Track? = null,
    initialPage: SettingsPage? = null,
    onUpdateOutputConfig: (OutputConfig) -> Unit = {},
    onUpdateThemeConfig: (ThemeConfig) -> Unit = {},
    onUpdateDspChain: (DspChainConfig) -> Unit = {},
    onSaveNamedDspChain: (DspChainConfig) -> Unit = {},
    onUpdateEq: (EqualiserConfig) -> Unit = {},
    onImportAutoEqText: (String) -> Unit = {},
    onTogglePlugin: (String, Boolean) -> Unit = { _, _ -> },
    onUpdatePluginSetting: (String, String, String) -> Unit = { _, _, _ -> },
    onRescanExternalPlugins: () -> Unit = {},
    onToggleExternalPlugin: (String, Boolean) -> Unit = { _, _ -> },
    onAddLibraryFolder: () -> Unit = {},
    onRemoveLibraryFolder: (LibraryDirectory) -> Unit = {},
    onRescanLibrary: () -> Unit = {},
    onRequestAllFilesAccess: () -> Unit = {},
    onRequestMediaAudioPermission: () -> Unit = {},
    onOpenLayoutEditor: () -> Unit = {},
    onApplyPreset: (String) -> Unit = {},
    onUpdateFollowCursor: (Boolean) -> Unit = {},
    onUpdateStopAfterCurrent: (Boolean) -> Unit = {},
    onUpdateCrossfadeMs: (Int) -> Unit = {},
    onUpdateHardwareKeys: (Boolean) -> Unit = {},
    onUpdateKeepScreenOn: (Boolean) -> Unit = {},
    onStartSleepTimer: (Int) -> Unit = {},
    onUpdateLocale: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var activePage by remember(initialPage) { mutableStateOf(initialPage) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(activePage?.title ?: "Settings") },
                navigationIcon = {
                    if (activePage != null) {
                        IconButton(onClick = { activePage = null }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
            )
        },
    ) { padding ->
        val page = activePage
        if (page == null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(SettingsPage.entries) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { activePage = entry }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(entry.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                            Text(entry.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            val subMod = Modifier.fillMaxSize().padding(padding)
            when (page) {
                SettingsPage.GENERAL -> GeneralSettingsPage(state, onUpdateFollowCursor, subMod)
                SettingsPage.LIBRARY -> LibrarySettingsPage(state, onAddLibraryFolder, onRemoveLibraryFolder, onRescanLibrary, subMod)
                SettingsPage.STORAGE -> StoragePermissionsPage(state, onRequestAllFilesAccess, onRequestMediaAudioPermission, subMod)
                SettingsPage.PLAYBACK -> PlaybackSettingsPage(state, onUpdateOutputConfig, onUpdateStopAfterCurrent, onUpdateCrossfadeMs, subMod)
                SettingsPage.OUTPUT -> AudioOutputPage(state.outputConfig, onUpdateOutputConfig, subMod)
                SettingsPage.DSP_EQ -> DspEqSettingsSection(
                    dspChain = state.dspChain,
                    savedChains = state.savedDspChains,
                    eqConfig = state.eqConfig,
                    onUpdateDspChain = onUpdateDspChain,
                    onSaveNamedChain = onSaveNamedDspChain,
                    onUpdateEq = onUpdateEq,
                    onImportAutoEqText = { raw ->
                        parseAutoEqText(raw)?.let(onUpdateEq)
                        onImportAutoEqText(raw)
                    },
                    modifier = subMod,
                )
                SettingsPage.PLUGINS -> PluginsManagerSection(
                    plugins = state.plugins,
                    externalPlugins = state.externalPlugins,
                    onTogglePlugin = onTogglePlugin,
                    onUpdatePluginSetting = onUpdatePluginSetting,
                    onRescanExternalPlugins = onRescanExternalPlugins,
                    onToggleExternalPlugin = onToggleExternalPlugin,
                    modifier = subMod,
                )
                SettingsPage.LAYOUT_THEME -> LayoutThemePage(state.themeConfig, onUpdateThemeConfig, onOpenLayoutEditor, onApplyPreset, subMod)
                SettingsPage.SCRIPTING -> ScriptingTesterPage(sampleTrack, subMod)
                SettingsPage.CONVERTER -> ConverterDefaultsPage(state, subMod)
                SettingsPage.LYRICS_SCROBBLER -> LyricsScrobblerPage(state, subMod)
                SettingsPage.HARDWARE_KEYS -> HardwareKeysPage(state, onUpdateHardwareKeys, subMod)
                SettingsPage.SLEEP_WAKELOCK -> SleepTimerPage(state, onUpdateKeepScreenOn, onStartSleepTimer, subMod)
                SettingsPage.LANGUAGE -> LanguageSwitcherPage(state.themeConfig.localeTag, onUpdateLocale, subMod)
                SettingsPage.ABOUT -> AboutLicensesPage(subMod)
            }
        }
    }
}

@Composable
private fun GeneralSettingsPage(
    state: SettingsUiState,
    onUpdateFollowCursor: (Boolean) -> Unit,
    modifier: Modifier,
) {
    var resume by remember { mutableStateOf(state.resumePlaybackOnStart) }
    var followCursor by remember(state.followCursor) { mutableStateOf(state.followCursor) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsToggle("Resume playback queue on startup", resume) { resume = it }
        SettingsToggle("Playback follows playlist cursor", followCursor) {
            followCursor = it
            onUpdateFollowCursor(it)
        }
        Text("Foonix mobile mirrors desktop Fooyin v0.16.2 layout, scripting, DSP, and library semantics.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LibrarySettingsPage(
    state: SettingsUiState,
    onAdd: () -> Unit,
    onRemove: (LibraryDirectory) -> Unit,
    onRescan: () -> Unit,
    modifier: Modifier,
) {
    var watch by remember { mutableStateOf(state.watchLibraryChanges) }
    var autoScan by remember { mutableStateOf(state.autoScanOnStartup) }
    var excludes by remember { mutableStateOf(state.excludePatterns) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAdd) { Text("Add Folder") }
            OutlinedButton(onClick = onRescan) { Text("Rescan Now") }
        }
        if (state.libraryDirs.isEmpty()) {
            Text(
                "No folders added — Rescan Now will scan device MediaStore audio, or tap Add Folder for specific directories/SD cards.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.libraryDirs.forEach { dir ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(dir.name, style = MaterialTheme.typography.titleSmall)
                        Text("${dir.path} · ${dir.trackCount} tracks${if (dir.isSaf) " (SAF)" else ""}", style = MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick = { onRemove(dir) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove folder")
                    }
                }
            }
        }
        SettingsToggle("Watch folders for changes", watch) { watch = it }
        SettingsToggle("Auto-scan on startup", autoScan) { autoScan = it }
        OutlinedTextField(value = excludes, onValueChange = { excludes = it }, label = { Text("Exclude patterns (;-separated)") }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun StoragePermissionsPage(state: SettingsUiState, onAllFiles: () -> Unit, onMediaAudio: () -> Unit, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Dual Storage Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Active mode: " + when {
                        state.hasAllFilesAccess -> "All Files Access (MANAGE_EXTERNAL_STORAGE) — Full CUE, archive, sidecar .lrc/.jpg, and tag write-back."
                        state.hasReadMediaAudio -> "Scoped Media + SAF Fallback — READ_MEDIA_AUDIO granted; add folders via SAF for write access."
                        else -> "Not yet granted — Choose a permission mode below."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Button(onClick = onAllFiles, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.hasAllFilesAccess) "All Files Access Granted" else "Grant All Files Access (Recommended)")
        }
        OutlinedButton(onClick = onMediaAudio, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.hasReadMediaAudio) "READ_MEDIA_AUDIO Granted" else "Use READ_MEDIA_AUDIO / SAF Fallback")
        }
    }
}

@Composable
private fun PlaybackSettingsPage(
    state: SettingsUiState,
    onUpdate: (OutputConfig) -> Unit,
    onUpdateStopAfterCurrent: (Boolean) -> Unit,
    onUpdateCrossfadeMs: (Int) -> Unit,
    modifier: Modifier,
) {
    val cfg = state.outputConfig
    var crossfade by remember(state.crossfadeMs) { mutableIntStateOf(state.crossfadeMs) }
    var fadeStop by remember { mutableIntStateOf(state.fadeOnStopMs) }
    var stopAfter by remember(state.stopAfterCurrent) { mutableStateOf(state.stopAfterCurrent) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsToggle("Gapless Playback", cfg.gaplessEnabled) { onUpdate(cfg.copy(gaplessEnabled = it)) }
        SettingsToggle("Stop After Current Track", stopAfter) {
            stopAfter = it
            onUpdateStopAfterCurrent(it)
        }
        Text("Crossfade: ${crossfade} ms")
        Slider(
            value = crossfade.toFloat(),
            onValueChange = {
                crossfade = it.toInt()
                onUpdateCrossfadeMs(crossfade)
            },
            valueRange = 0f..10000f,
        )
        Text("Fade on Pause: ${cfg.fadeOnPauseMs} ms")
        Slider(value = cfg.fadeOnPauseMs.toFloat(), onValueChange = { onUpdate(cfg.copy(fadeOnPauseMs = it.toInt())) }, valueRange = 0f..1000f)
        Text("Fade on Stop: $fadeStop ms")
        Slider(value = fadeStop.toFloat(), onValueChange = { fadeStop = it.toInt() }, valueRange = 0f..1000f)
        Text("Fade on Seek: ${cfg.fadeOnSeekMs} ms")
        Slider(value = cfg.fadeOnSeekMs.toFloat(), onValueChange = { onUpdate(cfg.copy(fadeOnSeekMs = it.toInt())) }, valueRange = 0f..500f)
        Text("ReplayGain Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ReplayGainMode.entries.forEach { rg ->
                FilterChip(
                    selected = cfg.replayGainMode == rg,
                    onClick = { onUpdate(cfg.copy(replayGainMode = rg)) },
                    label = { Text(rg.name.replace('_', ' ')) },
                )
            }
        }
        Text("ReplayGain Preamp: ${String.format("%+.1f dB", cfg.replayGainPreampDb)}")
        Slider(value = cfg.replayGainPreampDb, onValueChange = { onUpdate(cfg.copy(replayGainPreampDb = it)) }, valueRange = -12f..12f)
        SettingsToggle("Prevent Clipping (peak limit)", cfg.replayGainPreventClipping) { onUpdate(cfg.copy(replayGainPreventClipping = it)) }
    }
}

@Composable
private fun AudioOutputPage(cfg: OutputConfig, onUpdate: (OutputConfig) -> Unit, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Output Backend", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutputBackend.entries.forEach { backend ->
            Row(
                Modifier.fillMaxWidth().clickable { onUpdate(cfg.copy(backend = backend)) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = cfg.backend == backend, onClick = { onUpdate(cfg.copy(backend = backend)) })
                Text(backend.name.replace('_', ' '))
            }
        }
        Text("Sample Rate", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 44100, 48000, 88200, 96000, 192000).forEach { sr ->
                FilterChip(
                    selected = cfg.sampleRateHz == sr,
                    onClick = { onUpdate(cfg.copy(sampleRateHz = sr)) },
                    label = { Text(if (sr == 0) "Auto" else "${sr / 1000f}k".replace(".0k", "k")) },
                )
            }
        }
        Text("Bit Depth", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 16, 24, 32).forEach { bd ->
                FilterChip(
                    selected = cfg.bitDepth == bd,
                    onClick = { onUpdate(cfg.copy(bitDepth = bd)) },
                    label = { Text(if (bd == 0) "Auto" else "$bd-bit") },
                )
            }
        }
        Text("Buffer Size: ${if (cfg.bufferSizeFrames == 0) "Auto" else "${cfg.bufferSizeFrames} frames"}")
        Slider(value = cfg.bufferSizeFrames.toFloat(), onValueChange = { onUpdate(cfg.copy(bufferSizeFrames = it.toInt())) }, valueRange = 0f..8192f)
        SettingsToggle("Exclusive / Bit-Perfect Mode", cfg.exclusiveMode) { onUpdate(cfg.copy(exclusiveMode = it)) }
        SettingsToggle("TPDF Output Dither", cfg.ditherEnabled) { onUpdate(cfg.copy(ditherEnabled = it)) }
    }
}

@Composable
private fun LayoutThemePage(
    cfg: ThemeConfig,
    onUpdate: (ThemeConfig) -> Unit,
    onOpenLayoutEditor: () -> Unit,
    onApplyPreset: (String) -> Unit,
    modifier: Modifier,
) {
    val presets = listOf(
        "simple" to "Simple",
        "browser" to "Browser",
        "gallery" to "Gallery",
        "ember" to "Ember",
        "obsidian" to "Obsidian",
        "vision" to "Vision",
    )
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Theme Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ThemeMode.entries.forEach { m ->
                FilterChip(selected = cfg.mode == m, onClick = { onUpdate(cfg.copy(mode = m)) }, label = { Text(m.name) })
            }
        }
        SettingsToggle("Material You Dynamic Colors", cfg.useDynamicColors) { onUpdate(cfg.copy(useDynamicColors = it)) }
        SettingsToggle("Album-Art Dynamic Tinting", cfg.showCoverArtBlur) { onUpdate(cfg.copy(showCoverArtBlur = it)) }
        SettingsToggle("Compact Density Mode", cfg.compactMode) { onUpdate(cfg.copy(compactMode = it)) }
        OutlinedTextField(
            value = cfg.accentColorHex,
            onValueChange = { onUpdate(cfg.copy(accentColorHex = it)) },
            label = { Text("Custom Accent Hex") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Fooyin v0.16.2 Layout Presets (6)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        presets.forEach { (id, label) ->
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(label, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { onApplyPreset(id) }) { Text("Apply") }
                        OutlinedButton(onClick = onOpenLayoutEditor) { Text("Edit") }
                    }
                }
            }
        }
        Button(onClick = onOpenLayoutEditor, modifier = Modifier.fillMaxWidth()) {
            Text("Open Layout Editor")
        }
    }
}

@Composable
private fun ScriptingTesterPage(sampleTrack: Track?, modifier: Modifier) {
    val formatter = remember { TitleFormatter() }
    val testTrack = remember(sampleTrack) {
        sampleTrack ?: Track(
            id = 1L,
            path = "/storage/emulated/0/Music/Pink Floyd/Meddle/01. One of These Days.flac",
            title = "One of These Days",
            artists = listOf("Pink Floyd"),
            albumArtist = "Pink Floyd",
            album = "Meddle",
            trackNumber = "1",
            trackTotal = "6",
            year = 1971,
            durationMs = 357_000L,
            codec = "flac",
            bitDepth = 24,
            sampleRate = 96000,
            bitrate = 2940,
            genres = listOf("Progressive Rock"),
        )
    }
    var script by remember { mutableStateOf("[%album artist% - ]%album%[ (%year%)] / [%track%. ]%title% '['%codec% %bitrate% kbps']'") }
    val result = remember(script, testTrack) { formatter.format(script, testTrack) }

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = script,
            onValueChange = { script = it },
            label = { Text("Fooyin Title-Formatting Script") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Live Output", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(result, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
            }
        }
        Text("Cheat Sheet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            "%title%, %artist%, %album artist%, %album%, %track%, %totaltracks%, %disc%, %year%, %date%, %genre%, %length%, %codec%, %bitrate%, %samplerate%, %bitdepth%, %path%, %filename%, [optional], \$if(cond,a,b), \$upper(x), \$lower(x), \$num(n,len)",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        )
    }
}

@Composable
private fun ConverterDefaultsPage(state: SettingsUiState, modifier: Modifier) {
    var codec by remember { mutableStateOf(state.defaultConverterCodec) }
    var dir by remember { mutableStateOf(state.defaultConverterDir) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(value = codec, onValueChange = { codec = it }, label = { Text("Default Encoder Profile") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = dir, onValueChange = { dir = it }, label = { Text("Default Output Directory") }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun LyricsScrobblerPage(state: SettingsUiState, modifier: Modifier) {
    var autoFetch by remember { mutableStateOf(state.lyricsAutoFetch) }
    var autoQueue by remember { mutableStateOf(state.scrobblerAutoQueue) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsToggle("Auto-fetch synced lyrics from LRCLIB", autoFetch) { autoFetch = it }
        SettingsToggle("Queue scrobbles offline when disconnected", autoQueue) { autoQueue = it }
    }
}

@Composable
private fun HardwareKeysPage(
    state: SettingsUiState,
    onUpdateHardwareKeys: (Boolean) -> Unit,
    modifier: Modifier,
) {
    var doubleTapNext by remember(state.doubleTapVolumeNext) { mutableStateOf(state.doubleTapVolumeNext) }
    var longPressSeek by remember { mutableStateOf(state.longPressVolumeSeek) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsToggle("Volume button long-press skips track", doubleTapNext) {
            doubleTapNext = it
            onUpdateHardwareKeys(it)
        }
        SettingsToggle("Long-press volume buttons seek when screen off", longPressSeek) { longPressSeek = it }
        Text("Triple-tap play/pause restarts or goes to previous track.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SleepTimerPage(
    state: SettingsUiState,
    onUpdateKeepScreenOn: (Boolean) -> Unit,
    onStartTimer: (Int) -> Unit,
    modifier: Modifier,
) {
    var keepOn by remember(state.keepScreenOn) { mutableStateOf(state.keepScreenOn) }
    var selectedMin by remember(state.sleepTimerMinutes) { mutableIntStateOf(state.sleepTimerMinutes) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsToggle("Keep Screen On (WakeLock during playback)", keepOn) {
            keepOn = it
            onUpdateKeepScreenOn(it)
        }
        Text("Sleep Timer Countdown", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 15, 30, 45, 60, 90, 120).forEach { m ->
                FilterChip(
                    selected = selectedMin == m,
                    onClick = {
                        selectedMin = m
                        onStartTimer(m)
                    },
                    label = { Text(if (m == 0) "Off" else "${m}m") },
                )
            }
        }
    }
}

@Composable
private fun LanguageSwitcherPage(currentTag: String, onUpdateLocale: (String) -> Unit, modifier: Modifier) {
    LazyColumn(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(FoonixLocales.all, key = { it.tag.ifEmpty { "system" } }) { opt ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onUpdateLocale(opt.tag) }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = currentTag == opt.tag, onClick = { onUpdateLocale(opt.tag) })
                Column {
                    Text(opt.endonym, style = MaterialTheme.typography.bodyLarge)
                    Text(opt.englishName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun AboutLicensesPage(modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Foonix Mobile", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Based on Fooyin v0.16.2 · GPL-3.0", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Text("Android audio player with desktop-class library management, scripting, DSP, visualisers, converter, and plugin architecture.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Native & Open-Source Credits", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("• fooyin (GPL-3.0) — upstream design & architecture", style = MaterialTheme.typography.bodySmall)
                Text("• FFmpeg (LGPL-2.1/GPL-3.0) — universal audio decoding & transcoding", style = MaterialTheme.typography.bodySmall)
                Text("• libFLAC, WavPack, libebur128, SoXR — lossless, ReplayGain & resampling", style = MaterialTheme.typography.bodySmall)
                Text("• libarchive, Game_Music_Emu, libopenmpt, TagLib — archives, chiptunes & tagging", style = MaterialTheme.typography.bodySmall)
                Text("• AAudio / Oboe, Media3, Jetpack Compose Material 3 — Android audio & UI", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

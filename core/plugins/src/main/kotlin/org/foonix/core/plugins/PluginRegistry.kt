package org.foonix.core.plugins

import org.foonix.core.model.OutputBackend
import org.foonix.core.model.PluginCategory
import org.foonix.core.model.PluginDescriptor
import org.foonix.core.model.PluginSetting
import org.foonix.core.model.PluginSettingType

/**
 * Registry containing all 41 translated Fooyin v0.16.2 plugins plus dynamically registered
 * external companion plugins.
 */
object PluginRegistry {
    const val UPSTREAM_VERSION = "0.16.2"

    val builtInPlugins: List<FoonixPlugin> = buildList {
        // --- Outputs (6) ---
        add(
            output(
                id = "aaudio_low_latency",
                upstreamId = "alsa",
                name = "AAudio Low-Latency",
                description = "Direct low-latency Android AAudio output (translated from ALSA plugin).",
                backend = OutputBackend.AAUDIO_LOW_LATENCY,
                exclusive = true,
                priority = 10,
                settings = listOf(
                    PluginSetting("buffer_frames", "Buffer Size (frames)", type = PluginSettingType.INT, defaultValue = "0", minValue = 0f, maxValue = 8192f),
                    PluginSetting("exclusive", "Exclusive Mode", type = PluginSettingType.BOOLEAN, defaultValue = "false"),
                ),
            ),
        )
        add(
            output(
                id = "aaudio_balanced",
                upstreamId = "pipewire",
                name = "AAudio Balanced",
                description = "Balanced AAudio shared output with power efficiency (translated from PipeWire plugin).",
                backend = OutputBackend.AAUDIO_BALANCED,
                exclusive = false,
                priority = 20,
                settings = listOf(
                    PluginSetting("buffer_frames", "Buffer Size (frames)", type = PluginSettingType.INT, defaultValue = "256", minValue = 0f, maxValue = 8192f),
                ),
            ),
        )
        add(
            output(
                id = "opensl_es",
                upstreamId = "pulseaudio",
                name = "OpenSL ES",
                description = "Legacy OpenSL ES compatibility output (translated from PulseAudio plugin).",
                backend = OutputBackend.OPENSL_ES,
                exclusive = false,
                priority = 40,
            ),
        )
        add(
            output(
                id = "usb_dac_direct",
                upstreamId = "jack",
                name = "USB DAC High-Res",
                description = "Bit-perfect high-resolution USB DAC output (translated from JACK plugin).",
                backend = OutputBackend.USB_DAC_HIGH_RES,
                exclusive = true,
                priority = 30,
                settings = listOf(
                    PluginSetting("bit_depth", "Bit Depth", type = PluginSettingType.ENUM, defaultValue = "0", options = listOf("0", "16", "24", "32")),
                    PluginSetting("sample_rate", "Sample Rate (Hz)", type = PluginSettingType.INT, defaultValue = "0", minValue = 0f, maxValue = 384000f),
                ),
            ),
        )
        add(
            output(
                id = "audiotrack_pcm",
                upstreamId = "wasapi",
                name = "AudioTrack PCM",
                description = "Managed Android AudioTrack PCM pull-buffer output (translated from WASAPI plugin).",
                backend = OutputBackend.AUDIO_TRACK,
                exclusive = false,
                priority = 50,
            ),
        )
        add(
            output(
                id = "aaudio_power_save",
                upstreamId = "sdl",
                name = "AAudio Power-Save",
                description = "Large-buffer power-saving AAudio output (translated from SDL plugin).",
                backend = OutputBackend.AAUDIO_BALANCED,
                exclusive = false,
                priority = 60,
                settings = listOf(
                    PluginSetting("buffer_frames", "Buffer Size (frames)", type = PluginSettingType.INT, defaultValue = "2048", minValue = 512f, maxValue = 16384f),
                ),
            ),
        )

        // --- Decoders (10) ---
        add(decoder("flac", "flac", "FLAC Decoder", "Native libFLAC lossless audio decoder.", listOf("flac", "oga"), priority = 10))
        add(decoder("opus", "opus", "Opus Decoder", "Native libopus decoder.", listOf("opus"), priority = 20))
        add(decoder("vorbis", "vorbis", "Vorbis Decoder", "Native libvorbis Ogg decoder.", listOf("ogg", "oga"), priority = 30))
        add(decoder("mpg123", "mpg123", "MP3 / MPEG Decoder", "Native libmpg123 high-accuracy MP3 decoder.", listOf("mp3", "mp2", "mp1"), priority = 40))
        add(decoder("sndfile", "sndfile", "libsndfile Decoder", "WAV, AIFF, AU, CAF, FLAC, and PCM decoder via libsndfile.", listOf("wav", "aiff", "aif", "au", "caf", "w64"), priority = 50))
        add(decoder("openmpt", "openmpt", "OpenMPT Tracker Decoder", "Tracker module decoder (MOD, XM, IT, S3M, etc.).", listOf("mod", "xm", "it", "s3m", "mptm"), priority = 60))
        add(decoder("gme", "gme", "Game Music Emu Decoder", "Chiptune and console audio decoder (SPC, NSF, VGM, etc.).", listOf("spc", "nsf", "vgm", "vgz", "gbs", "gym", "hes", "kss", "sap", "ay"), priority = 70))
        add(decoder("rawaudio", "rawaudio", "Raw Audio Decoder", "Headerless raw PCM audio stream decoder.", listOf("raw", "pcm"), priority = 80))
        add(decoder("libarchive", "libarchive", "Archive Reader", "Virtual container reader for ZIP, 7z, RAR, and TAR archives.", listOf("zip", "7z", "rar", "tar", "gz", "bz2", "xz"), isArchive = true, priority = 90))
        add(decoder("cdda", "cdda", "CD Audio / CUE Subtracks", "Virtual CDDA & sample-accurate CUE sheet subtrack input.", listOf("cue", "cda"), isVirtualDisc = true, priority = 100))

        // --- DSP & Loudness (4) ---
        add(
            dsp(
                id = "equaliser",
                upstreamId = "equaliser",
                name = "Graphic Equaliser",
                description = "10/18/31-band biquad graphic & parametric equaliser.",
                nodeType = "equaliser",
                settings = listOf(
                    PluginSetting("band_count", "Bands", type = PluginSettingType.ENUM, defaultValue = "10", options = listOf("10", "18", "31")),
                    PluginSetting("preamp_db", "Preamp (dB)", type = PluginSettingType.FLOAT, defaultValue = "0.0", minValue = -20f, maxValue = 20f, step = 0.5f),
                ),
            ),
        )
        add(
            dsp(
                id = "soundtouch",
                upstreamId = "soundtouch",
                name = "SoundTouch Tempo & Pitch",
                description = "Independent tempo, pitch, and playback rate processing.",
                nodeType = "soundtouch",
                settings = listOf(
                    PluginSetting("tempo", "Tempo", type = PluginSettingType.FLOAT, defaultValue = "1.0", minValue = 0.5f, maxValue = 2.0f, step = 0.05f),
                    PluginSetting("pitch", "Pitch (semitones)", type = PluginSettingType.FLOAT, defaultValue = "0.0", minValue = -12f, maxValue = 12f, step = 0.5f),
                ),
            ),
        )
        add(
            dsp(
                id = "soxresampler",
                upstreamId = "soxresampler",
                name = "SoX Resampler",
                description = "High-precision libsoxr sample rate converter.",
                nodeType = "soxresampler",
                settings = listOf(
                    PluginSetting("target_rate", "Target Rate (Hz)", type = PluginSettingType.ENUM, defaultValue = "48000", options = listOf("44100", "48000", "88200", "96000", "176400", "192000")),
                    PluginSetting("quality", "Quality", type = PluginSettingType.ENUM, defaultValue = "HQ", options = listOf("QQ", "LQ", "MQ", "HQ", "VHQ")),
                ),
            ),
        )
        add(
            tool(
                id = "rgscanner",
                upstreamId = "rgscanner",
                name = "ReplayGain Scanner",
                description = "EBU R128 loudness & true-peak scanner via libebur128.",
                category = PluginCategory.TOOLS,
                actionId = "action_rg_scan",
            ),
        )

        // --- Visualisers (6) ---
        add(visualiser("oscilloscope", "oscilloscope", "Oscilloscope", "Real-time stereo waveform oscilloscope.", "oscilloscope"))
        add(visualiser("spectrogram", "spectrogram", "Spectrogram", "Scrolling FFT waterfall spectrogram.", "spectrogram"))
        add(visualiser("spectrum", "spectrum", "Spectrum Analyser", "Multi-band logarithmic FFT spectrum visualiser.", "spectrum"))
        add(visualiser("vumeter", "vumeter", "VU Meter", "Stereo Peak/RMS analog-style VU meter.", "vumeter"))
        add(visualiser("wavebar", "wavebar", "WaveBar Seekbar", "Cached track overview waveform seekbar.", "wavebar", targetFps = 30))
        add(visualiser("projectm", "projectm", "ProjectM Visualiser", "Reactive music visualiser (MilkDrop-style preset mode).", "projectm", targetFps = 60))

        // --- Tagging & FileOps (3) ---
        add(tool("tageditor", "tageditor", "Tag Editor", "Full metadata & artwork tag editor backed by TagLib.", PluginCategory.TAGGING, "action_tag_editor"))
        add(tool("quicktagger", "quicktagger", "QuickTagger", "One-tap preset metadata tagging macros.", PluginCategory.TAGGING, "action_quick_tag"))
        add(tool("fileops", "fileops", "File Operations", "Scripted Move, Copy, and Rename file organizer with dry-run preview.", PluginCategory.TOOLS, "action_file_ops"))

        // --- Online & Lyrics (3) ---
        add(integration("lyrics", "lyrics", "Lyrics Provider", "Embedded, local .lrc/.txt, and LRCLIB synced lyrics provider.", PluginCategory.LYRICS, "lyrics_service", requiresNetwork = true))
        add(integration("radiobrowser", "radiobrowser", "RadioBrowser", "Online radio search, favorites, ICY metadata, and stream recording.", PluginCategory.ONLINE, "radio_service", requiresNetwork = true))
        add(integration("scrobbler", "scrobbler", "Scrobbler", "Last.fm, Libre.fm, and ListenBrainz scrobbling with offline queue.", PluginCategory.ONLINE, "scrobble_service", requiresNetwork = true))

        // --- OS & Integrations (9) ---
        add(integration("mpris", "mpris", "MediaSession (MPRIS)", "Android Media3 MediaSession metadata & transport control bridge.", PluginCategory.SYSTEM, "media_session"))
        add(integration("mediacontrol", "mediacontrol", "Media Controls", "System notification & lock-screen playback controls.", PluginCategory.UI, "media_controls"))
        add(integration("thumbnailtoolbar", "thumbnailtoolbar", "PIP & Quick Actions", "Compact notification / widget / PiP quick transport actions.", PluginCategory.UI, "quick_actions"))
        add(integration("notify", "notify", "Track Notifications", "Configurable track-change & conversion toast/notification alerts.", PluginCategory.SYSTEM, "notifications"))
        add(integration("globalhotkeys", "globalhotkeys", "Hardware Keys & Gestures", "Volume button skip, headset hooks, and media key bindings.", PluginCategory.SYSTEM, "hardware_keys"))
        add(integration("sleepinhibitor", "sleepinhibitor", "WakeLock & Sleep Timer", "CPU WakeLock management and automatic sleep timer.", PluginCategory.SYSTEM, "wakelock"))
        add(integration("nowplaying", "nowplaying", "Now Playing Exporter", "Exports current track info to local file, Broadcast Intent, and HTTP JSON.", PluginCategory.SYSTEM, "now_playing_export"))
        add(integration("runservices", "runservices", "Run Services", "Execute Android Intents, Share sheets, and scripted URI templates.", PluginCategory.TOOLS, "run_services"))
        add(integration("discord", "discord", "Discord Rich Presence", "Optional Discord RPC bridge relay for Now Playing status.", PluginCategory.ONLINE, "discord_rpc", requiresNetwork = true))
    }

    private val externalPlugins = mutableMapOf<String, FoonixPlugin>()

    fun allPlugins(): List<FoonixPlugin> = builtInPlugins + externalPlugins.values

    fun findById(id: String): FoonixPlugin? =
        builtInPlugins.firstOrNull { it.id == id } ?: externalPlugins[id]

    fun findByUpstreamId(upstreamId: String): FoonixPlugin? =
        builtInPlugins.firstOrNull { it.upstreamId == upstreamId }

    fun byCategory(category: PluginCategory): List<FoonixPlugin> =
        allPlugins().filter { it.category == category }

    fun registerExternal(plugin: FoonixPlugin) {
        externalPlugins[plugin.id] = plugin
    }

    fun clearExternal() {
        externalPlugins.clear()
    }

    private fun output(
        id: String,
        upstreamId: String,
        name: String,
        description: String,
        backend: OutputBackend,
        exclusive: Boolean,
        priority: Int,
        settings: List<PluginSetting> = emptyList(),
    ): FoonixPlugin = BuiltInAudioOutputPlugin(
        id = id,
        upstreamId = upstreamId,
        backend = backend,
        supportsExclusiveMode = exclusive,
        defaultPriority = priority,
        descriptor = PluginDescriptor(
            id = id,
            name = name,
            version = UPSTREAM_VERSION,
            description = description,
            category = PluginCategory.OUTPUT,
            settings = settings,
        ),
    )

    private fun decoder(
        id: String,
        upstreamId: String,
        name: String,
        description: String,
        extensions: List<String>,
        isArchive: Boolean = false,
        isVirtualDisc: Boolean = false,
        priority: Int = 100,
    ): FoonixPlugin = BuiltInDecoderPlugin(
        id = id,
        upstreamId = upstreamId,
        supportedExtensions = extensions,
        isArchiveContainer = isArchive,
        isVirtualDisc = isVirtualDisc,
        defaultPriority = priority,
        descriptor = PluginDescriptor(
            id = id,
            name = name,
            version = UPSTREAM_VERSION,
            description = description,
            category = PluginCategory.INPUT,
            isConfigurable = false,
        ),
    )

    private fun dsp(
        id: String,
        upstreamId: String,
        name: String,
        description: String,
        nodeType: String,
        settings: List<PluginSetting> = emptyList(),
    ): FoonixPlugin = BuiltInDspPlugin(
        id = id,
        upstreamId = upstreamId,
        dspNodeType = nodeType,
        descriptor = PluginDescriptor(
            id = id,
            name = name,
            version = UPSTREAM_VERSION,
            description = description,
            category = PluginCategory.DSP,
            settings = settings,
        ),
    )

    private fun visualiser(
        id: String,
        upstreamId: String,
        name: String,
        description: String,
        widgetId: String,
        targetFps: Int = 60,
    ): FoonixPlugin = BuiltInVisualiserPlugin(
        id = id,
        upstreamId = upstreamId,
        widgetId = widgetId,
        targetFps = targetFps,
        descriptor = PluginDescriptor(
            id = id,
            name = name,
            version = UPSTREAM_VERSION,
            description = description,
            category = PluginCategory.VISUALISER,
            settings = listOf(
                PluginSetting("fps", "Target FPS", type = PluginSettingType.INT, defaultValue = targetFps.toString(), minValue = 15f, maxValue = 120f),
            ),
        ),
    )

    private fun tool(
        id: String,
        upstreamId: String,
        name: String,
        description: String,
        category: PluginCategory,
        actionId: String,
    ): FoonixPlugin = BuiltInToolPlugin(
        id = id,
        upstreamId = upstreamId,
        actionId = actionId,
        descriptor = PluginDescriptor(
            id = id,
            name = name,
            version = UPSTREAM_VERSION,
            description = description,
            category = category,
        ),
    )

    private fun integration(
        id: String,
        upstreamId: String,
        name: String,
        description: String,
        category: PluginCategory,
        capability: String,
        requiresNetwork: Boolean = false,
    ): FoonixPlugin = BuiltInIntegrationPlugin(
        id = id,
        upstreamId = upstreamId,
        androidCapability = capability,
        requiresNetwork = requiresNetwork,
        descriptor = PluginDescriptor(
            id = id,
            name = name,
            version = UPSTREAM_VERSION,
            description = description,
            category = category,
        ),
    )
}

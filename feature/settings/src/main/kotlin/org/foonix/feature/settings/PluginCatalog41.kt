package org.foonix.feature.settings

import org.foonix.core.model.PluginCategory
import org.foonix.core.model.PluginDescriptor
import org.foonix.core.model.PluginSetting
import org.foonix.core.model.PluginSettingType

data class FooyinPluginEntry(
    val descriptor: PluginDescriptor,
    val upstreamName: String,
)

data class ExternalPluginInfo(
    val packageName: String,
    val name: String,
    val version: String,
    val kind: String, // "Companion APK" or "Script Plugin"
    val enabled: Boolean = true,
)

/**
 * Complete registry of all 41 Fooyin v0.16.2 plugins grouped by category.
 */
object PluginCatalog41 {
    val allPlugins: List<FooyinPluginEntry> = listOf(
        // OUTPUT (5)
        entry("out_aaudio_ll", "AAudio Low-Latency", "alsa / aaudio", PluginCategory.OUTPUT, "Ultra-low latency native Android AAudio output.",
            listOf(bool("exclusive", "Exclusive / MMAP mode", true), enum("perf", "Performance mode", "LOW_LATENCY", listOf("LOW_LATENCY", "NONE", "POWER_SAVING")))),
        entry("out_aaudio_bal", "AAudio Balanced", "aaudio", PluginCategory.OUTPUT, "Balanced battery & latency AAudio output backend.",
            listOf(int("buffer_ms", "Target buffer (ms)", 40, 10f, 200f))),
        entry("out_usb_dac", "USB DAC High-Res", "usb_dac", PluginCategory.OUTPUT, "Direct USB audio class high-resolution DAC output.",
            listOf(bool("bit_perfect", "Bit-perfect bypass resampling", true), bool("dsd_dop", "DoP (DSD over PCM)", true))),
        entry("out_opensl", "OpenSL ES", "opensl", PluginCategory.OUTPUT, "Legacy low-latency native audio output.", emptyList()),
        entry("out_audiotrack", "AudioTrack", "audiotrack", PluginCategory.OUTPUT, "Maximum compatibility Android AudioTrack backend.", emptyList()),

        // INPUT (10)
        entry("in_ffmpeg", "FFmpeg Decoder", "ffmpeg", PluginCategory.INPUT, "Universal decoder (MP3, AAC, Opus, Vorbis, ALAC, WMA, APE, etc.).",
            listOf(bool("hw_accel", "Hardware decoding when available", false))),
        entry("in_flac", "FLAC Native", "flac", PluginCategory.INPUT, "Reference libFLAC lossless decoder with MD5 integrity checks.", emptyList()),
        entry("in_cue", "CUE Sheet Parser", "cue", PluginCategory.INPUT, "Virtual track splitting from embedded and external CUE sheets.",
            listOf(enum("charset", "Fallback encoding", "UTF-8", listOf("UTF-8", "Shift_JIS", "GB18030", "Windows-1252")))),
        entry("in_archive", "Archive Reader", "libarchive", PluginCategory.INPUT, "Play directly inside ZIP, 7z, RAR, and TAR archives.",
            listOf(int("cache_mb", "Extraction cache (MB)", 128, 16f, 1024f))),
        entry("in_gme", "Game Music Emu", "gme", PluginCategory.INPUT, "Chiptune formats: NSF, SPC, VGM, HES, GBS, AY, SAP.",
            listOf(int("loop_count", "Default loops", 2, 1f, 10f))),
        entry("in_openmpt", "OpenMPT Tracker", "libopenmpt", PluginCategory.INPUT, "MOD, XM, IT, S3M, MPTM tracker module decoder.",
            listOf(int("interp", "Interpolation taps", 4, 1f, 8f))),
        entry("in_wavpack", "WavPack", "wavpack", PluginCategory.INPUT, "Lossless and hybrid lossy WavPack (.wv/.wvc) decoder.", emptyList()),
        entry("in_rawaudio", "Raw PCM / DSD", "rawaudio", PluginCategory.INPUT, "DSF, DFF (DSD64–DSD512) and raw PCM playback.",
            listOf(enum("dsd_mode", "DSD conversion", "PCM_64", listOf("DOP", "PCM_64", "PCM_128")))),
        entry("in_vgmstream", "VGMStream", "vgmstream", PluginCategory.INPUT, "Video game streamed audio formats.", emptyList()),
        entry("in_midi", "MIDI / FluidSynth", "fluidsynth", PluginCategory.INPUT, "SoundFont (.sf2) MIDI playback synthesizer.",
            listOf(path("soundfont", "SoundFont (.sf2) path", ""))),

        // DSP (6)
        entry("dsp_eq", "Equaliser", "equaliser", PluginCategory.DSP, "10/18/31-band Graphic & Parametric EQ with AutoEQ presets.",
            listOf(bool("auto_preamp", "Auto headroom preamp", true))),
        entry("dsp_crossfeed", "Crossfeed (BS2B)", "crossfeed", PluginCategory.DSP, "Bauer stereophonic-to-binaural headphone crossfeed.",
            listOf(int("cutoff_hz", "Cutoff (Hz)", 700, 300f, 1000f), float("feed_db", "Feed level (dB)", 4.5f, 1f, 15f))),
        entry("dsp_resampler", "Resampler (SoXR)", "resampler", PluginCategory.DSP, "High-precision sample rate conversion via libsoxr.",
            listOf(enum("quality", "SoXR quality", "HIGH", listOf("QUICK", "LOW", "MEDIUM", "HIGH", "VERY_HIGH")))),
        entry("dsp_skipsilence", "Skip Silence", "skipsilence", PluginCategory.DSP, "Automatically trim leading, trailing, or long silences.",
            listOf(float("threshold_db", "Threshold (dB)", -48f, -80f, -20f), int("min_ms", "Min silence (ms)", 500, 100f, 5000f))),
        entry("dsp_limiter", "Limiter / Compressor", "limiter", PluginCategory.DSP, "Peak safety limiter and soft dynamic range compressor.",
            listOf(float("ceiling_db", "Ceiling (dB)", -0.5f, -6f, 0f))),
        entry("dsp_balance", "Stereo Balance & Mono", "balance", PluginCategory.DSP, "Channel balance, swap L/R, and mono downmix DSP.",
            listOf(float("pan", "Balance (-1..1)", 0f, -1f, 1f), bool("mono", "Sum to mono", false))),

        // VISUALISER (6)
        entry("vis_spectrum", "Spectrum Analyser", "spectrum", PluginCategory.VISUALISER, "Log-frequency bar, line, and mirror FFT analyser.", emptyList()),
        entry("vis_spectrogram", "Spectrogram", "spectrogram", PluginCategory.VISUALISER, "Scrolling time-frequency heatmap (Magma/Viridis/Plasma).", emptyList()),
        entry("vis_oscilloscope", "Oscilloscope", "oscilloscope", PluginCategory.VISUALISER, "Stereo/mono triggered waveform with phosphor glow.", emptyList()),
        entry("vis_vumeter", "VU Meter", "vumeter", PluginCategory.VISUALISER, "Analog needle gauge and segmented Peak/RMS LED bars.", emptyList()),
        entry("vis_wavebar", "WaveBar Seekbar", "wavebar", PluginCategory.VISUALISER, "Cached RMS + peak waveform seekbar.", emptyList()),
        entry("vis_projectm", "ProjectM / MilkDrop", "projectm", PluginCategory.VISUALISER, "OpenGL ES 3.0 audio-reactive GLSL/.milk visualiser.",
            listOf(path("preset_dir", "User preset directory", ""), int("cycle_sec", "Auto-cycle (sec)", 20, 5f, 180f))),

        // LIBRARY (3)
        entry("lib_filters", "Library Filters", "filters", PluginCategory.LIBRARY, "Multi-pane Genre / Artist / Album facet filters.", emptyList()),
        entry("lib_autoplaylist", "Auto-Playlists", "autoplaylist", PluginCategory.LIBRARY, "Dynamic query-driven smart playlists.", emptyList()),
        entry("lib_watcher", "Directory Watcher", "watcher", PluginCategory.LIBRARY, "Automatic library rescan on filesystem changes.",
            listOf(int("debounce_sec", "Debounce (sec)", 5, 1f, 60f))),

        // LYRICS (2)
        entry("lyr_lyrics", "Synced Lyrics", "lyrics", PluginCategory.LYRICS, "Embedded, sidecar .lrc, and LRCLIB synced lyrics viewer.",
            listOf(bool("online_fetch", "Fetch from LRCLIB", true))),
        entry("lyr_karaoke", "Karaoke Word-Sync", "karaoke", PluginCategory.LYRICS, "Enhanced syllable/word-level LRC highlighting.", emptyList()),

        // ONLINE (2)
        entry("onl_radio", "Radio Browser", "radiobrowser", PluginCategory.ONLINE, "Browse and stream radio-browser.info internet stations.", emptyList()),
        entry("onl_scrobbler", "Scrobbler", "scrobbler", PluginCategory.ONLINE, "Last.fm, Libre.fm, and ListenBrainz scrobbling with offline queue.", emptyList()),

        // TAGGING (2)
        entry("tag_editor", "Tag Editor", "tageditor", PluginCategory.TAGGING, "Batch metadata, custom fields, cover art, and MusicBrainz.", emptyList()),
        entry("tag_quicktag", "QuickTagger", "quicktag", PluginCategory.TAGGING, "One-tap preset tag chips and rules.", emptyList()),

        // TOOLS (3)
        entry("tool_fileops", "File Operations", "fileops", PluginCategory.TOOLS, "Move, copy, rename, and organize with dry-run preview.", emptyList()),
        entry("tool_replaygain", "ReplayGain Scanner", "replaygain", PluginCategory.TOOLS, "EBU R128 track & album loudness scanner and tag writer.", emptyList()),
        entry("tool_verifier", "Track Verifier", "verifier", PluginCategory.TOOLS, "Decode-integrity, truncation, and MD5 verification.", emptyList()),

        // SYSTEM & UI (2)
        entry("sys_export", "MPRIS / Media3 & Export", "mpris", PluginCategory.SYSTEM, "System media controls, broadcasts, file & HTTP JSON export.", emptyList()),
        entry("ui_services", "Run Services & Presence", "notify", PluginCategory.UI, "Custom intents/URI templates and Discord Rich Presence relay.", emptyList()),
    )

    private fun entry(
        id: String,
        name: String,
        upstream: String,
        category: PluginCategory,
        desc: String,
        settings: List<PluginSetting>,
    ) = FooyinPluginEntry(
        descriptor = PluginDescriptor(
            id = id,
            name = name,
            description = desc,
            category = category,
            settings = settings,
            isConfigurable = settings.isNotEmpty(),
        ),
        upstreamName = upstream,
    )

    private fun bool(key: String, title: String, def: Boolean) =
        PluginSetting(key, title, type = PluginSettingType.BOOLEAN, defaultValue = def.toString())

    private fun int(key: String, title: String, def: Int, min: Float, max: Float) =
        PluginSetting(key, title, type = PluginSettingType.INT, defaultValue = def.toString(), minValue = min, maxValue = max)

    private fun float(key: String, title: String, def: Float, min: Float, max: Float) =
        PluginSetting(key, title, type = PluginSettingType.FLOAT, defaultValue = def.toString(), minValue = min, maxValue = max)

    private fun enum(key: String, title: String, def: String, opts: List<String>) =
        PluginSetting(key, title, type = PluginSettingType.ENUM, defaultValue = def, options = opts)

    private fun path(key: String, title: String, def: String) =
        PluginSetting(key, title, type = PluginSettingType.PATH, defaultValue = def)
}

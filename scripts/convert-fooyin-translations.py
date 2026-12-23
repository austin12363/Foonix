#!/usr/bin/env python3
"""Convert Fooyin v0.16.2 Qt .ts translation files into Android resources.

Downloads (or reads from --source-dir / --cache-dir) all 30 upstream
fooyin_*.ts files from tag v0.16.2, converts them into Android strings.xml
files under app/src/main/res/values*/strings.xml, appends Foonix Android-
specific strings to the base values/strings.xml, writes
app/src/main/res/xml/locales_config.xml, and validates every output file.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import hashlib
import pathlib
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET
from typing import Dict, List, Optional, Tuple

UPSTREAM_BASE_URL = (
    "https://raw.githubusercontent.com/fooyin/fooyin/v0.16.2/data/translations"
)

# All 30 upstream Fooyin v0.16.2 locales.
UPSTREAM_LOCALES: List[str] = [
    "af", "ca", "cs", "de", "el", "en", "en_GB", "en_US", "es", "fi",
    "fr", "id", "ie", "it", "ja", "lt", "nb_NO", "nl", "pl", "pt",
    "pt_BR", "ru", "sk", "sv", "ta", "th", "tr", "uk", "zh_CN", "zh_Hant",
]

# Upstream locale -> Android res directory name.
# Note: fooyin_ie.ts has language="ie" and contains Interlingue (Occidental)
# strings (e.g. "Biblioteca", "Reproduction", "Parametres"), so values-ie.
# Note: Android uses legacy "values-in" for Indonesian while locales_config uses "id".
RES_DIR_MAP: Dict[str, str] = {
    "en": "values",
    "id": "values-in",
    "ie": "values-ie",
    "zh_CN": "values-zh-rCN",
    "zh_Hant": "values-zh-rTW",
    "pt_BR": "values-pt-rBR",
    "nb_NO": "values-nb-rNO",
    "en_GB": "values-en-rGB",
    "en_US": "values-en-rUS",
}

# Upstream locale -> BCP-47 locale tag for res/xml/locales_config.xml.
BCP47_MAP: Dict[str, str] = {
    "zh_CN": "zh-CN",
    "zh_Hant": "zh-TW",
    "pt_BR": "pt-BR",
    "nb_NO": "nb-NO",
    "en_GB": "en-GB",
    "en_US": "en-US",
}

# Qt numerusform quantity labels per locale.
PLURAL_QUANTITIES: Dict[str, List[str]] = {
    "af": ["other"],
    "id": ["other"],
    "ja": ["other"],
    "th": ["other"],
    "tr": ["other"],
    "zh_CN": ["other"],
    "zh_Hant": ["other"],
    "cs": ["one", "few", "other"],
    "sk": ["one", "few", "other"],
    "lt": ["one", "few", "other"],
    "pl": ["one", "few", "many"],
    "ru": ["one", "few", "many"],
    "uk": ["one", "few", "many"],
}

# Branding replacements: only user-facing app title / action strings.
# Preserves credit/license/URL/Flatpak/file-extension references to fooyin.
BRAND_EXACT_SKIP_SUBSTRINGS = (
    "org.fooyin.fooyin",
    "github.com/fooyin",
    "fooyin.org",
    "*.fyl",
    "*.fycp",
    "*.fyt",
    "*.fyplugin",
    "flatpak",
    "Flatpak",
    "plugin API",
    "fooyin plugin",
    "Fooyin or Fusion",
    "Fooyin style",
    "Select Fooyin above",
    "Builds a clickable link",
)

BRAND_PATTERNS: List[Tuple[re.Pattern[str], str]] = [
    (re.compile(r"\bAbout fooyin\b"), "About Foonix"),
    (re.compile(r"\bQuit fooyin\b"), "Quit Foonix"),
    (re.compile(r"\bfooyin is running\b"), "Foonix is running"),
    (re.compile(r"\bfooyin version\b"), "Foonix version"),
    (re.compile(r"\bDelay opening fooyin\b"), "Delay opening Foonix"),
    (re.compile(r"\bStart fooyin without\b"), "Start Foonix without"),
    (re.compile(r"\bnot a fooyin theme file\b"), "not a Foonix theme file"),
    (re.compile(r"\bbetween fooyin ratings\b"), "between Foonix ratings"),
    (re.compile(r"\bfooyin[’']s default POPM\b"), "Foonix’s default POPM"),
    (re.compile(r"\bMap fooyin ratings\b"), "Map Foonix ratings"),
    (re.compile(r"\bwhen fooyin draws\b"), "when Foonix draws"),
]

# Regex for valid Android resource names.
RES_NAME_RE = re.compile(r"^[a-z][a-z0-9_]*$")
# Regex for valid printf/Android format specifiers in non-`formatted="false"` strings.
VALID_FMT_RE = re.compile(r"%(?:%|[1-9][0-9]*\$[sdif]|[sdif])")
# Qt accelerator mnemonic: single '&' directly before a letter (not whitespace/entity).
QT_MNEMONIC_RE = re.compile(r"&(?=[A-Za-z\u00C0-\u024F\u0370-\u03FF\u0400-\u04FF])")
# Qt positional placeholder: %1..%9 or %L1..%L9 (not preceded by '%').
QT_POS_RE = re.compile(r"(?<!%)%L?([1-9])(?![0-9])")
# Qt numerus placeholder: %Ln or %n (not preceded by '%', not followed by alnum).
QT_NUM_RE = re.compile(r"(?<!%)%L?n(?![A-Za-z0-9_])")
# Leading HTML tags stripped when generating slugs.
HTML_TAG_RE = re.compile(r"<[^>]+>")


# ---------------------------------------------------------------------------
# Foonix Android-specific strings (appended to values/strings.xml)
# ---------------------------------------------------------------------------
FOONIX_STRINGS: List[Tuple[str, List[Tuple[str, str, bool]]]] = [
    ("App identity & branding", [
        ("app_name", "Foonix", False),
        ("foonix_tagline", "Modular audiophile music player for Android", False),
        ("foonix_based_on", "Based on Fooyin v0.16.2", False),
    ]),
    ("Navigation", [
        ("nav_library", "Library", False),
        ("nav_playlists", "Playlists", False),
        ("nav_now_playing", "Now Playing", False),
        ("nav_queue", "Queue", False),
        ("nav_search", "Search", False),
        ("nav_folders", "Folders", False),
        ("nav_converter", "Converter", False),
        ("nav_equaliser", "Equaliser", False),
        ("nav_dsp", "DSP Chain", False),
        ("nav_visualiser", "Visualiser", False),
        ("nav_tools", "Tools", False),
        ("nav_plugins", "Plugins", False),
        ("nav_layout", "Layout", False),
        ("nav_settings", "Settings", False),
        ("nav_about", "About", False),
        ("nav_open_drawer", "Open navigation menu", False),
        ("nav_navigate_up", "Navigate up", False),
    ]),
    ("Common actions & states", [
        ("action_ok", "OK", False),
        ("action_cancel", "Cancel", False),
        ("action_apply", "Apply", False),
        ("action_save", "Save", False),
        ("action_delete", "Delete", False),
        ("action_reset", "Reset", False),
        ("action_close", "Close", False),
        ("action_retry", "Retry", False),
        ("action_enable", "Enable", False),
        ("action_disable", "Disable", False),
        ("action_configure", "Configure", False),
        ("action_export", "Export", False),
        ("action_import", "Import", False),
        ("action_scan_library", "Scan library", False),
        ("action_rescan", "Rescan", False),
        ("action_play_all", "Play all", False),
        ("action_shuffle_all", "Shuffle all", False),
        ("action_add_to_queue", "Add to queue", False),
        ("action_add_to_playlist", "Add to playlist", False),
        ("state_loading", "Loading…", False),
        ("state_empty_library", "No music tracks found yet. Add a folder to scan your library.", False),
        ("state_scanning", "Scanning library…", False),
        ("state_scan_progress", "Scanned %1$d tracks (%2$s)", False),
    ]),
    ("Storage permissions (Dual Storage Mode)", [
        ("storage_title", "Music Storage Access", False),
        ("storage_mode_all_files", "All Files Access (Direct POSIX)", False),
        ("storage_mode_saf", "Media & Folder Access (SAF Fallback)", False),
        ("storage_rationale_title", "Grant Storage Access", False),
        ("storage_rationale_manage_external", "Foonix works best with All Files Access so TagLib, FFmpeg, CUE sheets, and archive formats (ZIP/RAR/7Z) can read and write audio files directly at native speed.", False),
        ("storage_rationale_media_audio", "Allow Foonix to access audio files on your device so it can discover and play your music library.", False),
        ("storage_rationale_saf_fallback", "Alternatively, pick specific music folders using the Android folder picker (Storage Access Framework).", False),
        ("storage_grant_all_files", "Enable All Files Access", False),
        ("storage_grant_media_permission", "Allow Audio Access", False),
        ("storage_pick_folder", "Choose Music Folder", False),
        ("storage_add_folder", "Add Library Folder", False),
        ("storage_remove_folder", "Remove Folder", False),
        ("storage_status_granted", "Storage access granted", False),
        ("storage_status_denied", "Storage access required to scan music", False),
        ("storage_status_limited", "Using scoped folder access (some archive/CUE writes may be limited)", False),
        ("storage_open_settings", "Open App Settings", False),
        ("storage_notifications_rationale", "Allow notifications for media playback controls and audio conversion progress.", False),
    ]),
    ("Audio Output plugins & settings", [
        ("audio_output_title", "Audio Output", False),
        ("audio_output_aaudio_low_latency", "AAudio Low-Latency", False),
        ("audio_output_aaudio_low_latency_desc", "Direct Oboe/AAudio exclusive fast-path output for minimal latency", False),
        ("audio_output_aaudio_balanced", "AAudio Balanced", False),
        ("audio_output_aaudio_balanced_desc", "Stable Oboe/AAudio output tuned for power efficiency and gapless playback", False),
        ("audio_output_usb_dac_hires", "USB DAC High-Res", False),
        ("audio_output_usb_dac_hires_desc", "Direct high-resolution USB audio output bypassing system resampling when supported", False),
        ("audio_output_opensl_es", "OpenSL ES", False),
        ("audio_output_opensl_es_desc", "Legacy native audio backend for older or quirked Android devices", False),
        ("audio_output_audiotrack", "AudioTrack", False),
        ("audio_output_audiotrack_desc", "Standard Android AudioTrack output for broad Bluetooth and HDMI compatibility", False),
        ("audio_output_sample_rate", "Sample rate", False),
        ("audio_output_sample_rate_auto", "Follow source", False),
        ("audio_output_bit_depth", "Bit depth", False),
        ("audio_output_buffer_size", "Buffer size", False),
        ("audio_output_exclusive_mode", "Exclusive mode", False),
        ("audio_output_bit_perfect", "Bit-perfect passthrough", False),
        ("audio_output_gapless", "Gapless playback", False),
        ("audio_output_resampler_quality", "SoXR resampler quality", False),
        ("audio_output_active_device", "Active output: %1$s", False),
        ("audio_output_format_info", "%1$s • %2$s Hz • %3$s-bit", False),
    ]),
    ("Plugin categories", [
        ("plugins_title", "Plugins", False),
        ("plugins_subtitle", "Enable, disable, and configure all 40 Foonix modules", False),
        ("plugins_category_output", "Audio Output", False),
        ("plugins_category_decoder", "Input & Decoders", False),
        ("plugins_category_dsp", "DSP & Audio Effects", False),
        ("plugins_category_visualiser", "Visualisers", False),
        ("plugins_category_tools", "Tools & Services", False),
        ("plugins_count_enabled", "%1$d of %2$d enabled", False),
        ("plugins_builtin_badge", "Built-in", False),
        ("plugins_restart_required", "Restart playback for this plugin change to take effect", False),
    ]),
    ("Plugins — Audio Output (5)", [
        ("plugin_output_aaudio_ll_name", "AAudio Low-Latency", False),
        ("plugin_output_aaudio_ll_desc", "Oboe low-latency AAudio output backend", False),
        ("plugin_output_aaudio_bal_name", "AAudio Balanced", False),
        ("plugin_output_aaudio_bal_desc", "Oboe balanced AAudio output for smooth gapless playback", False),
        ("plugin_output_usb_dac_name", "USB DAC High-Res", False),
        ("plugin_output_usb_dac_desc", "High-resolution USB DAC output backend", False),
        ("plugin_output_opensles_name", "OpenSL ES", False),
        ("plugin_output_opensles_desc", "OpenSL ES native compatibility output backend", False),
        ("plugin_output_audiotrack_name", "AudioTrack", False),
        ("plugin_output_audiotrack_desc", "Android AudioTrack output backend", False),
    ]),
    ("Plugins — Input & Decoders (10)", [
        ("plugin_dec_ffmpeg_name", "FFmpeg Decoder", False),
        ("plugin_dec_ffmpeg_desc", "Decodes FLAC, ALAC, AAC, MP3, WMA, APE, TAK, Musepack, AC3, DTS, and more", False),
        ("plugin_dec_taglib_name", "TagLib Metadata", False),
        ("plugin_dec_taglib_desc", "Reads and writes ID3v2, Vorbis Comment, MP4, APE, and FLAC tags plus embedded artwork", False),
        ("plugin_dec_sndfile_name", "libsndfile Decoder", False),
        ("plugin_dec_sndfile_desc", "High-precision PCM decoding for WAV, AIFF, AU, CAF, and RF64 files", False),
        ("plugin_dec_mpg123_name", "libmpg123 Decoder", False),
        ("plugin_dec_mpg123_desc", "Fast, gapless MPEG Layer 1/2/3 audio decoder", False),
        ("plugin_dec_openmpt_name", "libopenmpt Tracker", False),
        ("plugin_dec_openmpt_desc", "Plays MOD, XM, S3M, IT, MPTM, and tracker module formats", False),
        ("plugin_dec_gme_name", "libgme Chiptune", False),
        ("plugin_dec_gme_desc", "Plays retro game music formats including SPC, NSF, VGM, GYM, GBS, and HES", False),
        ("plugin_dec_archive_name", "libarchive VFS", False),
        ("plugin_dec_archive_desc", "Reads audio tracks directly from ZIP, TAR, 7Z, and RAR archives", False),
        ("plugin_dec_wavpack_name", "WavPack Decoder", False),
        ("plugin_dec_wavpack_desc", "Lossless, hybrid, and DSD WavPack (.wv) audio support", False),
        ("plugin_dec_xiph_name", "Xiph Codecs (FLAC/Ogg/Opus)", False),
        ("plugin_dec_xiph_desc", "Native FLAC, Ogg Vorbis, and Opus container/codec support", False),
        ("plugin_dec_cue_name", "CUE Sheet Splitter", False),
        ("plugin_dec_cue_desc", "Parses single-file album images with CUE sheets into virtual subtracks", False),
    ]),
    ("Plugins — DSP & Audio Effects (8)", [
        ("plugin_dsp_equaliser_name", "Equaliser", False),
        ("plugin_dsp_equaliser_desc", "10-band and 31-band graphic/parametric equaliser with presets", False),
        ("plugin_dsp_replaygain_name", "ReplayGain", False),
        ("plugin_dsp_replaygain_desc", "Applies track or album loudness normalisation with pre-amp and limiter", False),
        ("plugin_dsp_crossfade_name", "Crossfade", False),
        ("plugin_dsp_crossfade_desc", "Smoothly fades between consecutive tracks and manual skips", False),
        ("plugin_dsp_soxr_name", "SoXR Resampler", False),
        ("plugin_dsp_soxr_desc", "High-quality sample rate conversion powered by libsoxr", False),
        ("plugin_dsp_soundtouch_name", "SoundTouch Tempo & Pitch", False),
        ("plugin_dsp_soundtouch_desc", "Independent playback speed, tempo, and pitch shifting", False),
        ("plugin_dsp_skip_silence_name", "Skip Silence", False),
        ("plugin_dsp_skip_silence_desc", "Detects and trims leading, trailing, or extended silent passages", False),
        ("plugin_dsp_channel_mix_name", "Channel Mixer & Balance", False),
        ("plugin_dsp_channel_mix_desc", "Stereo balance, mono downmix, channel swap, and phase inversion", False),
        ("plugin_dsp_limiter_name", "Soft Clipper & Limiter", False),
        ("plugin_dsp_limiter_desc", "Prevents digital clipping on high-gain DSP chains", False),
    ]),
    ("Plugins — Visualisers (6)", [
        ("plugin_vis_spectrum_name", "Spectrum", False),
        ("plugin_vis_spectrum_desc", "Real-time FFT frequency bar and curve spectrum analyser", False),
        ("plugin_vis_spectrogram_name", "Spectrogram", False),
        ("plugin_vis_spectrogram_desc", "Scrolling time-frequency heat map visualisation", False),
        ("plugin_vis_oscilloscope_name", "Oscilloscope", False),
        ("plugin_vis_oscilloscope_desc", "Live stereo waveform oscilloscope display", False),
        ("plugin_vis_vumeter_name", "VU Meter", False),
        ("plugin_vis_vumeter_desc", "Analog needle and LED bar peak/RMS level meters", False),
        ("plugin_vis_wavebar_name", "WaveBar", False),
        ("plugin_vis_wavebar_desc", "Cached seekable full-track waveform progress bar", False),
        ("plugin_vis_projectm_name", "ProjectM", False),
        ("plugin_vis_projectm_desc", "OpenGL ES Milkdrop preset music visualiser", False),
    ]),
    ("Plugins — Tools & Services (11)", [
        ("plugin_tool_tageditor_name", "TagEditor", False),
        ("plugin_tool_tageditor_desc", "Full batch audio metadata and embedded artwork editor", False),
        ("plugin_tool_quicktagger_name", "QuickTagger", False),
        ("plugin_tool_quicktagger_desc", "One-tap preset tagging for ratings, moods, and custom fields", False),
        ("plugin_tool_fileops_name", "FileOps", False),
        ("plugin_tool_fileops_desc", "Move, copy, and rename audio files using title-formatting scripts", False),
        ("plugin_tool_replaygain_name", "ReplayGain Scanner", False),
        ("plugin_tool_replaygain_desc", "ITU-R BS.1770 / EBU R128 track and album loudness scanner", False),
        ("plugin_tool_radiobrowser_name", "RadioBrowser", False),
        ("plugin_tool_radiobrowser_desc", "Discover, stream, and bookmark internet radio stations", False),
        ("plugin_tool_scrobbler_name", "Scrobbler", False),
        ("plugin_tool_scrobbler_desc", "Offline-queued Last.fm and ListenBrainz scrobbling", False),
        ("plugin_tool_lyrics_name", "Lyrics", False),
        ("plugin_tool_lyrics_desc", "Synchronised LRC and plain-text lyrics viewer and fetcher", False),
        ("plugin_tool_nowplaying_name", "NowPlaying", False),
        ("plugin_tool_nowplaying_desc", "MediaSession, lock screen, notification, and widget metadata bridge", False),
        ("plugin_tool_runservices_name", "RunServices", False),
        ("plugin_tool_runservices_desc", "Launch Android intents or custom share/view actions on tracks", False),
        ("plugin_tool_discord_name", "Discord", False),
        ("plugin_tool_discord_desc", "Rich Presence integration showing your currently playing track", False),
        ("plugin_tool_trackverifier_name", "TrackVerifier", False),
        ("plugin_tool_trackverifier_desc", "Verifies audio stream integrity, CRC, and decode errors", False),
    ]),
    ("Converter / Transcoder & foreground service", [
        ("converter_title", "Audio Converter", False),
        ("converter_add_tracks", "Add tracks to convert", False),
        ("converter_encoder_profile", "Output format", False),
        ("converter_format_flac", "FLAC (Lossless)", False),
        ("converter_format_wav", "WAV (Uncompressed PCM)", False),
        ("converter_format_alac", "ALAC (Apple Lossless)", False),
        ("converter_format_wavpack", "WavPack (Lossless)", False),
        ("converter_format_mp3", "MP3 (LAME)", False),
        ("converter_format_aac", "AAC (M4A)", False),
        ("converter_format_vorbis", "Ogg Vorbis", False),
        ("converter_format_opus", "Opus", False),
        ("converter_mode_label", "Conversion mode", False),
        ("converter_mode_individual", "Individual tracks", False),
        ("converter_mode_single_image", "Single album image + CUE", False),
        ("converter_mode_merge", "Merge into one file", False),
        ("converter_output_folder", "Output folder", False),
        ("converter_filename_template", "Filename template", False),
        ("converter_conflict_policy", "When file exists", False),
        ("converter_conflict_skip", "Skip", False),
        ("converter_conflict_overwrite", "Overwrite", False),
        ("converter_conflict_rename", "Auto-rename", False),
        ("converter_apply_dsp", "Apply active DSP chain", False),
        ("converter_apply_replaygain", "Apply ReplayGain processing", False),
        ("converter_embed_artwork", "Embed cover artwork", False),
        ("converter_copy_tags", "Copy metadata tags", False),
        ("converter_preserve_timestamps", "Preserve file timestamps", False),
        ("converter_threads", "Worker threads", False),
        ("converter_start", "Start Conversion", False),
        ("converter_pause", "Pause", False),
        ("converter_resume", "Resume", False),
        ("converter_cancel", "Cancel", False),
        ("converter_channel_name", "Audio Conversion", False),
        ("converter_channel_desc", "Shows live progress while transcoding audio files in the background", False),
        ("converter_notif_title", "Converting audio (%1$d/%2$d)", False),
        ("converter_notif_text", "%1$s • %2$d%%", False),
        ("converter_notif_complete", "Conversion complete: %1$d succeeded, %2$d failed", False),
        ("converter_notif_cancelled", "Conversion cancelled", False),
    ]),
    ("Layout Editor & 6 presets", [
        ("layout_editor_title", "Layout Editor", False),
        ("layout_edit_mode", "Edit layout", False),
        ("layout_lock_mode", "Lock layout", False),
        ("layout_add_widget", "Add widget", False),
        ("layout_remove_widget", "Remove widget", False),
        ("layout_split_horizontal", "Split horizontally", False),
        ("layout_split_vertical", "Split vertically", False),
        ("layout_import_fyl", "Import .fyl layout", False),
        ("layout_export_fyl", "Export .fyl layout", False),
        ("layout_preset_label", "Layout preset", False),
        ("layout_preset_simple", "Simple", False),
        ("layout_preset_simple_desc", "Clean player, queue, and bottom navigation for everyday listening", False),
        ("layout_preset_browser", "Browser", False),
        ("layout_preset_browser_desc", "Filter columns and library tree alongside the active playlist", False),
        ("layout_preset_gallery", "Gallery", False),
        ("layout_preset_gallery_desc", "Artwork-first album grid with compact floating playback bar", False),
        ("layout_preset_ember", "Ember", False),
        ("layout_preset_ember_desc", "Warm dark split view featuring large artwork, lyrics, and spectrum", False),
        ("layout_preset_obsidian", "Obsidian", False),
        ("layout_preset_obsidian_desc", "High-contrast AMOLED studio layout with WaveBar and VU meters", False),
        ("layout_preset_vision", "Vision", False),
        ("layout_preset_vision_desc", "Visualiser-centric layout pairing live graphics with minimal controls", False),
    ]),
    ("Visualisers", [
        ("visualiser_title", "Visualisers", False),
        ("visualiser_spectrum", "Spectrum", False),
        ("visualiser_spectrogram", "Spectrogram", False),
        ("visualiser_oscilloscope", "Oscilloscope", False),
        ("visualiser_vumeter", "VU Meter", False),
        ("visualiser_wavebar", "WaveBar", False),
        ("visualiser_projectm", "ProjectM", False),
        ("visualiser_fft_size", "FFT size", False),
        ("visualiser_fps", "Target frame rate", False),
        ("visualiser_smoothing", "Smoothing", False),
        ("visualiser_bar_count", "Bar count", False),
        ("visualiser_peak_hold", "Peak hold", False),
        ("visualiser_colour_scheme", "Colour scheme", False),
        ("visualiser_next_preset", "Next preset", False),
        ("visualiser_prev_preset", "Previous preset", False),
    ]),
    ("Tools", [
        ("tools_title", "Tools", False),
        ("tool_tageditor", "TagEditor", False),
        ("tool_quicktagger", "QuickTagger", False),
        ("tool_fileops", "FileOps", False),
        ("tool_replaygain", "ReplayGain", False),
        ("tool_radiobrowser", "RadioBrowser", False),
        ("tool_scrobbler", "Scrobbler", False),
        ("tool_lyrics", "Lyrics", False),
        ("tool_nowplaying", "NowPlaying", False),
        ("tool_runservices", "RunServices", False),
        ("tool_discord", "Discord", False),
        ("tool_trackverifier", "TrackVerifier", False),
        ("tool_replaygain_scan_tracks", "Scan track ReplayGain", False),
        ("tool_replaygain_scan_albums", "Scan album ReplayGain", False),
        ("tool_scrobbler_pending", "%1$d pending scrobbles", False),
        ("tool_scrobbler_flush", "Send pending scrobbles", False),
        ("tool_lyrics_synced", "Synced", False),
        ("tool_lyrics_plain", "Plain text", False),
        ("tool_verify_ok", "Verified OK", False),
        ("tool_verify_error", "Decode errors detected", False),
    ]),
    ("Hardware media & volume buttons", [
        ("hw_buttons_title", "Hardware & Media Buttons", False),
        ("hw_volume_skip_enable", "Volume keys skip tracks when screen is off", False),
        ("hw_volume_skip_delay", "Long-press delay (ms)", False),
        ("hw_volume_skip_vibrate", "Vibrate on track skip", False),
        ("hw_headset_single_tap", "Headset single press", False),
        ("hw_headset_double_tap", "Headset double press", False),
        ("hw_headset_triple_tap", "Headset triple press", False),
        ("hw_bluetooth_avrcp", "Bluetooth AVRCP controls", False),
        ("hw_resume_on_headset", "Resume playback when headset connects", False),
        ("hw_pause_on_disconnect", "Pause when audio output disconnects", False),
        ("hw_media_button_priority", "Intercept media button events", False),
    ]),
    ("Sleep Timer & WakeLock", [
        ("sleep_timer_title", "Sleep Timer", False),
        ("sleep_timer_off", "Off", False),
        ("sleep_timer_end_of_track", "End of current track", False),
        ("sleep_timer_15m", "15 minutes", False),
        ("sleep_timer_30m", "30 minutes", False),
        ("sleep_timer_45m", "45 minutes", False),
        ("sleep_timer_60m", "60 minutes", False),
        ("sleep_timer_90m", "90 minutes", False),
        ("sleep_timer_custom", "Custom duration…", False),
        ("sleep_timer_remaining", "Sleep timer: %1$s remaining", False),
        ("sleep_timer_fade_out", "Fade out before stopping", False),
        ("sleep_timer_cancel", "Cancel sleep timer", False),
        ("wakelock_cpu_title", "Keep CPU awake during playback", False),
        ("wakelock_cpu_desc", "Acquires a partial WakeLock to prevent stuttering with the screen off", False),
        ("wakelock_screen_title", "Keep screen on", False),
        ("wakelock_screen_desc", "Prevent screen timeout while viewing Now Playing or Visualisers", False),
        ("wakelock_wifi_title", "Wi-Fi lock for streaming", False),
        ("wakelock_wifi_desc", "Keep Wi-Fi active during internet radio and remote playback", False),
    ]),
    ("Language Switcher", [
        ("language_title", "Language", False),
        ("language_system_default", "System default", False),
        ("language_restart_note", "Language updates immediately on Android 13+ and across the app", False),
        ("lang_af", "Afrikaans", False),
        ("lang_ca", "Català", False),
        ("lang_cs", "Čeština", False),
        ("lang_de", "Deutsch", False),
        ("lang_el", "Ελληνικά", False),
        ("lang_en", "English", False),
        ("lang_en_gb", "English (United Kingdom)", False),
        ("lang_en_us", "English (United States)", False),
        ("lang_es", "Español", False),
        ("lang_fi", "Suomi", False),
        ("lang_fr", "Français", False),
        ("lang_id", "Bahasa Indonesia", False),
        ("lang_ie", "Interlingue", False),
        ("lang_it", "Italiano", False),
        ("lang_ja", "日本語", False),
        ("lang_lt", "Lietuvių", False),
        ("lang_nb_no", "Norsk bokmål", False),
        ("lang_nl", "Nederlands", False),
        ("lang_pl", "Polski", False),
        ("lang_pt", "Português", False),
        ("lang_pt_br", "Português (Brasil)", False),
        ("lang_ru", "Русский", False),
        ("lang_sk", "Slovenčina", False),
        ("lang_sv", "Svenska", False),
        ("lang_ta", "தமிழ்", False),
        ("lang_th", "ไทย", False),
        ("lang_tr", "Türkçe", False),
        ("lang_uk", "Українська", False),
        ("lang_zh_cn", "简体中文", False),
        ("lang_zh_hant", "繁體中文", False),
    ]),
    ("About & GPL-3.0 Attribution", [
        ("about_title", "About Foonix", False),
        ("about_description", "Foonix is an Android port and mobile adaptation of the Fooyin music player (v0.16.2), featuring native C/C++ audio decoding, Oboe/AAudio output, DSP processing, custom layouts, visualisers, and multi-format transcoding.", False),
        ("about_upstream_credit", "Upstream Fooyin created by Luke Taylor and contributors.", False),
        ("about_upstream_url", "https://github.com/fooyin/fooyin", False),
        ("about_license_title", "License", False),
        ("about_license_gpl3", "Licensed under the GNU General Public License v3.0 (GPL-3.0). Source code is available under the same license terms.", False),
        ("about_native_libs_title", "Open Source Native Libraries", False),
        ("about_native_libs_list", "FFmpeg 7.1, TagLib 2.0.2, Oboe, libebur128, SoundTouch, libsoxr, libmpg123, libsndfile, libopenmpt, libgme, libarchive, WavPack, libFLAC, libogg, libvorbis, libopus, LAME.", False),
        ("about_translation_credits", "Community translations sourced from upstream Fooyin v0.16.2.", False),
    ]),
]


def download_ts_files(cache_dir: pathlib.Path, locales: List[str]) -> None:
    cache_dir.mkdir(parents=True, exist_ok=True)
    missing = [
        loc for loc in locales
        if not (cache_dir / f"fooyin_{loc}.ts").is_file()
        or (cache_dir / f"fooyin_{loc}.ts").stat().st_size == 0
    ]
    if not missing:
        return

    def _fetch(loc: str) -> None:
        url = f"{UPSTREAM_BASE_URL}/fooyin_{loc}.ts"
        dst = cache_dir / f"fooyin_{loc}.ts"
        req = urllib.request.Request(url, headers={"User-Agent": "Foonix-i18n/1.0"})
        with urllib.request.urlopen(req, timeout=30) as resp:
            dst.write_bytes(resp.read())

    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
        futs = {ex.submit(_fetch, loc): loc for loc in missing}
        for fut in concurrent.futures.as_completed(futs):
            fut.result()


def slugify(text: str, max_len: int = 38) -> str:
    # Strip Qt mnemonics & HTML tags for readable ASCII slugs.
    s = HTML_TAG_RE.sub(" ", text)
    s = QT_MNEMONIC_RE.sub("", s)
    s = s.lower()
    s = re.sub(r"[^a-z0-9]+", "_", s)
    s = s.strip("_")
    if len(s) > max_len:
        s = s[:max_len].rstrip("_")
    return s


def make_key_map(en_path: pathlib.Path) -> Tuple[
    Dict[Tuple[str, str, str], str],
    List[Tuple[str, str, str, bool]],
]:
    """Build deterministic (context, source, comment) -> Android resource key map."""
    tree = ET.parse(en_path)
    root = tree.getroot()
    key_map: Dict[Tuple[str, str, str], str] = {}
    ordered_entries: List[Tuple[str, str, str, bool]] = []
    used_names: set[str] = set()

    for ctx in root.findall("context"):
        ctx_name = ctx.findtext("name") or "global"
        ctx_slug = slugify(ctx_name, max_len=36)
        if ctx_slug.startswith("fooyin_"):
            ctx_slug = ctx_slug[len("fooyin_"):]
        if not ctx_slug:
            ctx_slug = "global"

        for msg in ctx.findall("message"):
            src = msg.findtext("source") or ""
            cmt = msg.findtext("comment") or ""
            is_numerus = msg.attrib.get("numerus") == "yes"
            ident = (ctx_name, src, cmt)
            if ident in key_map:
                continue

            msg_slug = slugify(src, max_len=38)
            digest = hashlib.sha1(
                f"{ctx_name}\0{src}\0{cmt}".encode("utf-8")
            ).hexdigest()[:6]

            if msg_slug and not cmt:
                candidate = f"fy_{ctx_slug}_{msg_slug}"
            elif msg_slug:
                candidate = f"fy_{ctx_slug}_{msg_slug}_{digest}"
            else:
                candidate = f"fy_{ctx_slug}_{digest}"

            if len(candidate) > 90:
                candidate = f"{candidate[:83].rstrip('_')}_{digest}"

            if candidate in used_names or not RES_NAME_RE.match(candidate):
                candidate = f"fy_{ctx_slug}_{msg_slug[:28].rstrip('_')}_{digest}"
                candidate = re.sub(r"_+", "_", candidate).strip("_")
                if not RES_NAME_RE.match(candidate):
                    candidate = f"fy_{digest}"
                # Guarantee uniqueness even in theoretical hash collision.
                counter = 2
                base_cand = candidate
                while candidate in used_names:
                    candidate = f"{base_cand}_{counter}"
                    counter += 1

            used_names.add(candidate)
            key_map[ident] = candidate
            ordered_entries.append((ctx_name, src, cmt, is_numerus))

    return key_map, ordered_entries


def strip_qt_mnemonics(text: str) -> str:
    # Preserve '&&' as literal '&' using sentinel.
    sentinel = "\uE000"
    out = text.replace("&&", sentinel)
    out = QT_MNEMONIC_RE.sub("", out)
    return out.replace(sentinel, "&")


def apply_branding(text: str) -> str:
    if any(skip in text for skip in BRAND_EXACT_SKIP_SUBSTRINGS):
        return text
    out = text
    for pat, repl in BRAND_PATTERNS:
        out = pat.sub(repl, out)
    return out


def convert_placeholders(text: str, is_plural_item: bool) -> Tuple[str, bool]:
    """Convert Qt placeholders (%1..%9, %Ln, %n) to Android format specifiers.

    Returns (converted_text, formatted_flag). If formatted_flag is False, the
    XML element should carry formatted="false" so aapt2 accepts literal '%' chars.
    """
    pos_nums = [int(m.group(1)) for m in QT_POS_RE.finditer(text)]
    has_num = bool(QT_NUM_RE.search(text))
    has_pos = bool(pos_nums)

    # First protect literal '%%' if any.
    sentinel_pct = "\uE001"
    out = text.replace("%%", sentinel_pct)

    # Check if there are any non-Qt '%' usages (like %title%, %rating%, 50%, %2%).
    tmp = QT_POS_RE.sub("", out)
    tmp = QT_NUM_RE.sub("", tmp)
    has_stray_pct = "%" in tmp

    if not has_pos and not has_num:
        # No Qt args at all: mark formatted="false" if any '%' appears.
        out = out.replace(sentinel_pct, "%%")
        if has_stray_pct:
            return out.replace("%%", "%"), False
        return out, True

    # Convert positional %1..%9 -> %1$s..%9$s.
    out = QT_POS_RE.sub(lambda m: f"%{m.group(1)}$s", out)

    if has_num:
        if has_pos:
            # Mixes positional (%1, %2) with %Ln/%n -> assign next positional index.
            next_idx = max(pos_nums) + 1
            out = QT_NUM_RE.sub(f"%{next_idx}$d", out)
        else:
            out = QT_NUM_RE.sub("%d", out)

    # If stray literal '%' remains alongside real args (e.g. "%2% agreement"),
    # escape every standalone '%' that isn't part of our newly inserted specifier.
    if has_stray_pct:
        tokens: List[str] = []
        pos = 0
        for m in re.finditer(r"%[1-9][0-9]*\$[sd]|%d", out):
            chunk = out[pos:m.start()].replace("%", "%%")
            tokens.append(chunk)
            tokens.append(m.group(0))
            pos = m.end()
        tokens.append(out[pos:].replace("%", "%%"))
        out = "".join(tokens)

    out = out.replace(sentinel_pct, "%%")

    # Sanity check: verify no invalid '%' remains.
    if not has_valid_format_specifiers(out):
        return text, False
    return out, True


def has_valid_format_specifiers(text: str) -> bool:
    idx = 0
    n = len(text)
    while idx < n:
        if text[idx] == "%":
            m = VALID_FMT_RE.match(text, idx)
            if not m:
                return False
            idx = m.end()
        else:
            idx += 1
    return True


def escape_android_xml_text(text: str) -> str:
    """Escape raw string for Android strings.xml text content."""
    s = text.replace("\r\n", "\n").replace("\r", "\n")
    s = s.replace("\\", "\\\\")
    s = s.replace("\n", "\\n")
    s = s.replace("\t", "\\t")
    s = s.replace("'", "\\'")
    s = s.replace('"', '\\"')
    # XML entity escaping.
    s = s.replace("&", "&amp;")
    s = s.replace("<", "&lt;")
    s = s.replace(">", "&gt;")
    # Leading '@' or '?' must be escaped in Android string resources.
    if s.startswith("@") or s.startswith("?"):
        s = "\\" + s
    # Preserve leading/trailing spaces without quoting.
    if s.startswith(" "):
        lead = len(s) - len(s.lstrip(" "))
        s = ("\\u0020" * lead) + s[lead:]
    if s.endswith(" "):
        trail = len(s) - len(s.rstrip(" "))
        s = s[:-trail] + ("\\u0020" * trail)
    return s


def plural_quantities_for(locale: str, count: int) -> List[str]:
    if count == 1:
        return ["other"]
    if count == 2:
        return ["one", "other"]
    if locale in PLURAL_QUANTITIES and len(PLURAL_QUANTITIES[locale]) == count:
        return PLURAL_QUANTITIES[locale]
    if count == 3:
        return ["one", "few", "other"]
    if count == 4:
        return ["one", "two", "few", "other"]
    return ["other"]


def parse_locale_messages(
    ts_path: pathlib.Path,
) -> Tuple[str, Dict[Tuple[str, str, str], Tuple[bool, List[str]]]]:
    """Return (xml_lang, {(ctx, src, cmt): (is_numerus, [texts...])}) for finished entries."""
    tree = ET.parse(ts_path)
    root = tree.getroot()
    lang = root.attrib.get("language", "")
    results: Dict[Tuple[str, str, str], Tuple[bool, List[str]]] = {}

    for ctx in root.findall("context"):
        ctx_name = ctx.findtext("name") or "global"
        for msg in ctx.findall("message"):
            src = msg.findtext("source") or ""
            cmt = msg.findtext("comment") or ""
            is_numerus = msg.attrib.get("numerus") == "yes"
            tr = msg.find("translation")
            if tr is None:
                continue
            tr_type = tr.attrib.get("type")
            if tr_type in ("unfinished", "obsolete", "vanished"):
                continue

            ident = (ctx_name, src, cmt)
            if is_numerus:
                nfs = tr.findall("numerusform")
                forms = [nf.text or "" for nf in nfs]
                if forms and any(f.strip() for f in forms):
                    results[ident] = (True, forms)
            else:
                txt = tr.text or ""
                if txt.strip():
                    results[ident] = (False, [txt])

    return lang, results


def write_strings_xml(
    out_path: pathlib.Path,
    header_comment: str,
    plain_entries: List[Tuple[str, str, bool]],
    plural_entries: List[Tuple[str, List[Tuple[str, str]]]],
    extra_sections: Optional[List[Tuple[str, List[Tuple[str, str, bool]]]]] = None,
) -> None:
    out_path.parent.mkdir(parents=True, exist_ok=True)
    lines: List[str] = [
        '<?xml version="1.0" encoding="utf-8"?>',
        f"<!-- {header_comment} -->",
        "<resources>",
    ]

    if extra_sections:
        for section_title, items in extra_sections:
            lines.append("")
            lines.append(f"    <!-- ==================== {section_title} ==================== -->")
            for name, raw_val, formatted in items:
                val = escape_android_xml_text(raw_val)
                if not formatted:
                    lines.append(
                        f'    <string name="{name}" formatted="false">{val}</string>'
                    )
                else:
                    lines.append(f'    <string name="{name}">{val}</string>')

    if plain_entries:
        lines.append("")
        lines.append("    <!-- ==================== Fooyin v0.16.2 Upstream Strings ==================== -->")
        for name, raw_val, formatted in plain_entries:
            val = escape_android_xml_text(raw_val)
            if not formatted:
                lines.append(
                    f'    <string name="{name}" formatted="false">{val}</string>'
                )
            else:
                lines.append(f'    <string name="{name}">{val}</string>')

    if plural_entries:
        lines.append("")
        lines.append("    <!-- ==================== Fooyin v0.16.2 Upstream Plurals ==================== -->")
        for name, items in plural_entries:
            lines.append(f'    <plurals name="{name}">')
            for qty, raw_val in items:
                val = escape_android_xml_text(raw_val)
                lines.append(f'        <item quantity="{qty}">{val}</item>')
            lines.append("    </plurals>")

    lines.append("</resources>")
    lines.append("")
    out_path.write_text("\n".join(lines), encoding="utf-8")


def write_locales_config(out_path: pathlib.Path, locales: List[str]) -> None:
    out_path.parent.mkdir(parents=True, exist_ok=True)
    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- Generated by scripts/convert-fooyin-translations.py -->",
        '<locale-config xmlns:android="http://schemas.android.com/apk/res/android">',
    ]
    for loc in locales:
        bcp = BCP47_MAP.get(loc, loc)
        lines.append(f'    <locale android:name="{bcp}"/>')
    lines.append("</locale-config>")
    lines.append("")
    out_path.write_text("\n".join(lines), encoding="utf-8")


def validate_xml_files(res_dir: pathlib.Path) -> Tuple[int, List[str]]:
    """Strictly validate every generated values*/strings.xml and locales_config.xml."""
    errors: List[str] = []
    files_checked = 0
    unescaped_apos_re = re.compile(r"(?<!\\)'")

    for xml_path in sorted(res_dir.glob("values*/strings.xml")):
        files_checked += 1
        rel = xml_path.relative_to(res_dir)
        try:
            tree = ET.parse(xml_path)
            root = tree.getroot()
        except ET.ParseError as exc:
            errors.append(f"{rel}: XML parse error: {exc}")
            continue

        if root.tag != "resources":
            errors.append(f"{rel}: root tag is <{root.tag}>, expected <resources>")

        seen_strings: set[str] = set()
        seen_plurals: set[str] = set()

        for elem in root.findall("string"):
            name = elem.attrib.get("name", "")
            if not RES_NAME_RE.match(name):
                errors.append(f"{rel}: invalid string name {name!r}")
            if name in seen_strings:
                errors.append(f"{rel}: duplicate string name {name!r}")
            seen_strings.add(name)

            text = elem.text or ""
            if unescaped_apos_re.search(text):
                errors.append(f"{rel}: unescaped apostrophe in string {name!r}: {text[:80]!r}")

            formatted = elem.attrib.get("formatted", "true").lower() != "false"
            if formatted and not has_valid_format_specifiers(text):
                errors.append(f"{rel}: invalid '%' format specifier in string {name!r}: {text[:80]!r}")

        for elem in root.findall("plurals"):
            name = elem.attrib.get("name", "")
            if not RES_NAME_RE.match(name):
                errors.append(f"{rel}: invalid plurals name {name!r}")
            if name in seen_plurals:
                errors.append(f"{rel}: duplicate plurals name {name!r}")
            seen_plurals.add(name)

            items = elem.findall("item")
            if not items:
                errors.append(f"{rel}: empty <plurals> {name!r}")
            seen_qtys: set[str] = set()
            for item in items:
                qty = item.attrib.get("quantity", "")
                if qty not in ("zero", "one", "two", "few", "many", "other"):
                    errors.append(f"{rel}: invalid plural quantity {qty!r} in {name!r}")
                if qty in seen_qtys:
                    errors.append(f"{rel}: duplicate quantity {qty!r} in {name!r}")
                seen_qtys.add(qty)
                text = item.text or ""
                if unescaped_apos_re.search(text):
                    errors.append(f"{rel}: unescaped apostrophe in plural {name!r}[{qty}]: {text[:80]!r}")
                if not has_valid_format_specifiers(text):
                    errors.append(f"{rel}: invalid '%' format specifier in plural {name!r}[{qty}]: {text[:80]!r}")

    locales_xml = res_dir / "xml" / "locales_config.xml"
    files_checked += 1
    try:
        tree = ET.parse(locales_xml)
        root = tree.getroot()
        if root.tag != "locale-config":
            errors.append(f"xml/locales_config.xml: root tag is <{root.tag}>")
        ns = "{http://schemas.android.com/apk/res/android}"
        found = [e.attrib.get(f"{ns}name", "") for e in root.findall("locale")]
        if len(found) != len(UPSTREAM_LOCALES):
            errors.append(
                f"xml/locales_config.xml: expected {len(UPSTREAM_LOCALES)} locales, got {len(found)}"
            )
        if len(found) != len(set(found)):
            errors.append("xml/locales_config.xml: duplicate locale entries found")
    except Exception as exc:
        errors.append(f"xml/locales_config.xml: {exc}")

    return files_checked, errors


def build_base_en(
    en_entries: List[Tuple[str, str, str, bool]],
    key_map: Dict[Tuple[str, str, str], str],
    en_gb_msgs: Dict[Tuple[str, str, str], Tuple[bool, List[str]]],
    out_path: pathlib.Path,
) -> Tuple[int, int]:
    plain_out: List[Tuple[str, str, bool]] = []
    plural_out: List[Tuple[str, List[Tuple[str, str]]]] = []

    for ctx_name, src, cmt, is_numerus in en_entries:
        ident = (ctx_name, src, cmt)
        key = key_map[ident]
        if is_numerus:
            gb_entry = en_gb_msgs.get(ident)
            if gb_entry and gb_entry[0]:
                forms = gb_entry[1]
            else:
                forms = [src, src]
            qtys = plural_quantities_for("en_GB", len(forms))
            items: List[Tuple[str, str]] = []
            for qty, raw in zip(qtys, forms):
                cleaned = apply_branding(strip_qt_mnemonics(raw))
                conv, formatted = convert_placeholders(cleaned, is_plural_item=True)
                if not formatted:
                    # Fallback safe escaping if a plural somehow had stray %
                    conv = cleaned.replace("%", "%%")
                items.append((qty, conv))
            plural_out.append((key, items))
        else:
            cleaned = apply_branding(strip_qt_mnemonics(src))
            conv, formatted = convert_placeholders(cleaned, is_plural_item=False)
            plain_out.append((key, conv, formatted))

    # Avoid name collisions with Foonix custom strings (none expected since fy_ prefix).
    write_strings_xml(
        out_path,
        "Auto-generated from Fooyin v0.16.2 fooyin_en.ts (+ fooyin_en_GB.ts plurals) "
        "and Foonix Android-specific strings. Do not edit upstream keys manually.",
        plain_out,
        plural_out,
        extra_sections=FOONIX_STRINGS,
    )
    return len(plain_out), len(plural_out)


def build_locale(
    locale: str,
    ts_path: pathlib.Path,
    key_map: Dict[Tuple[str, str, str], str],
    out_path: pathlib.Path,
) -> Tuple[str, int, int]:
    xml_lang, msgs = parse_locale_messages(ts_path)
    plain_out: List[Tuple[str, str, bool]] = []
    plural_out: List[Tuple[str, List[Tuple[str, str]]]] = []

    for ident, key in key_map.items():
        if ident not in msgs:
            continue
        is_numerus, forms = msgs[ident]
        if is_numerus:
            qtys = plural_quantities_for(locale, len(forms))
            items: List[Tuple[str, str]] = []
            for qty, raw in zip(qtys, forms):
                if not raw:
                    continue
                cleaned = apply_branding(strip_qt_mnemonics(raw))
                conv, formatted = convert_placeholders(cleaned, is_plural_item=True)
                if not formatted:
                    conv = cleaned.replace("%", "%%")
                items.append((qty, conv))
            # For 3-form Slavic languages (pl/ru/uk), Android recommends 'other' too.
            if locale in ("pl", "ru", "uk") and items and not any(q == "other" for q, _ in items):
                items.append(("other", items[-1][1]))
            if items:
                plural_out.append((key, items))
        else:
            cleaned = apply_branding(strip_qt_mnemonics(forms[0]))
            conv, formatted = convert_placeholders(cleaned, is_plural_item=False)
            plain_out.append((key, conv, formatted))

    note = ""
    if not plain_out and not plural_out:
        note = " (upstream v0.16.2 currently has 0 finished translations; falls back to English)"
    write_strings_xml(
        out_path,
        f"Auto-generated from Fooyin v0.16.2 fooyin_{locale}.ts (language=\"{xml_lang}\"){note}.",
        plain_out,
        plural_out,
    )
    return xml_lang, len(plain_out), len(plural_out)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--source-dir",
        type=pathlib.Path,
        default=None,
        help="Directory containing existing fooyin_*.ts files (skips downloading).",
    )
    parser.add_argument(
        "--cache-dir",
        type=pathlib.Path,
        default=pathlib.Path("/tmp/fooyin-ts-cache"),
        help="Download cache directory for fooyin_*.ts files.",
    )
    parser.add_argument(
        "--out-res",
        type=pathlib.Path,
        default=pathlib.Path("app/src/main/res"),
        help="Output Android res directory.",
    )
    parser.add_argument(
        "--no-download",
        action="store_true",
        help="Fail instead of downloading missing .ts files.",
    )
    parser.add_argument(
        "--no-validate",
        action="store_true",
        help="Skip strict XML/Android validation pass.",
    )
    args = parser.parse_args()

    ts_dir = args.source_dir or args.cache_dir
    if args.source_dir is None and not args.no_download:
        download_ts_files(ts_dir, UPSTREAM_LOCALES)

    en_path = ts_dir / "fooyin_en.ts"
    en_gb_path = ts_dir / "fooyin_en_GB.ts"
    if not en_path.is_file():
        print(f"ERROR: Missing base file {en_path}", file=sys.stderr)
        return 1

    key_map, en_entries = make_key_map(en_path)
    _, en_gb_msgs = parse_locale_messages(en_gb_path) if en_gb_path.is_file() else ("en_GB", {})

    print(f"Master key map built from fooyin_en.ts: {len(key_map)} entries")
    print(f"{'locale':8s} {'xml_lang':8s} {'res_dir':16s} {'strings':>7s} {'plurals':>7s}")
    print("-" * 52)

    custom_count = sum(len(items) for _, items in FOONIX_STRINGS)
    en_plain, en_plur = build_base_en(
        en_entries,
        key_map,
        en_gb_msgs,
        args.out_res / "values" / "strings.xml",
    )
    print(f"{'en':8s} {'en_GB':8s} {'values':16s} {en_plain + custom_count:7d} {en_plur:7d}  (+{custom_count} Foonix)")

    for loc in UPSTREAM_LOCALES:
        if loc == "en":
            continue
        ts_path = ts_dir / f"fooyin_{loc}.ts"
        if not ts_path.is_file():
            print(f"ERROR: Missing {ts_path}", file=sys.stderr)
            return 1
        res_name = RES_DIR_MAP.get(loc, f"values-{loc}")
        xml_lang, n_plain, n_plur = build_locale(
            loc, ts_path, key_map, args.out_res / res_name / "strings.xml"
        )
        print(f"{loc:8s} {xml_lang:8s} {res_name:16s} {n_plain:7d} {n_plur:7d}")

    locales_config_path = args.out_res / "xml" / "locales_config.xml"
    write_locales_config(locales_config_path, UPSTREAM_LOCALES)
    print(f"\nWrote {locales_config_path} ({len(UPSTREAM_LOCALES)} locales)")

    if not args.no_validate:
        checked, errors = validate_xml_files(args.out_res)
        print(f"\nValidation: checked {checked} XML files, {len(errors)} error(s)")
        if errors:
            for e in errors[:50]:
                print(f"  ERROR: {e}", file=sys.stderr)
            if len(errors) > 50:
                print(f"  ... and {len(errors) - 50} more errors", file=sys.stderr)
            return 1

    return 0


if __name__ == "__main__":
    raise SystemExit(main())

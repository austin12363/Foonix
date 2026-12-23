# Changelog

All notable changes to **Foonix** (`org.foonix.player`) will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and version numbers track the corresponding upstream **Fooyin** release.

## [0.16.2-android] - 2026-12-23

Initial Android port of **Fooyin v0.16.2**.

### Added

#### Architecture & Core
- Multi-module Kotlin 2.1 / Jetpack Compose (Material 3) Android project (`minSdk 26`, `targetSdk 35`, `compileSdk 35`, AGP 8.7.3, Gradle 8.11.1) across `:app`, `:core:{model,scripting,database,storage,engine,plugins}`, and `:feature:{layout,library,playlist,player,visualiser,converter,tools,settings}`.
- `:core:model`: immutable `@Serializable` domain models covering tracks, playlists, playback, outputs, DSP chains, converter profiles/jobs, plugins, `.fyl` layouts, themes, lyrics, radio, scrobbling, file operations, and verification.
- `:core:scripting`: full Fooyin v0.16.2 Title-Formatting parser/evaluator (`%field%`, `[optional]`, `<dimmed>`, `$rgb`, control/string/math/time/aggregate functions) and Autoplaylist query engine (`HAS`, `IS`, comparisons, `BEFORE`/`AFTER`/`DURING`, `PRESENT`/`MISSING`, boolean logic, `SORT BY`, `LIMIT`).
- `:core:database`: Room database (`FoonixDatabase`) with 18 tables, `tracks_fts` FTS4 search index, and pre-seeded encoder profiles (FLAC, WAV, ALAC, WavPack, MP3, AAC, Vorbis, Opus).
- `:core:storage`: Dual Storage Mode (`MANAGE_EXTERNAL_STORAGE` primary + `READ_MEDIA_AUDIO`/SAF fallback), `CueParser` (read & write), `PlaylistCodec` (`M3U`/`M3U8`/`PLS`/`XSPF`/`FPL`/`CUE`), incremental `LibraryScanner`/`LibraryWatcher`, and `CoverArtRepository` (embedded, folder cover matching, optional MusicBrainz/CoverArtArchive lookup, LRU cache).

#### Native C++20 / NDK Engine (`libfoonix_engine.so`)
- Reproducible SHA-256-pinned cross-compilation script (`scripts/build-native-deps.sh`) targeting `arm64-v8a` and `x86_64` (API 26, NDK `27.2.12479018`) for `libogg 1.3.5`, `libvorbis 1.3.7`, `flac 1.4.3`, `opus 1.5.2`, `lame 3.100`, `wavpack 5.7.0`, `ffmpeg 7.1`, `taglib 2.0.2` (+ `utfcpp 4.0.6`), `libebur128 1.2.6`, `soundtouch 2.3.3`, `libsoxr 0.1.3`, `mpg123 1.32.10`, `libsndfile 1.2.2`, `libopenmpt 0.7.13`, `libgme 0.6.3`, `libarchive 3.7.7`, and `oboe 1.9.3`.
- `AudioEngine` with Oboe (`AAudio` Low-Latency/Balanced/Power-Save, USB DAC High-Res, `OpenSL ES`) and `AudioTrack` pull-PCM fallback, lock-free SPSC ring buffer, gapless track preloading, crossfade/pause/stop/seek fading, ReplayGain preamp, and soft limiter.
- 60fps `AudioAnalysisBus` providing stereo waveform PCM, Radix-2 FFT magnitude spectrum, and Peak/RMS VU levels.
- Native decoders: `FfmpegDecoder`, `FlacDecoder`, `OpusDecoder`, `VorbisDecoder`, `Mpg123Decoder`, `SndfileDecoder`, `OpenMptDecoder`, `GmeDecoder`, `RawAudioDecoder`, `ArchiveInput` (`libarchive`), and `CueSubtrackDecoder`.
- Native DSP chain: `EqualiserDsp` (10/18/31-band graphic & parametric), `SoxResamplerDsp`, `SoundTouchDsp`, `SkipSilenceDsp`, `ChannelMixDsp`, and `ReplayGainDsp`.
- Native tools: `TagLibBridge`, `ReplayGainScanner` (`libebur128` track/album), `WaveBarGenerator`, and `TrackVerifier`.

#### Audio Converter / Transcoder
- Multi-threaded batch transcoder supporting **FLAC**, **WAV**, **ALAC**, **WavPack**, **MP3**, **AAC**, **Ogg Vorbis**, **Opus**, and custom FFmpeg encoder profiles.
- Supports optional DSP chain processing, ReplayGain application, bit-depth selection & TPDF dithering, TagLib metadata & embedded artwork copy, conflict policies (`Skip`/`Overwrite`/`Rename`), atomic temp-file commit, and `Single File` / `Multi-Track` / `Album Image + CUE` output modes.

#### All 41 Fooyin v0.16.2 Plugins & SDK
- Translated and registered all 41 upstream plugins across Outputs (6), Decoders (10), DSP & Loudness (4), Visualisers (6), Tagging & FileOps (3), Online & Lyrics (3), and OS & Integrations (9) in `PluginRegistry`.
- Added `ExternalPluginHost` Companion-APK (`org.foonix.plugin.ACTION_REGISTER`) and sandboxed JSON/script plugin SDK.

#### UI, Layouts, Visualisers & Theming
- Desktop-compatible `.fyl` JSON layout codec with 6 adapted presets (**Simple**, **Browser**, **Gallery**, **Ember**, **Obsidian**, **Vision**) and responsive phone/tablet rendering plus a live Layout & Widget Editor.
- Dynamic Material You, album-art accent extraction, Light/Dark, and AMOLED True Black theming.
- Library Tree, multi-column Filter Panels, Directory Browser (with archive & CUE drill-down), Album Gallery, Fooyin Query Search, Quick Setup Wizard, Multi-Tab Playlists, Autoplaylist Editor, Queue Viewer, Selection Info & Track Stats, Now Playing sheet, synced Lyrics with LRC Timestamp Editor, and interactive WaveBar seekbar.
- All 6 visualisers including OpenGL ES 3.0 **ProjectM** visualiser with 8 bundled audio-reactive GLSL fragment shader presets and custom `.glsl`/`.milk` preset loading.
- Full Tools suite: Tag Editor, QuickTagger, FileOps (with dry-run preview), ReplayGain Scanner, RadioBrowser, Scrobbler (Last.fm / Libre.fm / ListenBrainz + offline queue), Now Playing Exporter (file / broadcast / HTTP JSON), Run Services, Discord Rich Presence relay, and Track Verifier.

#### Localization & CI/CD
- Converted all **30** Fooyin v0.16.2 Qt `.ts` translations via `scripts/convert-fooyin-translations.py` (including `ie` as Interlingue and `id` mapped to `values-in`), added 336 Foonix Android-specific strings, generated `app/src/main/res/xml/locales_config.xml`, and added an in-app Language Switcher.
- Added GitHub Actions CI & Release workflow (`.github/workflows/build.yml`) building native deps with caching, running tests/lint, building Debug & Release APKs, uploading `arm64-v8a`/`x86_64`/`universal` artifacts, and publishing tagged `v*` GitHub Releases with SHA-256 checksums.

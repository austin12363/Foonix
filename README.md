# Foonix

[![CI & Release](https://github.com/austin12363/Foonix/actions/workflows/build.yml/badge.svg)](https://github.com/austin12363/Foonix/actions/workflows/build.yml)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Android API 26+](https://img.shields.io/badge/Android-API%2026%2B%20(8.0%E2%80%9315)-3DDC84.svg?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin 2.1](https://img.shields.io/badge/Kotlin-2.1.0-7F52FF.svg?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Upstream: Fooyin v0.16.2](https://img.shields.io/badge/Upstream-Fooyin%20v0.16.2-orange.svg)](https://github.com/fooyin/fooyin/releases/tag/v0.16.2)

**Foonix** (`org.foonix.player`) is a native Android port of **[Fooyin v0.16.2](https://github.com/fooyin/fooyin)**, bringing Fooyin's customisable modular layouts, title-formatting scripting engine, multi-codec native playback engine, DSP pipeline, batch audio converter, and all **41 plugins** to Android phones, foldables, and tablets.

---

## Highlights

- **Full 41-plugin Fooyin v0.16.2 parity** — every desktop output, decoder, DSP, visualiser, tagging, file-operation, online, and system integration plugin mapped cleanly to Android, plus an extensible **Companion-APK / Script Plugin SDK**.
- **Native C++20 / NDK audio engine** — `libfoonix_engine.so` powered by **Oboe (AAudio / OpenSL ES)**, **FFmpeg 7.1**, **TagLib 2.0.2**, **libFLAC**, **libopus**, **libvorbis**, **libmpg123**, **libsndfile**, **libopenmpt**, **libgme**, **libarchive**, **libsoxr**, **SoundTouch**, and **libebur128**.
- **Adaptive `.fyl` Layout Engine & Theming** — load and edit Fooyin-compatible `.fyl` JSON widget trees across 6 presets (`Simple`, `Browser`, `Gallery`, `Ember`, `Obsidian`, `Vision`) with Material You, album-art tinting, and AMOLED True Black.
- **Full Title-Formatting & Autoplaylist Query Engine** — `%field%`, `[optional]`, `<dimmed>`, control/string/math/time/aggregate functions, and `HAS`/`IS`/`BEFORE`/`AFTER`/`DURING`/`SORT BY`/`LIMIT` queries.
- **Multi-threaded Audio Converter / Transcoder** — FLAC, WAV, ALAC, WavPack, MP3, AAC, Ogg Vorbis, Opus, and custom FFmpeg profiles with optional DSP chain, ReplayGain, TPDF dithering, Album Image + CUE output, and TagLib metadata/art copy.
- **30 Languages** — all 30 upstream Fooyin v0.16.2 translations converted to Android resources with Android 13+ per-app language support and an in-app switcher.
- **Dual Storage Mode** — high-speed POSIX access via `MANAGE_EXTERNAL_STORAGE` with automatic `READ_MEDIA_AUDIO` / SAF (`DocumentFile`) fallback.

---

## Architecture

```mermaid
flowchart TB
    subgraph UI["UI Layer — Jetpack Compose (Material 3)"]
        APP[":app (Navigation, Media3 Service, DI)"]
        FL[":feature:layout\n.fyl Engine & Themes"]
        FLIB[":feature:library\nTree, Filters, Gallery, Search"]
        FPL[":feature:playlist\nPlaylists, Autoplaylists, Queue"]
        FPLY[":feature:player\nNow Playing, Lyrics, WaveBar"]
        FVIS[":feature:visualiser\n6 Visualisers + GLES 3.0 ProjectM"]
        FCONV[":feature:converter\nTranscoder & Profiles"]
        FTOOL[":feature:tools\nTags, FileOps, RG, Radio, Scrobble"]
        FSET[":feature:settings\nSettings & 41-Plugin Manager"]
    end

    subgraph CORE["Kotlin Core Modules"]
        MOD[":core:model\nImmutable @Serializable Domain"]
        SCR[":core:scripting\nTitleFormatter & QueryEngine"]
        DB[":core:database\nRoom + FTS4 (18 Tables)"]
        STG[":core:storage\nDual Storage, CUE, PlaylistCodec, Art"]
        PLG[":core:plugins\n41 Built-In + Companion-APK SDK"]
        ENG[":core:engine\nControllers & FoonixNativeBridge JNI"]
    end

    subgraph NATIVE["Native C++20 / NDK Engine (libfoonix_engine.so)"]
        AE["AudioEngine\nLock-free SPSC RingBuffer, Gapless, Fader"]
        BUS["AudioAnalysisBus\n60fps Waveform, Radix-2 FFT, VU"]
        DEC["11 Decoders\nDecoderRegistry + Archive/CUE VFS"]
        DSP["DSP Chain\nEQ, SoXR, SoundTouch, Silence, Mix, RG"]
        CONV["AudioConverter\nBatch Transcoder + TPDF Dither"]
        TLS["Tools\nTagLib, ReplayGain, WaveBar, Verifier"]
    end

    subgraph THIRD["Cross-Compiled Static Libraries (arm64-v8a & x86_64)"]
        OBOE["Oboe 1.9.3\nAAudio / OpenSL ES"]
        FF["FFmpeg 7.1 + Xiph/LAME/WavPack\nFLAC, Opus, Vorbis, MP3, WavPack"]
        OTH["TagLib 2.0.2, libebur128, SoundTouch,\nlibsoxr, mpg123, sndfile, openmpt,\ngme, libarchive"]
    end

    APP --> UI
    UI --> CORE
    ENG <-->|"JNI"| NATIVE
    AE --> OBOE
    DEC --> FF
    DEC --> OTH
    DSP --> OTH
    CONV --> FF
    CONV --> OTH
    TLS --> OTH
```

### Module Layout

| Layer | Modules |
| :--- | :--- |
| Application | `:app` |
| Core | `:core:model`, `:core:scripting`, `:core:database`, `:core:storage`, `:core:engine`, `:core:plugins` |
| Features | `:feature:layout`, `:feature:library`, `:feature:playlist`, `:feature:player`, `:feature:visualiser`, `:feature:converter`, `:feature:tools`, `:feature:settings` |
| Native | `native/engine/` (`libfoonix_engine.so`), `native/third_party/prebuilt/<abi>/` |
| Scripts | `scripts/build-native-deps.sh`, `scripts/convert-fooyin-translations.py` |

---

## Complete 41-Plugin Translation Table (Fooyin v0.16.2 → Foonix)

All **41** upstream Fooyin v0.16.2 plugins are registered in `PluginRegistry.kt` with their original `upstreamId` preserved:

### Audio Outputs (6)

| # | Fooyin ID | Foonix ID | Foonix Name | Android Implementation |
| :-: | :--- | :--- | :--- | :--- |
| 1 | `alsa` | `aaudio_low_latency` | AAudio Low-Latency | Direct low-latency AAudio via Oboe (exclusive-capable) |
| 2 | `pipewire` | `aaudio_balanced` | AAudio Balanced | Balanced shared AAudio output via Oboe for gapless playback |
| 3 | `pulseaudio` | `opensl_es` | OpenSL ES | Legacy OpenSL ES compatibility backend via Oboe |
| 4 | `jack` | `usb_dac_direct` | USB DAC High-Res | High-resolution bit-depth/rate USB DAC output |
| 5 | `wasapi` | `audiotrack_pcm` | AudioTrack PCM | Managed Android `AudioTrack` pull-buffer PCM backend |
| 6 | `sdl` | `aaudio_power_save` | AAudio Power-Save | Large-buffer power-saving AAudio output via Oboe |

### Decoders & Virtual Inputs (10)

| # | Fooyin ID | Foonix ID | Foonix Name | Formats / Role |
| :-: | :--- | :--- | :--- | :--- |
| 7 | `flac` | `flac` | FLAC Decoder | Native `libFLAC` lossless decoder (`.flac`, `.oga`) |
| 8 | `opus` | `opus` | Opus Decoder | Native `libopus` decoder (`.opus`) |
| 9 | `vorbis` | `vorbis` | Vorbis Decoder | Native `libvorbis` Ogg decoder (`.ogg`, `.oga`) |
| 10 | `mpg123` | `mpg123` | MP3 / MPEG Decoder | Native `libmpg123` gapless MPEG Layer 1/2/3 decoder |
| 11 | `sndfile` | `sndfile` | libsndfile Decoder | WAV, AIFF, AU, CAF, W64, and PCM via `libsndfile` |
| 12 | `openmpt` | `openmpt` | OpenMPT Tracker Decoder | MOD, XM, IT, S3M, MPTM tracker modules via `libopenmpt` |
| 13 | `gme` | `gme` | Game Music Emu Decoder | SPC, NSF, VGM, VGZ, GBS, GYM, HES, KSS, SAP, AY via `libgme` |
| 14 | `rawaudio` | `rawaudio` | Raw Audio Decoder | Headerless raw PCM streams (`.raw`, `.pcm`) |
| 15 | `libarchive` | `libarchive` | Archive Reader | Virtual reader for ZIP, 7z, RAR, TAR, GZ, BZ2, XZ archives |
| 16 | `cdda` | `cdda` | CD Audio / CUE Subtracks | Virtual CDDA & sample-accurate CUE sheet subtrack splitter |

*(In addition to the 10 translated decoder plugins, `FfmpegDecoder` handles general container/codec fallback including ALAC, AAC, WMA, APE, TAK, Musepack, AC3, DTS, and more.)*

### DSP & Loudness (4)

| # | Fooyin ID | Foonix ID | Foonix Name | Role |
| :-: | :--- | :--- | :--- | :--- |
| 17 | `equaliser` | `equaliser` | Graphic Equaliser | 10 / 18 / 31-band biquad graphic & parametric EQ with presets & AutoEQ import |
| 18 | `soundtouch` | `soundtouch` | SoundTouch Tempo & Pitch | Independent tempo, pitch (semitones), and playback rate via `SoundTouch` |
| 19 | `soxresampler` | `soxresampler` | SoX Resampler | High-precision sample rate conversion via `libsoxr` (QQ–VHQ) |
| 20 | `rgscanner` | `rgscanner` | ReplayGain Scanner | EBU R128 track/album loudness & true-peak scanning via `libebur128` |

### Visualisers (6)

| # | Fooyin ID | Foonix ID | Foonix Name | Role |
| :-: | :--- | :--- | :--- | :--- |
| 21 | `oscilloscope` | `oscilloscope` | Oscilloscope | Stereo/mono zero-crossing triggered waveform with phosphor glow |
| 22 | `spectrogram` | `spectrogram` | Spectrogram | Scrolling FFT waterfall heatmap (Magma, Viridis, Plasma, Classic) |
| 23 | `spectrum` | `spectrum` | Spectrum Analyser | Logarithmic multi-band FFT bar/line/mirror analyser with peak hold |
| 24 | `vumeter` | `vumeter` | VU Meter | Stereo Peak/RMS analog needle gauge & segmented LED meters |
| 25 | `wavebar` | `wavebar` | WaveBar Seekbar | Cached track overview peak/RMS waveform seekbar |
| 26 | `projectm` | `projectm` | ProjectM Visualiser | OpenGL ES 3.0 MilkDrop-style GLSL visualiser with 8 bundled presets & custom `.glsl`/`.milk` loader |

### Tagging & File Operations (3)

| # | Fooyin ID | Foonix ID | Foonix Name | Role |
| :-: | :--- | :--- | :--- | :--- |
| 27 | `tageditor` | `tageditor` | Tag Editor | Single & batch metadata + embedded artwork editor backed by `TagLib` |
| 28 | `quicktagger` | `quicktagger` | QuickTagger | One-tap preset metadata tagging macros |
| 29 | `fileops` | `fileops` | File Operations | Scripted Move / Copy / Rename organiser with dry-run preview & empty-dir cleanup |

### Online & Lyrics (3)

| # | Fooyin ID | Foonix ID | Foonix Name | Role |
| :-: | :--- | :--- | :--- | :--- |
| 30 | `lyrics` | `lyrics` | Lyrics Provider | Embedded, local `.lrc`/`.txt`, and LRCLIB synced lyrics + LRC timestamp editor |
| 31 | `radiobrowser` | `radiobrowser` | RadioBrowser | `radio-browser.info` search, favorites, ICY metadata, and stream recording |
| 32 | `scrobbler` | `scrobbler` | Scrobbler | Last.fm, Libre.fm, and ListenBrainz scrobbling with offline Room retry queue |

### OS & Integrations (9)

| # | Fooyin ID | Foonix ID | Foonix Name | Android Capability |
| :-: | :--- | :--- | :--- | :--- |
| 33 | `mpris` | `mpris` | MediaSession (MPRIS) | Android Media3 `MediaSession` metadata & transport control bridge |
| 34 | `mediacontrol` | `mediacontrol` | Media Controls | System notification & lock-screen playback controls |
| 35 | `thumbnailtoolbar` | `thumbnailtoolbar` | PIP & Quick Actions | Compact notification, widget, and quick transport actions |
| 36 | `notify` | `notify` | Track Notifications | Configurable track-change & conversion notification alerts |
| 37 | `globalhotkeys` | `globalhotkeys` | Hardware Keys & Gestures | Volume button skip, headset hooks, and media key bindings |
| 38 | `sleepinhibitor` | `sleepinhibitor` | WakeLock & Sleep Timer | CPU `WakeLock` management, Keep Screen On, and automatic sleep timer |
| 39 | `nowplaying` | `nowplaying` | Now Playing Exporter | Exports track info to local file, Broadcast Intent, and embedded HTTP/JSON server |
| 40 | `runservices` | `runservices` | Run Services | Executes Android Intents, Share sheets, and scripted URI templates |
| 41 | `discord` | `discord` | Discord Rich Presence | Optional Discord RPC relay/gateway client for Now Playing status |

### Companion-APK & Script Plugin SDK

Beyond the 41 built-in plugins, `ExternalPluginHost` supports third-party extensions without rebuilding Foonix:
- **Companion APKs**: discovered via Android `PackageManager` intent filter `org.foonix.plugin.ACTION_REGISTER`.
- **Sandboxed JSON / Script Plugins**: declarative definitions for custom taggers, lyrics providers, QuickTagger macros, and RunServices templates.

---

## Audio Converter / Transcoder

Powered by `AudioConverter` + `ConverterController` using FFmpeg 7.1, TagLib 2.0.2, and the full C++20 `DspChain`:

- **Built-in Encoder Profiles**:
  - **Lossless**: **FLAC**, **WAV**, **ALAC** (`.m4a`), **WavPack** (`.wv`)
  - **Lossy**: **MP3** (`libmp3lame`), **AAC** (`.m4a`), **Ogg Vorbis** (`libvorbis`), **Opus** (`libopus`)
  - **Custom FFmpeg**: create, edit, duplicate, and save custom codec/container/CLI option profiles
- **Processing Pipeline**:
  - Optional full **DSP chain** applied during transcoding (Equaliser, SoX Resampler, SoundTouch, Channel Mix, Skip Silence)
  - Optional **ReplayGain** track/album gain & soft limiter
  - Configurable output **bit depth** and **TPDF dithering**
- **Output Modes & Safety**:
  - `Single File`, `Multi-Track`, and **`Album Image + CUE`** (merged album image with generated `.cue` sheet via `CueParser`)
  - Fooyin title-formatting output path scripts with **live preview**
  - Conflict policies: `Skip`, `Overwrite`, `Rename`
  - Atomic temp-file commit before replacing destination files
- **Metadata & Artwork**: automatic **TagLib** metadata and embedded cover art copy
- **Batch Execution**: configurable parallel worker threads, live per-track progress/ETA, cancel support, and foreground service execution

---

## Layouts & Theming

Foonix ships a desktop-compatible `.fyl` JSON widget-tree codec (`FylCodec`) supporting `SplitterHorizontal`, `SplitterVertical`, `TabStack`, locked panes, and widget configs:

| Preset | Description |
| :--- | :--- |
| **Simple** | Clean player, queue, and bottom navigation for everyday listening |
| **Browser** | Filter columns and library tree alongside the active playlist |
| **Gallery** | Artwork-first album grid with compact floating playback bar |
| **Ember** | Warm dark split view featuring large artwork, lyrics, and spectrum |
| **Obsidian** | High-contrast AMOLED studio layout with WaveBar and VU meters |
| **Vision** | Visualiser-centric layout pairing live graphics with minimal controls |

- **Responsive Adaptation**: compact phone screens use touch-first bottom/tab navigation; medium/expanded tablets and landscape layouts render true draggable multi-pane splitters.
- **Live Layout Editor**: switch presets, add/remove/reorder widgets and splitters, lock panes, and import/export `.fyl` JSON files shared with desktop Fooyin.
- **Dynamic Theming**: Material You dynamic system colors (Android 12+), album-art accent extraction, Light / Dark / **AMOLED True Black** modes, and custom accent/surface overrides.

---

## Localization

Foonix converts all **30** upstream Fooyin v0.16.2 Qt `.ts` translations into Android `strings.xml` resources using [`scripts/convert-fooyin-translations.py`](scripts/convert-fooyin-translations.py), alongside 336 Foonix Android-specific strings. Android 13+ per-app language preferences are enabled via [`app/src/main/res/xml/locales_config.xml`](app/src/main/res/xml/locales_config.xml), and all 30 locales are selectable from the in-app Language Switcher (plus System Default).

> **Note on `ie` and `id`:** Upstream `fooyin_ie.ts` contains **Interlingue** (Occidental) — mapped to `values-ie` / `ie`. Indonesian (`id` in `locales_config.xml`) maps to Android's legacy resource directory `values-in`.

| Locale | Android `res/` | BCP-47 | Locale | Android `res/` | BCP-47 | Locale | Android `res/` | BCP-47 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `af` | `values-af` | `af` | `fr` | `values-fr` | `fr` | `pt_BR` | `values-pt-rBR` | `pt-BR` |
| `ca` | `values-ca` | `ca` | `id` | `values-in` | `id` | `ru` | `values-ru` | `ru` |
| `cs` | `values-cs` | `cs` | `ie` *(Interlingue)* | `values-ie` | `ie` | `sk` | `values-sk` | `sk` |
| `de` | `values-de` | `de` | `it` | `values-it` | `it` | `sv` | `values-sv` | `sv` |
| `el` | `values-el` | `el` | `ja` | `values-ja` | `ja` | `ta` | `values-ta` | `ta` |
| `en` | `values` | `en` | `lt` | `values-lt` | `lt` | `th` | `values-th` | `th` |
| `en_GB` | `values-en-rGB` | `en-GB` | `nb_NO` | `values-nb-rNO` | `nb-NO` | `tr` | `values-tr` | `tr` |
| `en_US` | `values-en-rUS` | `en-US` | `nl` | `values-nl` | `nl` | `uk` | `values-uk` | `uk` |
| `es` | `values-es` | `es` | `pl` | `values-pl` | `pl` | `zh_CN` | `values-zh-rCN` | `zh-CN` |
| `fi` | `values-fi` | `fi` | `pt` | `values-pt` | `pt` | `zh_Hant` | `values-zh-rTW` | `zh-TW` |

To regenerate or update translations:

```bash
python3 scripts/convert-fooyin-translations.py
```

---

## Storage Access (Dual Storage Mode)

`StorageAccessManager` supports two seamless storage modes:

1. **All Files Access (Primary)** — `MANAGE_EXTERNAL_STORAGE` (Android 11+) enables direct, high-speed POSIX file I/O for native decoders, `TagLib` write-back, `FileOps`, archive VFS (`.zip`/`.7z`/`.rar`/`.tar`), and multi-file CUE sheets.
2. **Scoped Media / SAF Fallback** — when All Files Access is not granted, Foonix falls back automatically to `READ_MEDIA_AUDIO` (Android 13+) / `READ_EXTERNAL_STORAGE` and Storage Access Framework (`DocumentFile`) tree URIs.

---

## Building from Source

### Prerequisites

- **JDK**: Temurin 21 (`JAVA_HOME` must point to JDK 21)
- **Android SDK**: API `35`, Build-Tools `35.0.0`
- **Android NDK**: `27.2.12479018`
- **CMake**: `3.22.1` + `ninja`
- **Host Tools**: `make`, `autoconf`, `automake`, `libtool`, `pkg-config`, `curl`, `tar`, `xz`, `bzip2`, `perl`, `patch`, `sha256sum`, `python3`

### Pinned Native Dependencies

Cross-compiled as static `.a` libraries for `arm64-v8a` and `x86_64` (Android API 26) via [`scripts/build-native-deps.sh`](scripts/build-native-deps.sh) with SHA-256 verification:

- **Audio Foundation**: `libogg 1.3.5`, `libvorbis 1.3.7`, `flac 1.4.3`, `opus 1.5.2`, `lame 3.100`, `wavpack 5.7.0`
- **Core Engine & Codecs**: `ffmpeg 7.1`, `oboe 1.9.3`, `mpg123 1.32.10`, `libsndfile 1.2.2`, `libopenmpt 0.7.13`, `libgme 0.6.3`, `libarchive 3.7.7`
- **DSP, Loudness & Metadata**: `taglib 2.0.2` (+ `utfcpp 4.0.6`), `libebur128 1.2.6`, `soundtouch 2.3.3`, `libsoxr 0.1.3`

### Build Steps

```bash
# 1. Configure toolchain environment
export JAVA_HOME=/path/to/temurin-21
export ANDROID_HOME=/path/to/Android/Sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmake/3.22.1/bin:$ANDROID_HOME/platform-tools:$PATH"

# 2. Cross-compile all native static dependencies (idempotent; supports --abi=arm64-v8a|x86_64|all)
./scripts/build-native-deps.sh --abi=all --jobs=$(nproc)

# 3. Build APKs and run unit tests
./gradlew assembleDebug assembleRelease testDebugUnitTest
```

> **Tip:** To run pure Kotlin/JVM unit tests without prebuilt native binaries, `:core:engine` automatically skips CMake native compilation when `native/third_party/prebuilt/arm64-v8a/lib/libavcodec.a` is not present (or force it with `-PfoonixEnableNative=true`).

---

## Upstream Attribution & License

Foonix is an independent Android port of **[Fooyin](https://github.com/fooyin/fooyin)** (`v0.16.2`), created by **Luke Taylor** and the Fooyin contributors. Translation files, `.fyl` layout concepts, title-formatting syntax, query grammar, and plugin architecture are derived from upstream Fooyin.

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) for the full text.

Third-party native libraries retain their respective open-source licenses (LGPL/GPL/BSD/MIT/Xiph).

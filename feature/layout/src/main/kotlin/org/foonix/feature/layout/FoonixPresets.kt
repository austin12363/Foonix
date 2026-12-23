package org.foonix.feature.layout

import org.foonix.core.model.FylLayout
import org.foonix.core.model.FylWidgetNode

/**
 * All 6 built-in Foonix layouts adapted from upstream Fooyin v0.16.2 `.fyl` presets:
 * `Simple`, `Browser`, `Gallery`, `Ember`, `Obsidian`, and `Vision`.
 */
object FoonixPresets {

    val Simple: FylLayout = FylLayout(
        id = "simple",
        name = "Simple",
        description = "Clean single-playlist focus with integrated artwork and transport controls.",
        isBuiltIn = true,
        root = FylWidgetNode(
            id = "simple_root",
            type = FylCodec.TYPE_SPLITTER_VERTICAL,
            title = "Simple",
            orientation = "vertical",
            properties = mapOf("Locked" to "false", "State" to "weights=0.88,0.12"),
            children = listOf(
                FylWidgetNode(
                    id = "simple_main",
                    type = FylCodec.TYPE_SPLITTER_HORIZONTAL,
                    title = "Main",
                    weight = 0.88f,
                    orientation = "horizontal",
                    properties = mapOf("Locked" to "false", "State" to "weights=0.30,0.70"),
                    children = listOf(
                        FylWidgetNode(
                            id = "simple_sidebar",
                            type = FylCodec.TYPE_SPLITTER_VERTICAL,
                            title = "Sidebar",
                            weight = 0.30f,
                            minSizeDp = 180,
                            orientation = "vertical",
                            properties = mapOf("Locked" to "false", "State" to "weights=0.58,0.42"),
                            children = listOf(
                                FylWidgetNode(
                                    id = "simple_playlist_organiser",
                                    type = "PlaylistOrganiser",
                                    title = "Playlists",
                                    weight = 0.58f,
                                    properties = mapOf("Locked" to "false", "State" to "sort=index"),
                                ),
                                FylWidgetNode(
                                    id = "simple_artwork",
                                    type = "ArtworkPanel",
                                    title = "Artwork",
                                    weight = 0.42f,
                                    properties = mapOf(
                                        "Locked" to "false",
                                        "State" to "type=front",
                                        "KeepAspectRatio" to "true",
                                    ),
                                ),
                            ),
                        ),
                        FylWidgetNode(
                            id = "simple_playlist",
                            type = "PlaylistView",
                            title = "Playlist",
                            weight = 0.70f,
                            properties = mapOf(
                                "Locked" to "false",
                                "State" to "grouped=true",
                                "HeaderScript" to "[%album artist% - ]%album%[ (%date%)]",
                                "RowScript" to "[%track%. ]%title%",
                            ),
                        ),
                    ),
                ),
                FylWidgetNode(
                    id = "simple_controls",
                    type = "PlayerControls",
                    title = "Controls",
                    weight = 0.12f,
                    minSizeDp = 64,
                    properties = mapOf(
                        "Locked" to "true",
                        "State" to "compact=false",
                        "ShowWaveform" to "true",
                    ),
                ),
            ),
        ),
    )

    val Browser: FylLayout = FylLayout(
        id = "browser",
        name = "Browser",
        description = "Cascading Filter Panels across the top with album playlist and info below.",
        isBuiltIn = true,
        root = FylWidgetNode(
            id = "browser_root",
            type = FylCodec.TYPE_SPLITTER_VERTICAL,
            title = "Browser",
            orientation = "vertical",
            properties = mapOf("Locked" to "false", "State" to "weights=0.09,0.40,0.40,0.11"),
            children = listOf(
                FylWidgetNode(
                    id = "browser_search",
                    type = "SearchBar",
                    title = "Search",
                    weight = 0.09f,
                    minSizeDp = 48,
                    properties = mapOf(
                        "Locked" to "true",
                        "State" to "mode=auto",
                        "Placeholder" to "Search library or enter Fooyin query...",
                    ),
                ),
                FylWidgetNode(
                    id = "browser_filters",
                    type = "LibraryFilters",
                    title = "Filters",
                    weight = 0.40f,
                    properties = mapOf(
                        "Locked" to "false",
                        "State" to "columns=genre,albumartist,album",
                        "Columns" to "Genre|Album Artist|Album",
                    ),
                ),
                FylWidgetNode(
                    id = "browser_bottom",
                    type = FylCodec.TYPE_SPLITTER_HORIZONTAL,
                    title = "Workspace",
                    weight = 0.40f,
                    orientation = "horizontal",
                    properties = mapOf("Locked" to "false", "State" to "weights=0.72,0.28"),
                    children = listOf(
                        FylWidgetNode(
                            id = "browser_playlist_tabs",
                            type = "PlaylistTabs",
                            title = "Playlists",
                            weight = 0.72f,
                            properties = mapOf("Locked" to "false", "State" to "tabs=true"),
                        ),
                        FylWidgetNode(
                            id = "browser_info_tabs",
                            type = FylCodec.TYPE_TAB_STACK,
                            title = "Details",
                            weight = 0.28f,
                            minSizeDp = 200,
                            properties = mapOf("Locked" to "false", "State" to "activeTab=0"),
                            children = listOf(
                                FylWidgetNode(
                                    id = "browser_artwork",
                                    type = "ArtworkPanel",
                                    title = "Cover",
                                    properties = mapOf("Locked" to "false", "State" to "type=front"),
                                ),
                                FylWidgetNode(
                                    id = "browser_selection_info",
                                    type = "SelectionInfo",
                                    title = "Info",
                                    properties = mapOf("Locked" to "false", "State" to "sections=all"),
                                ),
                                FylWidgetNode(
                                    id = "browser_queue",
                                    type = "QueueViewer",
                                    title = "Queue",
                                    properties = mapOf("Locked" to "false", "State" to "compact=true"),
                                ),
                            ),
                        ),
                    ),
                ),
                FylWidgetNode(
                    id = "browser_controls",
                    type = "PlayerControls",
                    title = "Controls",
                    weight = 0.11f,
                    minSizeDp = 64,
                    properties = mapOf("Locked" to "true", "State" to "showSeekbar=true"),
                ),
            ),
        ),
    )

    val Gallery: FylLayout = FylLayout(
        id = "gallery",
        name = "Gallery",
        description = "Visual cover-art grid browser paired with a sleek queue and lyrics drawer.",
        isBuiltIn = true,
        root = FylWidgetNode(
            id = "gallery_root",
            type = FylCodec.TYPE_SPLITTER_VERTICAL,
            title = "Gallery",
            orientation = "vertical",
            properties = mapOf("Locked" to "false", "State" to "weights=0.88,0.12"),
            children = listOf(
                FylWidgetNode(
                    id = "gallery_main",
                    type = FylCodec.TYPE_SPLITTER_HORIZONTAL,
                    title = "Gallery Split",
                    weight = 0.88f,
                    orientation = "horizontal",
                    properties = mapOf("Locked" to "false", "State" to "weights=0.66,0.34"),
                    children = listOf(
                        FylWidgetNode(
                            id = "gallery_grid",
                            type = "AlbumGallery",
                            title = "Albums",
                            weight = 0.66f,
                            properties = mapOf(
                                "Locked" to "false",
                                "State" to "mode=albums",
                                "CaptionScript" to "%album%[\\n%album artist%]",
                                "TileSizeDp" to "152",
                            ),
                        ),
                        FylWidgetNode(
                            id = "gallery_side_tabs",
                            type = FylCodec.TYPE_TAB_STACK,
                            title = "Side Panel",
                            weight = 0.34f,
                            minSizeDp = 220,
                            properties = mapOf("Locked" to "false", "State" to "activeTab=0"),
                            children = listOf(
                                FylWidgetNode(
                                    id = "gallery_playlist",
                                    type = "PlaylistView",
                                    title = "Playlist",
                                    properties = mapOf("Locked" to "false", "State" to "grouped=true"),
                                ),
                                FylWidgetNode(
                                    id = "gallery_lyrics",
                                    type = "LyricsView",
                                    title = "Lyrics",
                                    properties = mapOf("Locked" to "false", "State" to "autoScroll=true"),
                                ),
                                FylWidgetNode(
                                    id = "gallery_tree",
                                    type = "LibraryTree",
                                    title = "Library",
                                    properties = mapOf(
                                        "Locked" to "false",
                                        "State" to "preset=artist_album",
                                        "Script" to "%album artist%|%album%[ (%date%)]|%title%",
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                FylWidgetNode(
                    id = "gallery_controls",
                    type = "PlayerControls",
                    title = "Controls",
                    weight = 0.12f,
                    minSizeDp = 64,
                    properties = mapOf("Locked" to "true", "State" to "showWaveBar=true"),
                ),
            ),
        ),
    )

    val Ember: FylLayout = FylLayout(
        id = "ember",
        name = "Ember",
        description = "Warm balanced studio layout with Library Tree, artwork, WaveBar, and lyrics.",
        isBuiltIn = true,
        root = FylWidgetNode(
            id = "ember_root",
            type = FylCodec.TYPE_SPLITTER_VERTICAL,
            title = "Ember",
            orientation = "vertical",
            properties = mapOf("Locked" to "false", "State" to "weights=0.80,0.08,0.12"),
            children = listOf(
                FylWidgetNode(
                    id = "ember_main",
                    type = FylCodec.TYPE_SPLITTER_HORIZONTAL,
                    title = "Workspace",
                    weight = 0.80f,
                    orientation = "horizontal",
                    properties = mapOf("Locked" to "false", "State" to "weights=0.25,0.48,0.27"),
                    children = listOf(
                        FylWidgetNode(
                            id = "ember_left_tabs",
                            type = FylCodec.TYPE_TAB_STACK,
                            title = "Browse",
                            weight = 0.25f,
                            minSizeDp = 180,
                            properties = mapOf("Locked" to "false", "State" to "activeTab=0"),
                            children = listOf(
                                FylWidgetNode(
                                    id = "ember_tree",
                                    type = "LibraryTree",
                                    title = "Library",
                                    properties = mapOf(
                                        "Locked" to "false",
                                        "State" to "expanded=false",
                                        "Script" to "%album artist%|%album%|%title%",
                                    ),
                                ),
                                FylWidgetNode(
                                    id = "ember_folders",
                                    type = "DirectoryBrowser",
                                    title = "Folders",
                                    properties = mapOf("Locked" to "false", "State" to "showArchives=true"),
                                ),
                                FylWidgetNode(
                                    id = "ember_organiser",
                                    type = "PlaylistOrganiser",
                                    title = "Playlists",
                                    properties = mapOf("Locked" to "false", "State" to "showCounts=true"),
                                ),
                            ),
                        ),
                        FylWidgetNode(
                            id = "ember_center",
                            type = "PlaylistView",
                            title = "Playlist",
                            weight = 0.48f,
                            properties = mapOf(
                                "Locked" to "false",
                                "State" to "grouped=true",
                                "HeaderScript" to "[%album artist% - ]%album%[ (%year%)]",
                            ),
                        ),
                        FylWidgetNode(
                            id = "ember_right",
                            type = FylCodec.TYPE_SPLITTER_VERTICAL,
                            title = "Now Playing",
                            weight = 0.27f,
                            minSizeDp = 190,
                            orientation = "vertical",
                            properties = mapOf("Locked" to "false", "State" to "weights=0.48,0.52"),
                            children = listOf(
                                FylWidgetNode(
                                    id = "ember_artwork",
                                    type = "ArtworkPanel",
                                    title = "Artwork",
                                    weight = 0.48f,
                                    properties = mapOf("Locked" to "false", "State" to "type=front"),
                                ),
                                FylWidgetNode(
                                    id = "ember_right_tabs",
                                    type = FylCodec.TYPE_TAB_STACK,
                                    title = "Context",
                                    weight = 0.52f,
                                    properties = mapOf("Locked" to "false", "State" to "activeTab=0"),
                                    children = listOf(
                                        FylWidgetNode(
                                            id = "ember_lyrics",
                                            type = "LyricsView",
                                            title = "Lyrics",
                                            properties = mapOf("Locked" to "false", "State" to "synced=true"),
                                        ),
                                        FylWidgetNode(
                                            id = "ember_info",
                                            type = "SelectionInfo",
                                            title = "Properties",
                                            properties = mapOf("Locked" to "false", "State" to "compact=false"),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
                FylWidgetNode(
                    id = "ember_wavebar",
                    type = "WaveBar",
                    title = "WaveBar",
                    weight = 0.08f,
                    minSizeDp = 44,
                    properties = mapOf("Locked" to "false", "State" to "mode=rms"),
                ),
                FylWidgetNode(
                    id = "ember_controls",
                    type = "PlayerControls",
                    title = "Controls",
                    weight = 0.12f,
                    minSizeDp = 64,
                    properties = mapOf("Locked" to "true", "State" to "accent=ember"),
                ),
            ),
        ),
    )

    val Obsidian: FylLayout = FylLayout(
        id = "obsidian",
        name = "Obsidian",
        description = "High-contrast dark audiophile layout with ScriptDisplay, VU Meter, and Spectrum.",
        isBuiltIn = true,
        root = FylWidgetNode(
            id = "obsidian_root",
            type = FylCodec.TYPE_SPLITTER_VERTICAL,
            title = "Obsidian",
            orientation = "vertical",
            properties = mapOf("Locked" to "false", "State" to "weights=0.14,0.74,0.12"),
            children = listOf(
                FylWidgetNode(
                    id = "obsidian_header",
                    type = FylCodec.TYPE_SPLITTER_HORIZONTAL,
                    title = "Header",
                    weight = 0.14f,
                    minSizeDp = 72,
                    orientation = "horizontal",
                    properties = mapOf("Locked" to "false", "State" to "weights=0.68,0.32"),
                    children = listOf(
                        FylWidgetNode(
                            id = "obsidian_script",
                            type = "ScriptDisplay",
                            title = "Now Playing Script",
                            weight = 0.68f,
                            properties = mapOf(
                                "Locked" to "false",
                                "State" to "align=start",
                                "Script" to "[%artist% — ]%title%\\n<%album%[ • %codec% %samplerate%Hz]>",
                            ),
                        ),
                        FylWidgetNode(
                            id = "obsidian_vumeter",
                            type = "VUMeter",
                            title = "VU Meter",
                            weight = 0.32f,
                            properties = mapOf("Locked" to "false", "State" to "style=bar"),
                        ),
                    ),
                ),
                FylWidgetNode(
                    id = "obsidian_body",
                    type = FylCodec.TYPE_SPLITTER_HORIZONTAL,
                    title = "Body",
                    weight = 0.74f,
                    orientation = "horizontal",
                    properties = mapOf("Locked" to "false", "State" to "weights=0.62,0.38"),
                    children = listOf(
                        FylWidgetNode(
                            id = "obsidian_playlist",
                            type = "PlaylistView",
                            title = "Playlist",
                            weight = 0.62f,
                            properties = mapOf("Locked" to "false", "State" to "dense=true"),
                        ),
                        FylWidgetNode(
                            id = "obsidian_right",
                            type = FylCodec.TYPE_SPLITTER_VERTICAL,
                            title = "Analyser",
                            weight = 0.38f,
                            orientation = "vertical",
                            properties = mapOf("Locked" to "false", "State" to "weights=0.55,0.45"),
                            children = listOf(
                                FylWidgetNode(
                                    id = "obsidian_artwork",
                                    type = "ArtworkPanel",
                                    title = "Cover",
                                    weight = 0.55f,
                                    properties = mapOf("Locked" to "false", "State" to "type=front"),
                                ),
                                FylWidgetNode(
                                    id = "obsidian_spectrum",
                                    type = "Spectrum",
                                    title = "Spectrum",
                                    weight = 0.45f,
                                    properties = mapOf("Locked" to "false", "State" to "bands=64"),
                                ),
                            ),
                        ),
                    ),
                ),
                FylWidgetNode(
                    id = "obsidian_controls",
                    type = "PlayerControls",
                    title = "Controls",
                    weight = 0.12f,
                    minSizeDp = 64,
                    properties = mapOf("Locked" to "true", "State" to "style=minimal"),
                ),
            ),
        ),
    )

    val Vision: FylLayout = FylLayout(
        id = "vision",
        name = "Vision",
        description = "Immersive artwork & visualiser showcase with tabbed library, queue, and lyrics.",
        isBuiltIn = true,
        root = FylWidgetNode(
            id = "vision_root",
            type = FylCodec.TYPE_SPLITTER_VERTICAL,
            title = "Vision",
            orientation = "vertical",
            properties = mapOf("Locked" to "false", "State" to "weights=0.88,0.12"),
            children = listOf(
                FylWidgetNode(
                    id = "vision_main",
                    type = FylCodec.TYPE_SPLITTER_HORIZONTAL,
                    title = "Vision Main",
                    weight = 0.88f,
                    orientation = "horizontal",
                    properties = mapOf("Locked" to "false", "State" to "weights=0.46,0.54"),
                    children = listOf(
                        FylWidgetNode(
                            id = "vision_stage",
                            type = FylCodec.TYPE_SPLITTER_VERTICAL,
                            title = "Stage",
                            weight = 0.46f,
                            orientation = "vertical",
                            properties = mapOf("Locked" to "false", "State" to "weights=0.62,0.38"),
                            children = listOf(
                                FylWidgetNode(
                                    id = "vision_artwork",
                                    type = "ArtworkPanel",
                                    title = "Artwork",
                                    weight = 0.62f,
                                    properties = mapOf("Locked" to "false", "State" to "blurBg=true"),
                                ),
                                FylWidgetNode(
                                    id = "vision_vis_tabs",
                                    type = FylCodec.TYPE_TAB_STACK,
                                    title = "Visualiser",
                                    weight = 0.38f,
                                    properties = mapOf("Locked" to "false", "State" to "activeTab=0"),
                                    children = listOf(
                                        FylWidgetNode(
                                            id = "vision_spectrum",
                                            type = "Spectrum",
                                            title = "Spectrum",
                                            properties = mapOf("Locked" to "false", "State" to "mode=bars"),
                                        ),
                                        FylWidgetNode(
                                            id = "vision_oscilloscope",
                                            type = "Oscilloscope",
                                            title = "Scope",
                                            properties = mapOf("Locked" to "false", "State" to "stereo=true"),
                                        ),
                                        FylWidgetNode(
                                            id = "vision_spectrogram",
                                            type = "Spectrogram",
                                            title = "Spectrogram",
                                            properties = mapOf("Locked" to "false", "State" to "palette=inferno"),
                                        ),
                                    ),
                                ),
                            ),
                        ),
                        FylWidgetNode(
                            id = "vision_tabs",
                            type = FylCodec.TYPE_TAB_STACK,
                            title = "Library & Lyrics",
                            weight = 0.54f,
                            properties = mapOf("Locked" to "false", "State" to "activeTab=0"),
                            children = listOf(
                                FylWidgetNode(
                                    id = "vision_playlist",
                                    type = "PlaylistView",
                                    title = "Playlist",
                                    properties = mapOf("Locked" to "false", "State" to "grouped=true"),
                                ),
                                FylWidgetNode(
                                    id = "vision_lyrics",
                                    type = "LyricsView",
                                    title = "Lyrics",
                                    properties = mapOf("Locked" to "false", "State" to "fontScale=1.15"),
                                ),
                                FylWidgetNode(
                                    id = "vision_filters",
                                    type = "LibraryFilters",
                                    title = "Filters",
                                    properties = mapOf("Locked" to "false", "State" to "columns=genre,artist,album"),
                                ),
                                FylWidgetNode(
                                    id = "vision_queue",
                                    type = "QueueViewer",
                                    title = "Queue",
                                    properties = mapOf("Locked" to "false", "State" to "compact=false"),
                                ),
                            ),
                        ),
                    ),
                ),
                FylWidgetNode(
                    id = "vision_controls",
                    type = "PlayerControls",
                    title = "Controls",
                    weight = 0.12f,
                    minSizeDp = 64,
                    properties = mapOf("Locked" to "true", "State" to "showWaveBar=true"),
                ),
            ),
        ),
    )

    val allPresets: List<FylLayout> = listOf(
        Simple,
        Browser,
        Gallery,
        Ember,
        Obsidian,
        Vision,
    )

    fun byId(id: String): FylLayout? =
        allPresets.firstOrNull { it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true) }
}

package org.foonix.core.model

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelSerializationTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun trackPropertiesAndSerialization() {
        val track = Track(
            id = 42L,
            path = "/storage/emulated/0/Music/Artist/Album/01 Track.flac",
            title = "Track One",
            artists = listOf("Artist A", "Artist B"),
            album = "My Album",
            trackNumber = "1",
            extraTags = mapOf("LABEL" to listOf("Indie Rec")),
        )
        assertEquals("Artist A", track.primaryArtist)
        assertEquals("Artist A", track.effectiveAlbumArtist)
        assertEquals("01 Track.flac", track.fileNameWithExt)
        assertEquals("01 Track", track.fileName)
        assertEquals("flac", track.extension)
        assertEquals("Album", track.directoryName)
        assertEquals(listOf("Indie Rec"), track.tagValues("label"))

        val encoded = json.encodeToString(track)
        val decoded = json.decodeFromString<Track>(encoded)
        assertEquals(track, decoded)
    }

    @Test
    fun layoutAndPluginRoundTrip() {
        val layout = FylLayout(
            id = "obsidian",
            name = "Obsidian",
            isBuiltIn = true,
            root = FylWidgetNode(
                id = "root",
                type = "splitter",
                orientation = "vertical",
                children = listOf(
                    FylWidgetNode(id = "lib", type = "library_tree", weight = 0.7f),
                    FylWidgetNode(id = "ctrl", type = "player_controls", weight = 0.3f),
                ),
            ),
        )
        val plugin = PluginDescriptor(
            id = "output.aaudio",
            name = "AAudio Low-Latency",
            category = PluginCategory.OUTPUT,
            settings = listOf(
                PluginSetting(
                    key = "buffer_frames",
                    title = "Buffer Frames",
                    type = PluginSettingType.INT,
                    defaultValue = "256",
                ),
            ),
        )
        assertEquals(layout, json.decodeFromString<FylLayout>(json.encodeToString(layout)))
        assertEquals(plugin, json.decodeFromString<PluginDescriptor>(json.encodeToString(plugin)))
        assertTrue(EqualiserConfig().bands.size == 10)
    }
}

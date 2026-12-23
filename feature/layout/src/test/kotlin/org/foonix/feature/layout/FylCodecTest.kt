package org.foonix.feature.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FylCodecTest {

    @Test
    fun roundTripAllSixPresets() {
        val expectedNames = listOf("Simple", "Browser", "Gallery", "Ember", "Obsidian", "Vision")
        assertEquals(expectedNames, FoonixPresets.allPresets.map { it.name })

        FoonixPresets.allPresets.forEach { preset ->
            val encoded = FylCodec.encode(preset, pretty = true)
            assertTrue("Preset ${preset.name} must emit Name", encoded.contains("\"Name\": \"${preset.name}\""))
            assertTrue("Preset ${preset.name} must emit Widgets", encoded.contains("\"Widgets\""))
            assertTrue("Preset ${preset.name} must emit Locked", encoded.contains("\"Locked\""))
            assertTrue("Preset ${preset.name} must emit State", encoded.contains("\"State\""))

            val decoded = FylCodec.decode(encoded).getOrThrow()
            assertEquals("Name mismatch for ${preset.name}", preset.name, decoded.name)
            assertEquals("Root id mismatch for ${preset.name}", preset.root.id, decoded.root.id)
            assertEquals("Root type mismatch for ${preset.name}", preset.root.type, decoded.root.type)
            assertEquals(
                "Leaf count mismatch for ${preset.name}",
                FylCodec.flattenLeafWidgets(preset.root).map { it.id },
                FylCodec.flattenLeafWidgets(decoded.root).map { it.id },
            )
            assertEquals(
                "Leaf types mismatch for ${preset.name}",
                FylCodec.flattenLeafWidgets(preset.root).map { it.type },
                FylCodec.flattenLeafWidgets(decoded.root).map { it.type },
            )
        }
    }

    @Test
    fun parsesDesktopFooyinStyleFylDocument() {
        val desktopJson = """
            {
              "Name": "Desktop Fooyin Export",
              "Widgets": [
                {
                  "SplitterHorizontal": {
                    "ID": "main-split",
                    "Locked": true,
                    "State": "AAAA/w==",
                    "Widgets": [
                      {
                        "LibraryTree": {
                          "ID": "lib-tree",
                          "Locked": false,
                          "State": "preset=0",
                          "Script": "%album artist%|%album%"
                        }
                      },
                      {
                        "TabStack": {
                          "ID": "right-tabs",
                          "Locked": false,
                          "State": "activeTab=1",
                          "Widgets": [
                            { "PlaylistView": { "ID": "pl-1", "State": "" } },
                            { "LyricsView": { "ID": "lyr-1", "State": "" } }
                          ]
                        }
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val decoded = FylCodec.decode(desktopJson).getOrThrow()
        assertEquals("Desktop Fooyin Export", decoded.name)
        assertEquals(FylCodec.TYPE_SPLITTER_HORIZONTAL, decoded.root.type)
        assertTrue(FylCodec.isLocked(decoded.root))
        assertEquals("AAAA/w==", decoded.root.properties["State"])
        assertEquals(2, decoded.root.children.size)

        val tree = decoded.root.children[0]
        assertEquals("LibraryTree", tree.type)
        assertFalse(FylCodec.isLocked(tree))
        assertEquals("%album artist%|%album%", tree.properties["Script"])

        val tabs = decoded.root.children[1]
        assertEquals(FylCodec.TYPE_TAB_STACK, tabs.type)
        assertEquals(listOf("pl-1", "lyr-1"), tabs.children.map { it.id })
    }

    @Test
    fun rejectsMalformedJson() {
        assertTrue(FylCodec.decode("").isFailure)
        assertTrue(FylCodec.decode("[]").isFailure)
        assertTrue(FylCodec.decode("""{"Name":"NoWidgets"}""").isFailure)
    }

    @Test
    fun albumArtColorQuantizerFindsVibrantAccent() {
        val pixels = IntArray(400) { idx ->
            if (idx < 300) 0xFF1A1A1D.toInt() else 0xFFE06C2F.toInt()
        }
        val palette = AlbumArtColorExtractor.extractPalette(pixels)
        assertTrue(palette != null)
        assertTrue("Vibrant color should be warm orange", palette!!.vibrant.red > palette.vibrant.blue)
    }
}

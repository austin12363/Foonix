package org.foonix.core.plugins

import org.foonix.core.model.LyricsDocument
import org.foonix.core.model.LyricsLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
    @Test
    fun parsesSyncedLrcWithMetadataOffsetAndMultipleTimestamps() {
        val raw = """
            [ti:Starlight]
            [ar:Muse]
            [offset:500]
            [00:10.50][01:05.00]Hold you in my arms
            [00:20.00]I just wanted to hold
        """.trimIndent()

        val doc = LrcParser.parse(raw, trackKey = "t1")
        assertTrue(doc.isSynced)
        assertEquals("Starlight", doc.title)
        assertEquals("Muse", doc.artist)
        assertEquals(500L, doc.offsetMs)
        assertEquals(3, doc.lines.size)
        assertEquals(11_000L, doc.lines[0].timestampMs)
        assertEquals("Hold you in my arms", doc.lines[0].text)
        assertEquals(20_500L, doc.lines[1].timestampMs)
        assertEquals(65_500L, doc.lines[2].timestampMs)
    }

    @Test
    fun writesAndRoundTripsSyncedAndPlainLyrics() {
        val synced = LyricsDocument(
            trackKey = "k1",
            title = "Song",
            artist = "Band",
            isSynced = true,
            lines = listOf(
                LyricsLine(1_230L, "First line"),
                LyricsLine(65_400L, "Second line"),
            ),
        )
        val written = LrcParser.write(synced)
        assertTrue(written.contains("[ti:Song]"))
        assertTrue(written.contains("[00:01.23]First line"))
        assertTrue(written.contains("[01:05.40]Second line"))

        val plain = LrcParser.parse("Line one\nLine two")
        assertFalse(plain.isSynced)
        assertEquals(2, plain.lines.size)
    }

    @Test
    fun parsesRadioIcyMetadata() {
        val meta = RadioBrowserService.parseIcyMetadata("StreamTitle='Pink Floyd - Time';StreamUrl='https://example.com';")
        assertEquals("Pink Floyd - Time", meta.streamTitle)
        assertEquals("https://example.com", meta.streamUrl)
    }
}

package org.foonix.core.storage

import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class CueParserTest {
    @Test
    fun parsesBomMultiFileAndRemMetadata() {
        val cue = "\uFEFF" + """
            REM GENRE "Progressive Rock"
            REM DATE 1973
            REM DISCID 750A0A0A
            REM COMMENT "ExactAudioCopy"
            REM REPLAYGAIN_ALBUM_GAIN -6.25 dB
            REM REPLAYGAIN_ALBUM_PEAK 0.987654
            PERFORMER "Pink Floyd"
            TITLE "The Dark Side of the Moon"
            FILE "disc1.flac" WAVE
              TRACK 01 AUDIO
                TITLE "Speak to Me"
                PERFORMER "Pink Floyd"
                REM REPLAYGAIN_TRACK_GAIN -5.10 dB
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Breathe"
                INDEX 00 01:05:00
                INDEX 01 01:07:37
            FILE "disc2.flac" WAVE
              TRACK 03 AUDIO
                TITLE "Money"
                INDEX 01 00:00:00
        """.trimIndent()

        val sheet = CueParser.parse(cue, "/music/dsotm")
        assertEquals("Progressive Rock", sheet.genre)
        assertEquals("1973", sheet.date)
        assertEquals("750A0A0A", sheet.discId)
        assertEquals("ExactAudioCopy", sheet.comment)
        assertEquals(-6.25f, sheet.replayGainAlbumGain)
        assertEquals(0.987654f, sheet.replayGainAlbumPeak)
        assertEquals(3, sheet.tracks.size)

        assertEquals("/music/dsotm/disc1.flac", sheet.tracks[0].filePath)
        assertEquals("Speak to Me", sheet.tracks[0].title)
        assertEquals(-5.10f, sheet.tracks[0].replayGainTrackGain)
        assertEquals(65_000L, sheet.tracks[0].durationMs)

        assertEquals(65_000L, sheet.tracks[1].index00Ms)
        assertEquals(67_493L, sheet.tracks[1].index01Ms)
        assertEquals("/music/dsotm/disc2.flac", sheet.tracks[2].filePath)
        assertEquals("Pink Floyd", sheet.tracks[2].performer)

        val subTracks = CueParser.toSubsongTracks(sheet, "/music/dsotm/album.cue", libraryId = 7L)
        assertEquals(3, subTracks.size)
        assertEquals(1, subTracks[0].subsong)
        assertEquals(1973, subTracks[0].year)
        assertEquals(7L, subTracks[0].libraryId)
        assertNotNull(subTracks[0].cuePath)
    }

    @Test
    fun writesValidCueSheet() {
        val tracks = listOf(
            Track(path = "/a.flac", title = "Intro", artists = listOf("Artist"), album = "Album", durationMs = 60_000L),
            Track(path = "/b.flac", title = "Main", artists = listOf("Artist"), album = "Album", durationMs = 120_000L),
        )
        val written = CueParser.write(tracks, "Album.flac", genre = "Ambient", date = "2024")
        val reparsed = CueParser.parse(written, "/out")
        assertEquals(2, reparsed.tracks.size)
        assertEquals("Intro", reparsed.tracks[0].title)
        assertEquals("Main", reparsed.tracks[1].title)
        assertEquals(60_000L, reparsed.tracks[1].index01Ms)
    }
}

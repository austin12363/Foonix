package org.foonix.core.storage

import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaylistCodecTest {
    private val sampleTracks = listOf(
        Track(
            path = "/music/Artist/Album/01 One.flac",
            title = "Track One",
            artists = listOf("Artist A"),
            album = "My Album",
            durationMs = 185_000L,
            subsong = 1,
            offsetMs = 0L,
            cuePath = "/music/Artist/Album/album.cue",
        ),
        Track(
            path = "/music/Artist/Album/02 Two.flac",
            title = "Track Two & More",
            artists = listOf("Artist B"),
            album = "My Album",
            durationMs = 240_000L,
        ),
    )

    @Test
    fun roundTripsM3u8PlsXspfFplAndCue() {
        val m3u8 = PlaylistCodec.write(sampleTracks, PlaylistFormat.M3U8)
        val fromM3u8 = PlaylistCodec.read(m3u8, PlaylistFormat.M3U8)
        assertEquals(2, fromM3u8.size)
        assertEquals("Track One", fromM3u8[0].title)
        assertEquals("Artist A", fromM3u8[0].primaryArtist)
        assertEquals(185_000L, fromM3u8[0].durationMs)

        val pls = PlaylistCodec.write(sampleTracks, PlaylistFormat.PLS)
        val fromPls = PlaylistCodec.read(pls, PlaylistFormat.PLS)
        assertEquals(2, fromPls.size)
        assertEquals("Track Two & More", fromPls[1].title)

        val xspf = PlaylistCodec.write(sampleTracks, PlaylistFormat.XSPF, "Mix")
        val fromXspf = PlaylistCodec.read(xspf, PlaylistFormat.XSPF)
        assertEquals(2, fromXspf.size)
        assertEquals("Track Two & More", fromXspf[1].title)
        assertEquals("My Album", fromXspf[0].album)

        val fpl = PlaylistCodec.write(sampleTracks, PlaylistFormat.FPL, "Mix")
        val fromFpl = PlaylistCodec.read(fpl, PlaylistFormat.FPL)
        assertEquals(sampleTracks, fromFpl)

        val cue = PlaylistCodec.write(sampleTracks, PlaylistFormat.CUE, "My Album")
        val fromCue = PlaylistCodec.read(cue, PlaylistFormat.CUE, "/music/Artist/Album")
        assertEquals(2, fromCue.size)
        assertEquals("Track One", fromCue[0].title)
    }

    @Test
    fun detectsPlaylistFormat() {
        assertEquals(PlaylistFormat.M3U, PlaylistCodec.detectFormat("list.m3u"))
        assertEquals(PlaylistFormat.M3U8, PlaylistCodec.detectFormat("list.M3U8"))
        assertEquals(PlaylistFormat.PLS, PlaylistCodec.detectFormat("radio.pls"))
        assertEquals(PlaylistFormat.XSPF, PlaylistCodec.detectFormat("mix.xspf"))
        assertEquals(PlaylistFormat.FPL, PlaylistCodec.detectFormat("saved.fpl"))
        assertEquals(PlaylistFormat.CUE, PlaylistCodec.detectFormat("album.cue"))
    }
}

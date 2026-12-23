package org.foonix.core.scripting

import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleFormatterTest {
    private val formatter = TitleFormatter()

    private val sampleTrack = Track(
        id = 1L,
        path = "/storage/emulated/0/Music/The Beatles/Abbey Road/01 Come Together.flac",
        title = "Come Together",
        artists = listOf("The Beatles"),
        albumArtist = "",
        album = "Abbey Road",
        trackNumber = "1",
        trackTotal = "17",
        discNumber = "1",
        discTotal = "1",
        genres = listOf("Rock", "Classic Rock"),
        date = "1969-09-26",
        year = 1969,
        durationMs = 259_000L,
        bitrate = 960,
        sampleRate = 44100,
        bitDepth = 16,
        channels = 2,
        codec = "FLAC",
        rating = 5f,
        playCount = 12,
        replayGainTrackGain = -5.4f,
        extraTags = mapOf("MOOD" to listOf("Groovy")),
    )

    @Test
    fun basicFieldsAndFallbacks() {
        assertEquals("The Beatles - Abbey Road - 01 - Come Together",
            formatter.format("%album artist% - %album% - %track% - %title%", sampleTrack))
        assertEquals("1", formatter.format("%tracknumber%", sampleTrack))
        assertEquals("1", formatter.format("%disc%", sampleTrack))
        assertEquals("4:19", formatter.format("%length%", sampleTrack))
        assertEquals("259", formatter.format("%length_seconds%", sampleTrack))
        assertEquals("960", formatter.format("%bitrate%", sampleTrack))
        assertEquals("44100", formatter.format("%samplerate%", sampleTrack))
        assertEquals("2", formatter.format("%channels%", sampleTrack))
        assertEquals("FLAC", formatter.format("%codec%", sampleTrack))
        assertEquals("01 Come Together", formatter.format("%filename%", sampleTrack))
        assertEquals("01 Come Together.flac", formatter.format("%filename_ext%", sampleTrack))
        assertEquals("Abbey Road", formatter.format("%directoryname%", sampleTrack))
        assertEquals("5", formatter.format("%rating%", sampleTrack))
        assertEquals("12", formatter.format("%playcount%", sampleTrack))
        assertEquals("-5.40 dB", formatter.format("%replaygain_track_gain%", sampleTrack))
        assertEquals("Groovy", formatter.format("%MOOD%", sampleTrack))
        assertEquals("Come Together", formatter.format("%TITLE%", sampleTrack))
    }

    @Test
    fun optionalDimmedQuotedAndRgb() {
        val noComment = formatter.format("%title%[ - %comment%]", sampleTrack)
        assertEquals("Come Together", noComment)
        val withAlbum = formatter.format("%title%[ '('%album%')']", sampleTrack)
        assertEquals("Come Together (Abbey Road)", withAlbum)

        val rich = formatter.formatRich("\$rgb(255,128,0)%title%< - %album%>", sampleTrack)
        assertEquals("Come Together - Abbey Road", rich.plainText)
        assertEquals(2, rich.spans.size)
        assertEquals("#FF8000", rich.spans[0].colorHex)
        assertFalse(rich.spans[0].dimmed)
        assertTrue(rich.spans[1].dimmed)
        assertEquals("#FF8000", rich.spans[1].colorHex)
    }

    @Test
    fun controlFunctions() {
        assertEquals("YES", formatter.format("\$if(%title%,YES,NO)", sampleTrack))
        assertEquals("NO", formatter.format("\$if(%comment%,YES,NO)", sampleTrack))
        assertEquals("Abbey Road", formatter.format("\$if2(%comment%,%album%)", sampleTrack))
        assertEquals("fallback", formatter.format("\$if3(%comment%,%composer%,fallback)", sampleTrack))
        assertEquals("eq", formatter.format("\$ifequal(5,5,eq,ne)", sampleTrack))
        assertEquals("gt", formatter.format("\$ifgreater(10,3,gt,le)", sampleTrack))
        assertEquals("long", formatter.format("\$iflonger(hello,3,long,short)", sampleTrack))
        assertEquals("ok", formatter.format("\$if(\$and(%title%,%album%),ok,no)", sampleTrack))
        assertEquals("ok", formatter.format("\$if(\$or(%comment%,%album%),ok,no)", sampleTrack))
        assertEquals("ok", formatter.format("\$if(\$not(%comment%),ok,no)", sampleTrack))
        assertEquals("ok", formatter.format("\$if(\$xor(%comment%,%album%),ok,no)", sampleTrack))
        assertEquals("two", formatter.format("\$select(2,one,two,three)", sampleTrack))
        assertEquals("stored!", formatter.format("\$puts(k,stored!)\$get(k)", sampleTrack))
    }

    @Test
    fun stringFunctions() {
        assertEquals("13", formatter.format("\$len(%title%)", sampleTrack))
        assertEquals("Come", formatter.format("\$left(%title%,4)", sampleTrack))
        assertEquals("Together", formatter.format("\$right(%title%,8)", sampleTrack))
        assertEquals("Come", formatter.format("\$cut(%title%,4)", sampleTrack))
        assertEquals("hi___", formatter.format("\$pad(hi,5,_)", sampleTrack))
        assertEquals("___hi", formatter.format("\$pad_right(hi,5,_)", sampleTrack))
        assertEquals("aXb", formatter.format("\$insert(ab,X,1)", sampleTrack))
        assertEquals("Come Apart", formatter.format("\$replace(%title%,Together,Apart)", sampleTrack))
        assertEquals("come together", formatter.format("\$lower(%title%)", sampleTrack))
        assertEquals("COME TOGETHER", formatter.format("\$upper(%title%)", sampleTrack))
        assertEquals("Hello World", formatter.format("\$caps(hELLO wORLD)", sampleTrack))
        assertEquals("Hello WORLD", formatter.format("\$caps2(hello WORLD)", sampleTrack))
        assertEquals("hi", formatter.format("\$trim('  hi  ')", sampleTrack))
        assertEquals("6", formatter.format("\$strstr(%title%,Together)", sampleTrack))
        assertEquals("2", formatter.format("\$strchr(%title%,o)", sampleTrack))
        assertEquals("7", formatter.format("\$strrchr(%title%,o)", sampleTrack))
        assertEquals("me To", formatter.format("\$substr(%title%,3,7)", sampleTrack))
        assertEquals("Beatles, The", formatter.format("\$swapprefix(%artist%)", sampleTrack))
        assertEquals("Beatles", formatter.format("\$stripprefix(%artist%)", sampleTrack))
        assertEquals("CT", formatter.format("\$abbr(%title%)", sampleTrack))
        assertEquals("007", formatter.format("\$num(7,3)", sampleTrack))
        assertEquals("aaa", formatter.format("\$repeat(a,3)", sampleTrack))
        assertEquals("cafe", formatter.format("\$ascii(café)", sampleTrack))
        assertEquals("Come ...", formatter.format("\$elide_end(%title%,8)", sampleTrack))
        assertEquals("Co...er", formatter.format("\$elide_mid(%title%,7)", sampleTrack))
        assertEquals("\n\tA", formatter.format("\$crlf()\$tab()\$char(65)", sampleTrack))
        assertEquals("Abbey Road", formatter.format("\$directory(%path%)", sampleTrack))
        assertEquals("01 Come Together", formatter.format("\$filename(%path%)", sampleTrack))
        assertEquals("flac", formatter.format("\$ext(%path%)", sampleTrack))
        assertEquals("same", formatter.format("\$if(\$strcmp(Ab,Ab),same,diff)", sampleTrack))
        assertEquals("same", formatter.format("\$if(\$stricmp(Ab,ab),same,diff)", sampleTrack))
    }

    @Test
    fun mathTimeAndAggregates() {
        assertEquals("10", formatter.format("\$add(2,3,5)", sampleTrack))
        assertEquals("4", formatter.format("\$sub(10,4,2)", sampleTrack))
        assertEquals("24", formatter.format("\$mul(2,3,4)", sampleTrack))
        assertEquals("5", formatter.format("\$div(20,4)", sampleTrack))
        assertEquals("2", formatter.format("\$mod(14,4)", sampleTrack))
        assertEquals("2", formatter.format("\$min(9,2,5)", sampleTrack))
        assertEquals("9", formatter.format("\$max(9,2,5)", sampleTrack))
        assertEquals("yes", formatter.format("\$if(\$greater(5,2),yes,no)", sampleTrack))
        assertEquals("yes", formatter.format("\$if(\$longer(abcd,ab),yes,no)", sampleTrack))
        assertEquals("5", formatter.format("\$muldiv(10,2,4)", sampleTrack))

        assertEquals("1:30", formatter.format("\$ms2hms(90000)", sampleTrack))
        assertEquals("1:30", formatter.format("\$time(90)", sampleTrack))
        assertEquals("1969", formatter.format("\$year(%date%)", sampleTrack))
        assertEquals("1969-09-26", formatter.format("\$date(%date%)", sampleTrack))
        assertTrue(formatter.format("\$now()", sampleTrack).matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))

        val t2 = sampleTrack.copy(id = 2L, durationMs = 121_000L, bitrate = 320)
        val list = listOf(sampleTrack, t2)
        assertEquals("2", formatter.formatTracklist("\$count()", list))
        assertEquals("1280", formatter.formatTracklist("\$sum(bitrate)", list))
        assertEquals("640", formatter.formatTracklist("\$avg(bitrate)", list))
        assertEquals("320", formatter.formatTracklist("\$min(bitrate)", list))
        assertEquals("960", formatter.formatTracklist("\$max(bitrate)", list))
        assertEquals("6:20", formatter.formatTracklist("\$pl_total_duration()", list))
    }
}

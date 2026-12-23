package org.foonix.core.engine

import org.foonix.core.model.ConflictPolicy
import org.foonix.core.model.ConversionMode
import org.foonix.core.model.ConversionRequest
import org.foonix.core.model.EncoderProfile
import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConverterControllerTest {
    private val flacProfile = EncoderProfile(
        id = "flac",
        name = "FLAC",
        codec = "flac",
        container = "flac",
        extension = "flac",
        isLossless = true,
    )

    private val track1 = Track(
        path = "/src/song1.wav",
        title = "Track: One?",
        artists = listOf("Artist Name"),
        albumArtist = "Album Artist",
        album = "Best/Album",
        trackNumber = "1",
        durationMs = 120_000L,
    )

    private val track2 = Track(
        path = "/src/song2.wav",
        title = "Track Two",
        artists = listOf("Artist Name"),
        albumArtist = "Album Artist",
        album = "Best/Album",
        trackNumber = "2",
        durationMs = 150_000L,
    )

    @Test
    fun resolvesPatternAndSanitizesIllegalCharacters() {
        val controller = ConverterController(fileExists = { false })
        val req = ConversionRequest(
            id = "job-1",
            tracks = listOf(track1),
            encoderProfile = flacProfile,
            outputDirectory = "/out/music/",
            outputPattern = "%album artist%/%album%/%track% - %title%",
        )

        val resolved = controller.resolveOutputPath(req, track1, listIndex = 1, listTotal = 1)
        assertEquals("/out/music/Album Artist/Best_Album/01 - Track_ One_.flac", resolved)
    }

    @Test
    fun conflictPoliciesSkipOverwriteAndRename() {
        val existing = setOf(
            "/out/a.flac",
            "/out/a (1).flac",
        )
        val controller = ConverterController(fileExists = { it in existing })

        val (skipPath, skipped) = controller.applyConflictPolicy("/out/a.flac", ConflictPolicy.SKIP)
        assertEquals("/out/a.flac", skipPath)
        assertTrue(skipped)

        val (overwritePath, overwrittenSkip) = controller.applyConflictPolicy("/out/a.flac", ConflictPolicy.OVERWRITE)
        assertEquals("/out/a.flac", overwritePath)
        assertFalse(overwrittenSkip)

        val (renamedPath, renamedSkip) = controller.applyConflictPolicy("/out/a.flac", ConflictPolicy.RENAME)
        assertEquals("/out/a (2).flac", renamedPath)
        assertFalse(renamedSkip)
    }

    @Test
    fun buildsAlbumImageCueSheetForMultiTrackImageMode() {
        val controller = ConverterController(fileExists = { false })
        val req = ConversionRequest(
            id = "job-cue",
            tracks = listOf(track1, track2),
            encoderProfile = flacProfile,
            outputDirectory = "/out",
            outputPattern = "%album%",
            mode = ConversionMode.MULTI_TRACK_IMAGE_CUE,
        )

        val plan = controller.planConversion(req)
        assertEquals(2, plan.size)
        assertEquals(plan[0].outputPath, plan[1].outputPath)

        val cue = controller.buildAlbumCueSheet(req, plan[0].outputPath)
        assertTrue(cue.contains("FILE \"Best_Album.flac\" WAVE"))
        assertTrue(cue.contains("TRACK 01 AUDIO"))
        assertTrue(cue.contains("INDEX 01 00:00:00"))
        assertTrue(cue.contains("TRACK 02 AUDIO"))
        assertTrue(cue.contains("INDEX 01 02:00:00"))
    }
}

package org.foonix.feature.converter

import org.foonix.core.model.ConversionMode
import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConverterPathPreviewTest {
    private val helper = ConverterPathPreview()

    private val sampleTrack = Track(
        id = 1L,
        path = "/music/Artist/Album/01. Song.flac",
        title = "Echoes: Part 1?",
        artists = listOf("Pink Floyd"),
        albumArtist = "Pink Floyd",
        album = "Meddle",
        trackNumber = "1",
        year = 1971,
        bitDepth = 24,
        sampleRate = 96000,
    )

    @Test
    fun builtInProfilesCoverAllRequiredCodecs() {
        val ids = ConverterDefaults.builtInProfiles.map { it.codec }.toSet()
        assertTrue(ids.contains("flac"))
        assertTrue(ids.contains("pcm_s16le"))
        assertTrue(ids.contains("alac"))
        assertTrue(ids.contains("wavpack"))
        assertTrue(ids.contains("libmp3lame"))
        assertTrue(ids.contains("aac"))
        assertTrue(ids.contains("libvorbis"))
        assertTrue(ids.contains("libopus"))
        assertTrue(ids.contains("copy"))
        assertEquals(9, ConverterDefaults.builtInProfiles.size)
    }

    @Test
    fun resolvesAndSanitizesTitleFormattingPath() {
        val opus = ConverterDefaults.builtInProfiles.first { it.codec == "libopus" }
        val resolved = helper.resolveTrackPath(
            track = sampleTrack,
            outputDirectory = "/storage/emulated/0/Out/",
            pattern = "[%album artist% - ]%album%/[%track%. ]%title%",
            profile = opus,
        )
        assertEquals("/storage/emulated/0/Out/Pink Floyd - Meddle/01. Echoes_ Part 1_.opus", resolved)
    }

    @Test
    fun detectsDuplicateDestinationConflictsInBatch() {
        val flac = ConverterDefaults.builtInProfiles.first { it.codec == "flac" }
        val batch = helper.previewBatch(
            tracks = listOf(sampleTrack, sampleTrack.copy(id = 2L)),
            outputDirectory = "/out",
            pattern = "%title%",
            profile = flac,
        )
        assertEquals(2, batch.size)
        assertFalse(batch[0].hasConflict)
        assertTrue(batch[1].hasConflict)
    }

    @Test
    fun recommendsDitherOnlyWhenLoweringBitDepth() {
        assertTrue(helper.recommendsDither(sourceBitDepth = 24, targetBitDepth = 16))
        assertFalse(helper.recommendsDither(sourceBitDepth = 16, targetBitDepth = 16))
        assertFalse(helper.recommendsDither(sourceBitDepth = 16, targetBitDepth = 24))
        assertFalse(helper.recommendsDither(sourceBitDepth = 24, targetBitDepth = 0))
    }

    @Test
    fun supportsAlbumImageAndPreviewModes() {
        val wav = ConverterDefaults.builtInProfiles.first { it.extension == "wav" }
        val imagePath = helper.resolveTrackPath(
            track = sampleTrack,
            outputDirectory = "/out",
            pattern = "%album artist%/%title%",
            profile = wav,
            mode = ConversionMode.MULTI_TRACK_IMAGE_CUE,
        )
        val previewPath = helper.resolveTrackPath(
            track = sampleTrack,
            outputDirectory = "/out",
            pattern = "%title%",
            profile = wav,
            mode = ConversionMode.GENERATE_PREVIEW,
        )
        assertTrue(imagePath.endsWith("Meddle.wav"))
        assertTrue(previewPath.endsWith("_preview.wav"))
    }

    @Test
    fun formatsEtaCleanly() {
        assertEquals("--:--", helper.formatEta(0f, 1000L))
        assertEquals("0:30", helper.formatEta(0.5f, 30_000L))
    }
}

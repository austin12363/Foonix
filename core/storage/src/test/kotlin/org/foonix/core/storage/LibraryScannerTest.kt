package org.foonix.core.storage

import org.foonix.core.model.LibraryDirectory
import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LibraryScannerTest {

    @Test
    fun scanDirectoryAppliesFallbacksWhenTagReaderReturnsBlankTitle() {
        val dir = Files.createTempDirectory("foonix-scan-test").toFile()
        try {
            val albumDir = File(dir, "MyAlbum").apply { mkdirs() }
            val flac = File(albumDir, "01 - Track One.flac").apply { writeBytes(ByteArray(32)) }

            val scanner = LibraryScanner(
                tagReader = { path ->
                    // Simulates TagLib returning empty title/album/codec for an untagged file
                    Track(path = path, title = "", album = "", codec = "", bitrate = 1234)
                },
            )
            val progressEvents = mutableListOf<Pair<Int, String>>()
            val result = scanner.scanDirectory(
                directory = LibraryDirectory(id = 7L, name = "Test", path = dir.absolutePath),
                onFileScanned = { count, name -> progressEvents.add(count to name) },
            )

            assertEquals(1, result.addedOrUpdated.size)
            val track = result.addedOrUpdated.single()
            assertEquals(flac.absolutePath, track.path)
            assertEquals("01 - Track One", track.title)
            assertEquals("MyAlbum", track.album)
            assertEquals("FLAC", track.codec)
            assertEquals(1234, track.bitrate)
            assertEquals(7L, track.libraryId)
            assertTrue(progressEvents.isNotEmpty())
            assertEquals(1, progressEvents.first().first)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun scanDirectoryExpandsArchiveEntriesAndIgnoresNonAudio() {
        val dir = Files.createTempDirectory("foonix-archive-scan").toFile()
        try {
            val zip = File(dir, "Ost.zip").apply { writeBytes(ByteArray(64)) }
            val scanner = LibraryScanner(
                archiveEntryLister = { path ->
                    assertEquals(zip.absolutePath, path)
                    listOf("OST/01 Intro.spc", "OST/readme.txt", "OST/02 Boss.flac")
                },
            )

            val result = scanner.scanDirectory(
                LibraryDirectory(id = 3L, name = "Archives", path = dir.absolutePath),
            )

            assertEquals(1, result.archivesFound)
            assertEquals(2, result.addedOrUpdated.size)
            val first = result.addedOrUpdated[0]
            assertEquals("${zip.absolutePath}::OST/01 Intro.spc", first.path)
            assertEquals("01 Intro", first.title)
            assertEquals("Ost", first.album)
            assertEquals("SPC", first.codec)
            assertEquals(zip.absolutePath, first.archivePath)
            assertEquals("OST/01 Intro.spc", first.archiveEntry)
            assertTrue(first.isArchiveTrack)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun directoryFilterNormalizesAndPreventsPartialPrefixMatches() {
        val prefix = LibraryScanner.normalizeFilterPrefix("/storage/emulated/0/Music")
        assertTrue(LibraryScanner.matchesDirectoryFilter("/storage/emulated/0/music/Rock/a.flac", prefix))
        assertFalse(LibraryScanner.matchesDirectoryFilter("/storage/emulated/0/Music2/b.flac", prefix))
        assertFalse(LibraryScanner.matchesDirectoryFilter("", prefix))
        assertEquals(null, LibraryScanner.normalizeFilterPrefix("content://com.android.externalstorage.documents/tree/primary%3AMusic"))
        assertTrue(LibraryScanner.matchesDirectoryFilter("/anything/file.mp3", null))
    }

    @Test
    fun scanDirectoryReturnsEmptyWhenDirectoryMissingOrUnreadable() {
        val scanner = LibraryScanner()
        val missing = scanner.scanDirectory(LibraryDirectory(id = 1L, name = "Missing", path = "/nonexistent/foonix/path"))
        assertTrue(missing.addedOrUpdated.isEmpty())
        assertTrue(missing.removedPaths.isEmpty())
    }
}

package org.foonix.core.storage

import kotlinx.coroutines.test.runTest
import org.foonix.core.model.LibraryDirectory
import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoverArtRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun prioritizesStandardCoverNames() {
        val dir = tempFolder.newFolder("album")
        val back = File(dir, "back.jpg").apply { writeBytes(byteArrayOf(1)) }
        val folder = File(dir, "folder.png").apply { writeBytes(byteArrayOf(2)) }
        val notes = File(dir, "notes.txt").apply { writeText("ignore") }
        assertEquals(folder, CoverArtRepository.findBestCoverMatch(listOf(back, folder, notes)))

        val cover = File(dir, "cover.webp").apply { writeBytes(byteArrayOf(3)) }
        assertEquals(cover, CoverArtRepository.findBestCoverMatch(listOf(back, folder, cover)))

        val partial = File(dir, "album_front_scan.jpeg").apply { writeBytes(byteArrayOf(4)) }
        assertEquals(partial, CoverArtRepository.findBestCoverMatch(listOf(back, partial)))

        assertNull(CoverArtRepository.findBestCoverMatch(listOf(notes)))
    }

    @Test
    fun cachesAndExtractsCoverArt() = runTest {
        val dir = tempFolder.newFolder("music")
        val cacheDir = tempFolder.newFolder("cache")
        val audio = File(dir, "01.flac").apply { writeBytes(byteArrayOf(10, 20)) }
        File(dir, "folder.jpg").writeBytes(byteArrayOf(5, 6, 7))

        val repo = CoverArtRepository(diskCacheDir = cacheDir)
        val track = Track(path = audio.absolutePath, albumArtist = "A", album = "B")
        val found = repo.getCoverArt(track)
        assertNotNull(found)
        assertEquals(3, found?.size)

        // Library scanner incremental check
        val scanner = LibraryScanner(tagReader = { p -> Track(path = p, title = "Tagged") })
        val firstScan = scanner.scanDirectory(LibraryDirectory(id = 1L, name = "M", path = dir.absolutePath))
        assertEquals(1, firstScan.addedOrUpdated.size)
        assertEquals("Tagged", firstScan.addedOrUpdated.first().title)

        val secondScan = scanner.scanDirectory(
            LibraryDirectory(id = 1L, name = "M", path = dir.absolutePath),
            existingByKey = firstScan.addedOrUpdated.associateBy { it.uniqueKey },
        )
        assertEquals(0, secondScan.addedOrUpdated.size)
    }
}

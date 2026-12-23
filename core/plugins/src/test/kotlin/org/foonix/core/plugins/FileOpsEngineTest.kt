package org.foonix.core.plugins

import org.foonix.core.model.FileOpMode
import org.foonix.core.model.FileOpPreset
import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class FileOpsEngineTest {
    @Test
    fun dryRunPlansRenameMoveCopyAndDetectsConflicts() {
        val engine = FileOpsEngine(fileExists = { false })
        val tracks = listOf(
            Track(path = "/music/in/a.flac", title = "Song: A", albumArtist = "Artist", album = "Album", trackNumber = "1"),
            Track(path = "/music/in/b.flac", title = "Song: A", albumArtist = "Artist", album = "Album", trackNumber = "1"),
        )
        val preset = FileOpPreset(
            id = "p1",
            name = "Organize",
            mode = FileOpMode.MOVE,
            destinationDir = "/music/out",
            filenamePattern = "%album artist%/%album%/%track% - %title%",
        )

        val plan = engine.plan(preset, tracks)
        assertEquals(2, plan.size)
        assertEquals("/music/out/Artist/Album/01 - Song_ A.flac", plan[0].targetPath)
        assertFalse(plan[0].conflict)
        assertTrue(plan[1].conflict)
    }

    @Test
    fun executesMoveAndCleansUpEmptyFolders() {
        val tempRoot = Files.createTempDirectory("foonix-fileops-test").toFile()
        try {
            val srcDir = tempRoot.resolve("old/nested").apply { mkdirs() }
            val srcFile = srcDir.resolve("track.flac").apply { writeText("audio") }
            val dstRoot = tempRoot.resolve("new")

            val engine = FileOpsEngine()
            val track = Track(path = srcFile.absolutePath, title = "Renamed", trackNumber = "2")
            val preset = FileOpPreset(
                id = "move1",
                name = "Move",
                mode = FileOpMode.MOVE,
                destinationDir = dstRoot.absolutePath,
                filenamePattern = "%track% - %title%",
            )

            val plan = engine.plan(preset, listOf(track))
            val result = engine.execute(plan, removeEmptyFolders = true)

            assertEquals(1, result.succeeded)
            assertEquals(0, result.failed)
            assertFalse(srcFile.exists())
            assertTrue(dstRoot.resolve("02 - Renamed.flac").exists())
            assertFalse(srcDir.exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}

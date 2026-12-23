package org.foonix.core.database

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.foonix.core.model.AutoPlaylist
import org.foonix.core.model.EncoderProfile
import org.foonix.core.model.Track
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FoonixDatabaseTest {
    private lateinit var db: FoonixDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = FoonixDatabase.createInMemory(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun seedsDefaultEncoderProfiles() = runTest {
        val repo = EncoderProfileRepository(db)
        val profiles = repo.getAllProfiles()
        assertEquals(8, profiles.size)
        val codecs = profiles.map { it.codec }.toSet()
        assertTrue(codecs.containsAll(setOf("flac", "pcm_s16le", "alac", "wavpack", "libmp3lame", "aac", "libvorbis", "libopus")))

        // Custom profile can be saved and deleted, built-in cannot
        repo.saveProfile(
            EncoderProfile(
                id = "custom_opus",
                name = "Opus 96",
                codec = "libopus",
                container = "opus",
                extension = "opus",
                isLossless = false,
                bitrateKbps = 96,
                isBuiltIn = false,
            ),
        )
        assertEquals(9, repo.getAllProfiles().size)
        repo.deleteCustomProfile("builtin_flac")
        assertEquals(9, repo.getAllProfiles().size)
        repo.deleteCustomProfile("custom_opus")
        assertEquals(8, repo.getAllProfiles().size)
    }

    @Test
    fun tracksFtsPlaylistsAndStats() = runTest {
        val trackRepo = TrackRepository(db)
        val playlistRepo = PlaylistRepository(db)

        val ids = trackRepo.upsertTracks(
            listOf(
                Track(
                    path = "/music/neon.flac",
                    title = "Neon Skyline",
                    artists = listOf("Midnight Runner"),
                    album = "City Lights",
                    genres = listOf("Synthwave"),
                    durationMs = 210_000L,
                ),
                Track(
                    path = "/music/rain.flac",
                    title = "Morning Rain",
                    artists = listOf("Acoustic Soul"),
                    album = "Calm Days",
                    genres = listOf("Folk"),
                    durationMs = 180_000L,
                ),
            ),
        )
        assertEquals(2, ids.size)

        val searchResults = trackRepo.search("Neon")
        assertEquals(1, searchResults.size)
        assertEquals("Neon Skyline", searchResults.first().title)

        val pid = playlistRepo.createPlaylist("Favorites")
        playlistRepo.replaceItems(pid, listOf(ids[1], ids[0]))
        val playlistTracks = playlistRepo.observeTracks(pid).first()
        assertEquals(listOf("Morning Rain", "Neon Skyline"), playlistTracks.map { it.title })

        val autoId = playlistRepo.createPlaylist("Synthwave Mix", isAuto = true)
        playlistRepo.saveAutoPlaylist(AutoPlaylist(playlistId = autoId, name = "Synthwave Mix", query = "genre HAS synthwave"))
        assertNotNull(db.autoPlaylistDao().getById(autoId))

        trackRepo.recordPlay(searchResults.first(), nowMs = 1_000_000L)
        val stats = db.playbackStatsDao().getByKey("/music/neon.flac")
        assertNotNull(stats)
        assertEquals(1, stats?.playCount)
    }

    @Test
    fun preferencesAndPresetsPersist() = runTest {
        val prefs = PreferenceRepository(db)
        prefs.set("theme_mode", "AMOLED")
        assertEquals("AMOLED", prefs.get("theme_mode"))
        assertEquals("fallback", prefs.get("missing_key", "fallback"))
    }
}

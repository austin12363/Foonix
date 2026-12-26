package org.foonix.core.engine

import org.foonix.core.model.AudioAnalysisFrame
import org.foonix.core.model.OutputConfig
import org.foonix.core.model.PlaybackMode
import org.foonix.core.model.PlaybackStatus
import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

private class FakeNativeEngine : NativeEngineAdapter {
    var initialized = false
    var destroyed = false
    var openedTrack: Track? = null
    var preloadedTrack: Track? = null
    var playing = false
    var posMs = 0L
    var durMs = 0L
    var vol = 1f
    var lastGainDb = 0f
    var lastDspJson = ""
    var lastEqJson = ""
    var failNextOpen = false
    var simulatedNativeState = PlaybackStatus.PLAYING

    override fun initEngine(): Boolean { initialized = true; return true }
    override fun destroyEngine() { destroyed = true }
    override fun openTrack(track: Track): Boolean {
        if (failNextOpen) return false
        openedTrack = track
        durMs = track.durationMs
        posMs = 0L
        simulatedNativeState = PlaybackStatus.PLAYING
        return true
    }
    override fun preloadNextTrack(track: Track): Boolean {
        preloadedTrack = track
        return true
    }
    override fun play() { playing = true; simulatedNativeState = PlaybackStatus.PLAYING }
    override fun pause() { playing = false; simulatedNativeState = PlaybackStatus.PAUSED }
    override fun stop() { playing = false; posMs = 0L; simulatedNativeState = PlaybackStatus.STOPPED }
    override fun seekMs(positionMs: Long): Boolean { this.posMs = positionMs; return true }
    override fun setVolume(volume: Float) { this.vol = volume }
    override fun setOutputConfig(config: OutputConfig) {}
    override fun setFadingConfig(fadeOnPauseMs: Int, fadeOnSeekMs: Int, crossfadeMs: Int) {}
    override fun setReplayGain(gainDb: Float, peak: Float, preventClipping: Boolean) { lastGainDb = gainDb }
    override fun getPositionMs(): Long = posMs
    override fun getDurationMs(): Long = durMs
    override fun getPlaybackState(): PlaybackStatus = simulatedNativeState
    override fun getAudioAnalysis(): AudioAnalysisFrame = AudioAnalysisFrame(timestampMs = 1L)
    override fun setDspChainJson(json: String): Boolean { lastDspJson = json; return true }
    override fun setEqualiserJson(json: String): Boolean { lastEqJson = json; return true }
    override fun pullAudioTrackPcm(outPcm: FloatArray, frames: Int): Int = 0
}

class PlaybackControllerTest {
    private val sampleTracks = listOf(
        Track(id = 1, path = "/music/a1.flac", title = "A1", artists = listOf("ArtistA"), album = "AlbumA", trackNumber = "1", durationMs = 180_000),
        Track(id = 2, path = "/music/a2.flac", title = "A2", artists = listOf("ArtistA"), album = "AlbumA", trackNumber = "2", durationMs = 200_000),
        Track(id = 3, path = "/music/b1.flac", title = "B1", artists = listOf("ArtistB"), album = "AlbumB", trackNumber = "1", durationMs = 210_000),
        Track(id = 4, path = "/music/b2.flac", title = "B2", artists = listOf("ArtistB"), album = "AlbumB", trackNumber = "2", durationMs = 220_000),
    )

    @Test
    fun nativeBridgeSafeFallbackWhenUnloaded() {
        assertFalse(FoonixNativeBridge.isNativeLoaded)
        assertFalse(FoonixNativeBridge.initEngine())
        assertEquals(PlaybackStatus.STOPPED, FoonixNativeBridge.getPlaybackState())
        assertEquals(0L, FoonixNativeBridge.getPositionMs())
        assertEquals("[]", FoonixNativeBridge.listDecoders())
        assertNotNull(FoonixNativeBridge.getAudioAnalysis())
    }

    @Test
    fun defaultPlaybackProgressionAndStopAtEnd() {
        val fake = FakeNativeEngine()
        val controller = PlaybackController(engine = fake, startPolling = false)
        assertTrue(fake.initialized)

        controller.loadPlaylist(1L, sampleTracks, startIndex = 0)
        assertEquals(PlaybackStatus.PLAYING, controller.state.value.status)
        assertEquals("A1", controller.state.value.currentTrack?.title)
        assertEquals("A2", fake.preloadedTrack?.title)

        assertTrue(controller.onTrackCompleted())
        assertEquals("A2", controller.state.value.currentTrack?.title)

        controller.playTrackAt(3)
        assertEquals("B2", controller.state.value.currentTrack?.title)
        assertFalse(controller.onTrackCompleted())
        assertEquals(PlaybackStatus.STOPPED, controller.state.value.status)
    }

    @Test
    fun repeatTrackPlaylistAndAlbumModes() {
        val fake = FakeNativeEngine()
        val controller = PlaybackController(engine = fake, startPolling = false)
        controller.loadPlaylist(1L, sampleTracks, startIndex = 1)

        // Repeat track
        controller.setPlaybackMode(PlaybackMode.REPEAT_TRACK)
        assertTrue(controller.onTrackCompleted())
        assertEquals("A2", controller.state.value.currentTrack?.title)

        // Repeat album wraps inside AlbumA (0 <-> 1)
        controller.setPlaybackMode(PlaybackMode.REPEAT_ALBUM)
        assertTrue(controller.onTrackCompleted())
        assertEquals("A1", controller.state.value.currentTrack?.title)

        // Repeat playlist wraps from last track to first
        controller.setPlaybackMode(PlaybackMode.REPEAT_PLAYLIST)
        controller.playTrackAt(3)
        assertTrue(controller.onTrackCompleted())
        assertEquals("A1", controller.state.value.currentTrack?.title)
    }

    @Test
    fun shuffleAndRandomModes() {
        val fake = FakeNativeEngine()
        val controller = PlaybackController(engine = fake, random = Random(42), startPolling = false)
        controller.loadPlaylist(1L, sampleTracks, startIndex = 0)
        controller.setPlaybackMode(PlaybackMode.SHUFFLE_TRACKS)

        val visited = mutableSetOf(controller.state.value.currentTrack?.title)
        repeat(3) {
            assertTrue(controller.onTrackCompleted())
            visited.add(controller.state.value.currentTrack?.title)
        }
        assertEquals(4, visited.size)

        controller.setPlaybackMode(PlaybackMode.RANDOM)
        val before = controller.state.value.currentTrack?.title
        assertTrue(controller.onTrackCompleted())
        assertTrue(controller.state.value.currentTrack?.title != before)
    }

    @Test
    fun queuePriorityAndStopAfterCurrent() {
        val fake = FakeNativeEngine()
        val controller = PlaybackController(engine = fake, startPolling = false)
        controller.loadPlaylist(1L, sampleTracks, startIndex = 0)

        val q1 = controller.enqueue(sampleTracks[3])
        val q2 = controller.enqueueNext(sampleTracks[2])
        assertEquals(listOf("B1", "B2"), controller.queue.value.map { it.track.title })
        assertEquals("B1", fake.preloadedTrack?.title)

        controller.moveQueueItem(1, 0)
        assertEquals(listOf("B2", "B1"), controller.queue.value.map { it.track.title })

        controller.removeFromQueue(q2.queueId)
        assertEquals(listOf(q1.queueId), controller.queue.value.map { it.queueId })

        assertTrue(controller.next())
        assertEquals("B2", controller.state.value.currentTrack?.title)
        assertTrue(controller.queue.value.isEmpty())

        // Stop after current
        controller.setStopAfterCurrent(true)
        assertFalse(controller.onTrackCompleted())
        assertEquals(PlaybackStatus.STOPPED, controller.state.value.status)
        assertFalse(controller.state.value.stopAfterCurrent)
    }

    @Test
    fun pauseSeekMuteAndPreviousBehavior() {
        val fake = FakeNativeEngine()
        val controller = PlaybackController(engine = fake, startPolling = false)
        controller.loadPlaylist(1L, sampleTracks, startIndex = 0)

        controller.pause()
        assertEquals(PlaybackStatus.PAUSED, controller.state.value.status)
        assertFalse(fake.playing)

        controller.togglePlayPause()
        assertEquals(PlaybackStatus.PLAYING, controller.state.value.status)

        controller.seekTo(10_000L)
        assertEquals(10_000L, controller.state.value.positionMs)
        assertTrue(controller.previous())
        assertEquals(0L, controller.state.value.positionMs)

        controller.setVolume(0.6f)
        controller.toggleMute()
        assertEquals(0f, fake.vol, 0.001f)
        controller.toggleMute()
        assertEquals(0.6f, fake.vol, 0.001f)
    }

    @Test
    fun openFailureSetsErrorAndDoesNotPlay() {
        val fake = FakeNativeEngine().apply { failNextOpen = true }
        val controller = PlaybackController(engine = fake, startPolling = false)
        controller.loadPlaylist(1L, sampleTracks, startIndex = 0)
        assertEquals(PlaybackStatus.ERROR, controller.state.value.status)
        assertNotNull(controller.state.value.errorMessage)
        assertFalse(fake.playing)
    }

    @Test
    fun nativeEofAdvancesToNextTrackAndUpdateCurrentTrackReflected() {
        val fake = FakeNativeEngine()
        val controller = PlaybackController(engine = fake, startPolling = false)
        controller.loadPlaylist(1L, sampleTracks, startIndex = 0)
        assertEquals("A1", controller.state.value.currentTrack?.title)

        controller.updateCurrentTrack(sampleTracks[0].copy(rating = 5f))
        assertEquals(5f, controller.state.value.currentTrack?.rating)

        // Simulate native engine reporting playing then EOF (STOPPED)
        val sawPlaying = controller.pollAnalysisOnceForTest(false)
        assertTrue(sawPlaying)
        fake.simulatedNativeState = PlaybackStatus.STOPPED
        val stillActive = controller.pollAnalysisOnceForTest(sawPlaying)
        assertFalse(stillActive)
        assertEquals("A2", controller.state.value.currentTrack?.title)
    }
}

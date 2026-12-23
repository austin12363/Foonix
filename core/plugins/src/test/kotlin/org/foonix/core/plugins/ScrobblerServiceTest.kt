package org.foonix.core.plugins

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.foonix.core.database.FoonixDatabase
import org.foonix.core.model.ScrobbleServiceType
import org.foonix.core.model.Track
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScrobblerServiceTest {
    private lateinit var db: FoonixDatabase

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = FoonixDatabase.createInMemory(ctx)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun computesLastFmMd5SignatureIgnoringFormat() {
        val params = mapOf(
            "method" to "track.scrobble",
            "artist" to "Cher",
            "track" to "Believe",
            "api_key" to "abc",
            "format" to "json",
            "callback" to "cb",
        )
        val sig1 = ScrobblerService.computeLastFmSignature(params, "secret123")
        val sig2 = ScrobblerService.computeLastFmSignature(params - "format" - "callback", "secret123")
        assertEquals(sig2, sig1)
        assertEquals(32, sig1.length)
        assertEquals("38282f2ef0be023b73fa608a1c886b19", ScrobblerService.computeLastFmSignature(mapOf("a" to "1", "b" to "2"), "xyz"))
    }

    @Test
    fun enforcesScrobbleThreshold() {
        val service = ScrobblerService()
        assertFalse(service.shouldScrobble(durationMs = 20_000L, playedMs = 20_000L))
        assertFalse(service.shouldScrobble(durationMs = 180_000L, playedMs = 60_000L))
        assertTrue(service.shouldScrobble(durationMs = 180_000L, playedMs = 90_000L))
        assertTrue(service.shouldScrobble(durationMs = 900_000L, playedMs = 240_000L))
    }

    @Test
    fun queuesFailedScrobbleAndFlushesWhenOnline() = runTest {
        var shouldFail = true
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val code = if (shouldFail) 503 else 200
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (shouldFail) "Offline" else "OK")
                    .body("{}".toResponseBody())
                    .build()
            }
            .build()

        val service = ScrobblerService(queueDao = db.scrobbleQueueDao(), httpClient = fakeClient)
        val track = Track(path = "/a.flac", title = "Song", artists = listOf("Artist"), durationMs = 200_000L)
        val cfg = ScrobblerAccountConfig(
            service = ScrobbleServiceType.LISTENBRAINZ,
            enabled = true,
            sessionKeyOrToken = "tok-123",
        )

        val failedRes = service.enqueueOrSend(service.createEntry(ScrobbleServiceType.LISTENBRAINZ, track, 1_700_000_000L), cfg)
        assertTrue(failedRes.isFailure)
        assertEquals(1, db.scrobbleQueueDao().getPending().size)

        shouldFail = false
        val flushed = service.flushQueue(mapOf(ScrobbleServiceType.LISTENBRAINZ to cfg))
        assertEquals(1, flushed)
        assertTrue(db.scrobbleQueueDao().getPending().isEmpty())
    }
}

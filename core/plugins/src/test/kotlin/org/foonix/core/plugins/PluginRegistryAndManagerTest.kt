package org.foonix.core.plugins

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.foonix.core.database.FoonixDatabase
import org.foonix.core.model.PluginCategory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PluginRegistryAndManagerTest {
    private lateinit var db: FoonixDatabase

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = FoonixDatabase.createInMemory(ctx)
        PluginRegistry.clearExternal()
    }

    @After
    fun tearDown() {
        PluginRegistry.clearExternal()
        db.close()
    }

    @Test
    fun all41UpstreamFooyinPluginsAreRegistered() {
        val expectedUpstreamIds = setOf(
            // Outputs (6)
            "alsa", "pipewire", "pulseaudio", "jack", "wasapi", "sdl",
            // Decoders (10)
            "flac", "opus", "vorbis", "mpg123", "sndfile", "openmpt", "gme", "rawaudio", "libarchive", "cdda",
            // DSP & Loudness (4)
            "equaliser", "soundtouch", "soxresampler", "rgscanner",
            // Visualisers (6)
            "oscilloscope", "spectrogram", "spectrum", "vumeter", "wavebar", "projectm",
            // Tagging & FileOps (3)
            "tageditor", "quicktagger", "fileops",
            // Online & Lyrics (3)
            "lyrics", "radiobrowser", "scrobbler",
            // OS & Integrations (9)
            "mpris", "mediacontrol", "thumbnailtoolbar", "notify", "globalhotkeys",
            "sleepinhibitor", "nowplaying", "runservices", "discord",
        )

        val actualIds = PluginRegistry.builtInPlugins.map { it.upstreamId }.toSet()
        assertEquals(41, expectedUpstreamIds.size)
        assertEquals(41, PluginRegistry.builtInPlugins.size)
        assertEquals(expectedUpstreamIds, actualIds)

        assertEquals("aaudio_low_latency", PluginRegistry.findByUpstreamId("alsa")?.id)
        assertEquals("aaudio_balanced", PluginRegistry.findByUpstreamId("pipewire")?.id)
        assertEquals("opensl_es", PluginRegistry.findByUpstreamId("pulseaudio")?.id)
        assertEquals("usb_dac_direct", PluginRegistry.findByUpstreamId("jack")?.id)
        assertEquals("audiotrack_pcm", PluginRegistry.findByUpstreamId("wasapi")?.id)
        assertEquals("aaudio_power_save", PluginRegistry.findByUpstreamId("sdl")?.id)
        assertEquals(6, PluginRegistry.byCategory(PluginCategory.OUTPUT).size)
        assertEquals(10, PluginRegistry.byCategory(PluginCategory.INPUT).size)
        assertEquals(6, PluginRegistry.byCategory(PluginCategory.VISUALISER).size)
    }

    @Test
    fun pluginManagerPersistsEnabledPriorityAndSettings() = runTest {
        val manager = PluginManager(pluginStateDao = db.pluginStateDao())
        manager.setEnabled("scrobbler", false)
        manager.setPriority("equaliser", 5)
        manager.setSetting("equaliser", "band_count", "31")

        // Reload in a fresh manager instance backed by the same Room DB
        val reloaded = PluginManager(pluginStateDao = db.pluginStateDao())
        reloaded.loadPersistedStates()

        assertFalse(reloaded.isEnabled("scrobbler"))
        assertEquals(5, reloaded.getPriority("equaliser"))
        assertEquals("31", reloaded.getSetting("equaliser", "band_count"))
        assertTrue(reloaded.isEnabled("flac"))
    }

    @Test
    fun externalPluginHostLoadsSandboxedManifest() {
        val host = ExternalPluginHost()
        val manifest = """
            {
              "id": "custom_lyrics_demo",
              "name": "Custom Lyrics Source",
              "version": "1.2.0",
              "category": "LYRICS",
              "actionType": "lyrics_http"
            }
        """.trimIndent()
        val res = host.loadSandboxedManifest(manifest)
        assertTrue(res.isSuccess)
        assertNotNull(PluginRegistry.findById("ext_custom_lyrics_demo"))

        val rejected = host.loadSandboxedManifest(
            """{"id":"bad_out","name":"Bad","category":"OUTPUT"}""",
        )
        assertTrue(rejected.isFailure)
    }
}

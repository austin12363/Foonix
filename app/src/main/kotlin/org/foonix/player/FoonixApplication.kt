package org.foonix.player

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.launch
import org.foonix.core.engine.FoonixNativeBridge

class FoonixApplication : Application() {
    lateinit var container: FoonixAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        // Trigger safe native bridge load (never crashes if native libs aren't packaged)
        @Suppress("UNUSED_EXPRESSION")
        FoonixNativeBridge.isNativeLoaded

        createNotificationChannels()
        container = FoonixAppContainer(this)

        // Restore saved per-app locale tag ("" = system default)
        container.appScope.launch {
            val savedLocale = runCatching {
                container.preferenceRepository.get(PREF_APP_LOCALE, "")
            }.getOrDefault("")
            if (savedLocale.isNotBlank()) {
                val locales = LocaleListCompat.forLanguageTags(savedLocale)
                android.os.Handler(mainLooper).post {
                    AppCompatDelegate.setApplicationLocales(locales)
                }
            }
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        if (::container.isInitialized) {
            container.release()
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java) ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_PLAYBACK,
                getString(R.string.nav_now_playing),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.plugin_tool_nowplaying_desc)
                setShowBadge(false)
            },
            NotificationChannel(
                CHANNEL_CONVERTER,
                getString(R.string.converter_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.converter_channel_desc)
                setShowBadge(false)
            },
            NotificationChannel(
                CHANNEL_SCANNER,
                getString(R.string.action_scan_library),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.state_scanning)
                setShowBadge(false)
            },
            NotificationChannel(
                CHANNEL_NOW_PLAYING,
                getString(R.string.plugin_tool_nowplaying_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = getString(R.string.plugin_tool_nowplaying_desc)
                setShowBadge(false)
            },
        )
        nm.createNotificationChannels(channels)
    }

    companion object {
        const val CHANNEL_PLAYBACK = "playback"
        const val CHANNEL_CONVERTER = "converter"
        const val CHANNEL_SCANNER = "scanner"
        const val CHANNEL_NOW_PLAYING = "nowplaying"
        const val PREF_APP_LOCALE = "app_locale_tag"

        @Volatile
        lateinit var instance: FoonixApplication
            private set
    }
}

package org.foonix.player

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.foonix.core.model.PlaybackState
import org.foonix.core.model.PlaybackStatus
import org.foonix.core.scripting.TitleFormatter

/**
 * Homescreen AppWidget displaying album artwork, scripted title/artist,
 * and play/pause/previous/next transport buttons backed by [PlaybackController].
 */
class FoonixAppWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val app = context.applicationContext as? FoonixApplication ?: return
        val state = app.container.playbackController.state.value
        val formatter = app.container.titleFormatter
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildRemoteViews(context, state, formatter))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val app = context.applicationContext as? FoonixApplication ?: return
        val controller = app.container.playbackController
        when (intent.action) {
            ACTION_PLAY_PAUSE -> controller.togglePlayPause()
            ACTION_PREV -> controller.previous()
            ACTION_NEXT -> controller.next()
            else -> return
        }
        updateAll(context, controller.state.value, app.container.titleFormatter)
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "org.foonix.player.WIDGET_PLAY_PAUSE"
        const val ACTION_PREV = "org.foonix.player.WIDGET_PREV"
        const val ACTION_NEXT = "org.foonix.player.WIDGET_NEXT"

        fun updateAll(context: Context, state: PlaybackState, formatter: TitleFormatter) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, FoonixAppWidget::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val views = buildRemoteViews(context, state, formatter)
            ids.forEach { manager.updateAppWidget(it, views) }

            val track = state.currentTrack ?: return
            val app = context.applicationContext as? FoonixApplication ?: return
            CoroutineScope(Dispatchers.IO).launch {
                val bytes = runCatching { app.container.coverArtRepository.getCoverArt(track) }.getOrNull()
                if (bytes != null && bytes.isNotEmpty()) {
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        val updated = buildRemoteViews(context, state, formatter).apply {
                            setImageViewBitmap(R.id.widget_artwork, bmp)
                        }
                        ids.forEach { manager.updateAppWidget(it, updated) }
                    }
                }
            }
        }

        private fun buildRemoteViews(
            context: Context,
            state: PlaybackState,
            formatter: TitleFormatter,
        ): RemoteViews {
            val track = state.currentTrack
            val title = track?.let {
                formatter.format("%title%", it).ifBlank { it.fileName }
            } ?: context.getString(R.string.app_name)
            val subtitle = track?.let {
                formatter.format("[%artist%][ • %album%]", it)
            }.orEmpty().ifBlank { context.getString(R.string.foonix_tagline) }

            val isPlaying = state.status == PlaybackStatus.PLAYING

            val openAppIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            return RemoteViews(context.packageName, R.layout.widget_foonix).apply {
                setTextViewText(R.id.widget_title, title)
                setTextViewText(R.id.widget_subtitle, subtitle)
                setImageViewResource(
                    R.id.widget_play_pause,
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                )
                setOnClickPendingIntent(R.id.widget_root, openAppIntent)
                setOnClickPendingIntent(R.id.widget_prev, broadcastIntent(context, ACTION_PREV, 11))
                setOnClickPendingIntent(R.id.widget_play_pause, broadcastIntent(context, ACTION_PLAY_PAUSE, 12))
                setOnClickPendingIntent(R.id.widget_next, broadcastIntent(context, ACTION_NEXT, 13))
            }
        }

        private fun broadcastIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, FoonixAppWidget::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

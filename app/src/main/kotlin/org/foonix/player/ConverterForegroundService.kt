package org.foonix.player

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.foonix.core.model.ConversionStatus
import java.io.File

/**
 * Foreground `dataSync` service displaying live transcoding progress, track count,
 * percentage bar, and a Cancel action wired directly to [ConverterController].
 */
class ConverterForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null

    private val container: FoonixAppContainer
        get() = (application as FoonixApplication).container

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            container.converterController.cancel()
            stopSelf()
            return START_NOT_STICKY
        }

        val initial = buildNotification(
            title = getString(R.string.converter_title),
            text = getString(R.string.state_loading),
            progressPercent = 0,
            indeterminate = true,
            ongoing = true,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initial)
        }

        startMonitoring()
        return START_NOT_STICKY
    }

    private fun startMonitoring() {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val nm = getSystemService(NotificationManager::class.java)
            container.converterController.activeJob.collect { job ->
                if (job == null) return@collect
                val total = job.request.tracks.size.coerceAtLeast(1)
                val completed = job.completedCount.coerceIn(0, total)
                val pct = (job.overallProgress * 100f).toInt().coerceIn(0, 100)
                val fileName = job.currentFile.takeIf { it.isNotBlank() }?.let { File(it).name } ?: ""

                when (job.status) {
                    ConversionStatus.COMPLETED -> {
                        val done = buildNotification(
                            title = getString(R.string.converter_title),
                            text = getString(R.string.converter_notif_complete, completed, job.failedCount),
                            progressPercent = 100,
                            indeterminate = false,
                            ongoing = false,
                        )
                        nm?.notify(NOTIFICATION_ID, done)
                        stopForeground(STOP_FOREGROUND_DETACH)
                        stopSelf()
                    }
                    ConversionStatus.CANCELLED -> {
                        val cancelled = buildNotification(
                            title = getString(R.string.converter_title),
                            text = getString(R.string.converter_notif_cancelled),
                            progressPercent = pct,
                            indeterminate = false,
                            ongoing = false,
                        )
                        nm?.notify(NOTIFICATION_ID, cancelled)
                        stopForeground(STOP_FOREGROUND_DETACH)
                        stopSelf()
                    }
                    ConversionStatus.FAILED -> {
                        val err = job.errorMessages.firstOrNull().orEmpty().ifBlank { "Conversion failed" }
                        val failed = buildNotification(
                            title = getString(R.string.converter_title),
                            text = err,
                            progressPercent = pct,
                            indeterminate = false,
                            ongoing = false,
                        )
                        nm?.notify(NOTIFICATION_ID, failed)
                        stopForeground(STOP_FOREGROUND_DETACH)
                        stopSelf()
                    }
                    else -> {
                        val notif = buildNotification(
                            title = getString(R.string.converter_notif_title, completed, total),
                            text = getString(R.string.converter_notif_text, fileName.ifBlank { job.request.encoderProfile.name }, pct),
                            progressPercent = pct,
                            indeterminate = pct == 0 && completed == 0,
                            ongoing = true,
                        )
                        nm?.notify(NOTIFICATION_ID, notif)
                    }
                }
            }
        }
    }

    private fun buildNotification(
        title: String,
        text: String,
        progressPercent: Int,
        indeterminate: Boolean,
        ongoing: Boolean,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ConverterForegroundService::class.java).apply { action = ACTION_CANCEL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, FoonixApplication.CHANNEL_CONVERTER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .apply {
                if (ongoing) {
                    setProgress(100, progressPercent, indeterminate)
                    addAction(0, getString(R.string.converter_cancel), cancelIntent)
                }
            }
            .build()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 2001
        const val ACTION_START = "org.foonix.player.CONVERTER_START"
        const val ACTION_CANCEL = "org.foonix.player.CONVERTER_CANCEL"

        fun start(context: Context) {
            val intent = Intent(context, ConverterForegroundService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}

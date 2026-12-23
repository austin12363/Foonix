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
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground `dataSync` service running recursive library scanning with live progress notifications.
 */
class LibraryScanService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastNotifyMs: Long = 0L

    private val container: FoonixAppContainer
        get() = (application as FoonixApplication).container

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initial = buildNotification(
            text = getString(R.string.state_scanning),
            ongoing = true,
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIFICATION_ID, initial)
            }
        }.onFailure { err ->
            Log.w(TAG, "startForeground failed; continuing scan without foreground notification", err)
        }

        val nm = getSystemService(NotificationManager::class.java)
        serviceScope.launch {
            val result = container.scanAllLibraryDirectories { progress ->
                if (progress.isScanning) {
                    val now = System.currentTimeMillis()
                    if (now - lastNotifyMs >= 300L) {
                        lastNotifyMs = now
                        runCatching {
                            nm?.notify(
                                NOTIFICATION_ID,
                                buildNotification(
                                    text = getString(
                                        R.string.state_scan_progress,
                                        progress.scannedCount,
                                        progress.currentPath.ifBlank { "…" },
                                    ),
                                    ongoing = true,
                                ),
                            )
                        }
                    }
                }
            }
            val summary = result.lastError
                ?: "Found ${result.totalLibraryTracks} tracks (${result.scannedCount} updated)"
            runCatching {
                nm?.notify(NOTIFICATION_ID, buildNotification(text = summary, ongoing = false))
            }
            runCatching { stopForeground(STOP_FOREGROUND_DETACH) }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(text: String, ongoing: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, FoonixApplication.CHANNEL_SCANNER)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.action_scan_library))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .apply {
                if (ongoing) setProgress(0, 0, true)
            }
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LibraryScanService"
        private const val NOTIFICATION_ID = 2002

        fun start(context: Context) {
            val intent = Intent(context, LibraryScanService::class.java)
            val started = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.isSuccess
            if (!started) {
                Log.w(TAG, "Foreground service start blocked; falling back to in-process scan")
                val app = context.applicationContext as? FoonixApplication ?: return
                app.container.appScope.launch {
                    app.container.scanAllLibraryDirectories()
                }
            }
        }
    }
}

package com.sayho.sayload.download

import com.sayho.sayload.i18n.Tr
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.sayho.sayload.R
import com.sayho.sayload.data.FileNamer
import com.sayho.sayload.data.db.DownloadEntity
import com.sayho.sayload.data.db.DownloadStatus
import com.sayho.sayload.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class DownloadService : LifecycleService() {

    @Inject
    lateinit var queue: DownloadQueue

    override fun onCreate() {
        super.onCreate()
        createChannel()
        queue.start()
        queue.resumeStalled()
        startForegroundCompat(buildNotification(emptyList()))

        lifecycleScope.launch {
            queue.activeTasks.collectLatest { tasks ->
                val running = tasks.filter {
                    it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.WAITING_NETWORK
                }
                if (running.isEmpty()) {
                    // small grace period: a task may be about to be added
                    delay(4000)
                    val stillEmpty = queue.activeTasks.value.none {
                        it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED ||
                            it.status == DownloadStatus.WAITING_NETWORK
                    }
                    if (stillEmpty) {
                        releaseWake()
                        stopSelf()
                    }
                } else {
                    acquireWake()
                    val manager = getSystemService(NotificationManager::class.java)
                    manager.notify(NOTIFICATION_ID, buildNotification(tasks))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        // restarted by the system after a kill: put half-finished work back in the queue
        if (intent == null) queue.resumeStalled()
        when (intent?.action) {
            ACTION_PAUSE -> queue.pauseAll()
            ACTION_RESUME -> queue.resumeAll()
            ACTION_CANCEL -> {
                queue.cancelAll()
                stopSelf()
            }
        }
        return START_STICKY
    }

    private var wakeLock: PowerManager.WakeLock? = null

    private fun acquireWake() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(PowerManager::class.java)
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SayLoad:download").apply {
                    setReferenceCounted(false)
                }
            }
            wakeLock?.acquire(15 * 60 * 1000L)
        }
    }

    private fun releaseWake() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
    }

    /**
     * Android 15 and 16 cap dataSync foreground services at about six hours a day.
     * Pause cleanly and say so instead of letting the system kill the queue.
     */
    override fun onTimeout(startId: Int) {
        handleTimeout()
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(startId: Int, fgsType: Int) {
        handleTimeout()
    }

    private fun handleTimeout() {
        queue.pauseAll()
        releaseWake()
        runCatching {
            val manager = getSystemService(NotificationManager::class.java)
            val note = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle(Tr.t("تم إيقاف التحميل مؤقتاً"))
                .setContentText(Tr.t("سيستأنف من حيث توقف عند فتح التطبيق"))
                .setAutoCancel(true)
                .build()
            manager.notify(NOTIFICATION_ID + 1, note)
        }
        stopSelf()
    }

    override fun onDestroy() {
        releaseWake()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun buildNotification(tasks: List<DownloadEntity>): Notification {
        val running = tasks.filter { it.status == DownloadStatus.RUNNING }
        val overall = if (tasks.isEmpty()) 0 else (tasks.sumOf { it.progress.toDouble() } / tasks.size * 100).toInt()
        val speed = running.sumOf { it.speedBps }
        val title = when {
            running.isEmpty() && tasks.any { it.status == DownloadStatus.WAITING_NETWORK } -> Tr.t("بانتظار الشبكة")
            running.isEmpty() -> Tr.t("التحميلات في الانتظار")
            running.size == 1 -> running.first().title
            else -> Tr.f("جارٍ تحميل %s ملفات", running.size)
        }
        val text = if (running.isEmpty()) Tr.t("اضغط للتفاصيل")
        else Tr.f("التقدم %s٪ • %s", overall, FileNamer.formatSpeed(speed))

        val contentIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).putExtra("open_downloads", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(contentIntent)
            .setProgress(100, overall.coerceIn(0, 100), running.isEmpty())
            .addAction(0, Tr.t("إيقاف"), servicePending(ACTION_PAUSE, 1))
            .addAction(0, Tr.t("استئناف"), servicePending(ACTION_RESUME, 2))
            .addAction(0, Tr.t("إلغاء"), servicePending(ACTION_CANCEL, 3))

        if (running.size == 1) {
            val task = running.first()
            builder.setSubText("${task.qualityLabel} • ${FileNamer.formatBytes(task.totalBytes)}")
        }
        return builder.build()
    }

    private fun servicePending(action: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, DownloadService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(CHANNEL_ID, Tr.t("التحميلات"), NotificationManager.IMPORTANCE_LOW).apply {
                description = Tr.t("تقدم التحميل والتحكم فيه")
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "nazzel_downloads"
        const val NOTIFICATION_ID = 1001
        const val ACTION_PAUSE = "com.sayho.sayload.PAUSE_ALL"
        const val ACTION_RESUME = "com.sayho.sayload.RESUME_ALL"
        const val ACTION_CANCEL = "com.sayho.sayload.CANCEL_ALL"

        fun start(context: Context) {
            val intent = Intent(context, DownloadService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DownloadService::class.java))
        }
    }
}

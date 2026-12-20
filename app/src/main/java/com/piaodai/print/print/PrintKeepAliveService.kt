package com.piaodai.print.print

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.piaodai.print.MainActivity
import com.piaodai.print.R

/**
 * Foreground keep-alive for long RFCOMM print jobs.
 * It does not perform printing itself; it keeps the process alive and mirrors the serial
 * queue's state in an ongoing notification.  The service stops itself once the queue has
 * no pending or active work.
 */
class PrintKeepAliveService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val queue by lazy { PrintQueue.get(applicationContext) }
    private var listenerRegistered = false
    private var wakeLock: PowerManager.WakeLock? = null

    private val listener = PrintQueue.QueueListener { records -> onQueueChanged(records) }

    private val stopRunnable = Runnable {
        releaseWakeLock()
        stopForegroundCompat()
        stopSelf()
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        wakeLock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "piaodai:print")
            ?.apply { setReferenceCounted(false) }
        queue.addListener(listener)
        listenerRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForegroundCompat(buildNotification(queue.snapshot()))
        } catch (_: Throwable) {
            // If Android refuses the foreground promotion, still let the activity's queue
            // continue; the service simply stops instead of crashing the app.
            stopSelf()
            return START_NOT_STICKY
        }
        onQueueChanged(queue.snapshot())
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(stopRunnable)
        releaseWakeLock()
        if (listenerRegistered) {
            queue.removeListener(listener)
            listenerRegistered = false
        }
        super.onDestroy()
    }

    private fun onQueueChanged(records: List<PrintRecord>) {
        if (!listenerRegistered) return
        val hasWork = records.any { !it.status.isTerminal }
        if (!hasWork) {
            handler.removeCallbacks(stopRunnable)
            handler.postDelayed(stopRunnable, 800)
            return
        }
        handler.removeCallbacks(stopRunnable)
        acquireWakeLock()
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager?.notify(NOTIFICATION_ID, buildNotification(records))
        } catch (_: Throwable) {
        }
    }

    /**
     * Partial wake lock keeps the CPU alive while up to 2.5 MB per copy is written over
     * RFCOMM with the screen off.  The lock is released as soon as the queue is idle and
     * the service stops, so the printer is not held and the phone can sleep again.
     */
    private fun acquireWakeLock() {
        try {
            val lock = wakeLock ?: return
            if (!lock.isHeld) lock.acquire(15 * 60 * 1000L)
        } catch (_: Throwable) {
        }
    }

    private fun releaseWakeLock() {
        try {
            val lock = wakeLock
            if (lock != null && lock.isHeld) lock.release()
        } catch (_: Throwable) {
        }
    }

    private fun buildNotification(records: List<PrintRecord>): Notification {
        val active = records.firstOrNull { it.status.isActive }
            ?: records.firstOrNull { it.status == PrintStatus.PENDING }
        val title: String
        val text: String
        val progress: Int
        val indeterminate: Boolean
        if (active == null) {
            title = "飘带打印"
            text = "打印任务已结束"
            progress = 100
            indeterminate = false
        } else {
            title = "${active.spec.title} · ${statusLabel(active.status)}"
            text = active.message
            progress = active.progress
            indeterminate = active.status == PrintStatus.CONNECTING
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_QUEUE, true)
        }
        val pi = PendingIntent.getActivity(
            this, 1001, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_print)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (active != null) {
            builder.setProgress(100, progress.coerceIn(0, 100), indeterminate)
        }
        return builder.build()
    }

    private fun statusLabel(status: PrintStatus): String = when (status) {
        PrintStatus.PENDING -> "排队中"
        PrintStatus.PREPARING -> "生成数据"
        PrintStatus.CONNECTING -> "连接打印机"
        PrintStatus.PRINTING -> "正在打印"
        PrintStatus.DRAINING -> "释放连接"
        PrintStatus.DONE -> "已完成"
        PrintStatus.FAILED -> "失败"
        PrintStatus.CANCELLED -> "已取消"
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID, "打印状态", NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "打印队列与蓝牙发送进度"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "piaodai_print_status"
        const val NOTIFICATION_ID = 1001
        const val EXTRA_OPEN_QUEUE = "open_queue"

        fun start(context: Context) {
            try {
                val intent = Intent(context, PrintKeepAliveService::class.java)
                context.startForegroundService(intent)
            } catch (_: Throwable) {
                // Background FGS restrictions or missing permission: queue still runs in
                // process while the app is alive; the UI reports status.
            }
        }
    }
}

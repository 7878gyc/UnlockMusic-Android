package com.um.decrypt.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.um.decrypt.MainActivity
import com.um.decrypt.R
import com.um.decrypt.UmApp
import com.um.decrypt.model.TaskState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * 解密前台服务（PRD §5.3）：降低批量解密时被系统杀掉的概率。
 *
 * 队列本身仍在 AppContainer 里；本服务只负责常驻与进度通知，
 * 队列跑完（running 由 true 变 false）后自行停止。
 */
class DecryptService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var seenRunning = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification("准备中…", 0, 0))

        val queue = (application as UmApp).container.queue

        scope.launch {
            queue.tasks.collectLatest { tasks ->
                val total = tasks.size
                val done = tasks.count { it.state == TaskState.SUCCESS || it.state == TaskState.CANCELLED }
                notify(buildNotification("已处理 $done/$total", done, total))
            }
        }
        scope.launch {
            queue.running.collectLatest { running ->
                if (running) {
                    seenRunning = true
                } else if (seenRunning) {
                    stopSelf()
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "解密任务",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "批量解密进度"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun notify(notification: Notification) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(text: String, done: Int, total: Int): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setContentIntent(contentIntent)
        if (total > 0) {
            builder.setProgress(total, done, false)
        }
        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "um_decrypt"
        const val NOTIFICATION_ID = 1001
    }
}

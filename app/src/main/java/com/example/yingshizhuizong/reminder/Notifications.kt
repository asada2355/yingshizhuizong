package com.example.yingshizhuizong.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.yingshizhuizong.MainActivity
import com.example.yingshizhuizong.R

object Notifications {

    const val CHANNEL_RELEASE = "release_reminders"

    /** 通知里的「标记已看」操作 */
    const val ACTION_MARK_WATCHED = "com.example.yingshizhuizong.reminder.ACTION_MARK_WATCHED"

    /** 通知里的「稍后提醒」操作 */
    const val ACTION_SNOOZE = "com.example.yingshizhuizong.reminder.ACTION_SNOOZE"

    /** 操作 Intent 里携带的看单 id */
    const val EXTRA_ITEM_ID = "com.example.yingshizhuizong.reminder.EXTRA_ITEM_ID"

    /** 操作 Intent 里携带的影片标题（用于通知文案） */
    const val EXTRA_TITLE = "com.example.yingshizhuizong.reminder.EXTRA_TITLE"

    fun createChannels(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_RELEASE,
            "上映提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "影片上映提醒通知"
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    /**
     * 发送上映提醒。
     *
     * @return true 表示通知真正发出；false 表示没有通知权限 / 被系统拦截，调用方不应标记「已提醒」。
     */
    fun showReleaseReminder(
        context: Context,
        id: Int,
        title: String,
        message: String,
        itemId: Long = 0L,
        itemTitle: String = "",
    ): Boolean {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val channel = context.getSystemService(NotificationManager::class.java)
            ?.getNotificationChannel(CHANNEL_RELEASE)
        if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) return false

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_RELEASE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .setPriority(NotificationCompat.PRIORITY_HIGH)

        if (itemId > 0L) {
            builder.addAction(
                0,
                "标记已看",
                actionPending(context, id * 10 + 1, ACTION_MARK_WATCHED, itemId, itemTitle, id)
            )
            builder.addAction(
                0,
                "稍后提醒",
                actionPending(context, id * 10 + 2, ACTION_SNOOZE, itemId, itemTitle, id)
            )
        }

        return runCatching {
            manager.notify(id, builder.build())
            true
        }.getOrDefault(false)
    }

    private fun actionPending(
        context: Context,
        requestCode: Int,
        action: String,
        itemId: Long,
        itemTitle: String,
        notificationId: Int,
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_ITEM_ID, itemId)
            putExtra(EXTRA_TITLE, itemTitle)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** 操作 Intent 里携带的通知 id，用于操作后收起通知 */
    const val EXTRA_NOTIFICATION_ID = "com.example.yingshizhuizong.reminder.EXTRA_NOTIFICATION_ID"
}
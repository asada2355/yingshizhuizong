package com.example.yingshizhuizong.reminder

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.yingshizhuizong.data.AppDatabase
import com.example.yingshizhuizong.data.entity.WatchStatus
import com.example.yingshizhuizong.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 上映提醒通知里的操作按钮：
 * - 「标记已看」：把这部影片设为已看，并清掉通知；
 * - 「稍后提醒」：清掉已提醒标记，让周期任务下次再提醒。
 *
 * 这是通知栏对主 App 数据的一次「写」操作。
 */
class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val itemId = intent.getLongExtra(Notifications.EXTRA_ITEM_ID, -1L)
        if (itemId <= 0L) return
        val notificationId = intent.getIntExtra(Notifications.EXTRA_NOTIFICATION_ID, itemId.toInt())

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context)
                when (intent.action) {
                    Notifications.ACTION_MARK_WATCHED -> {
                        val item = db.watchItemDao().getById(itemId) ?: return@launch
                        if (item.status != WatchStatus.WATCHED) {
                            val now = System.currentTimeMillis()
                            db.watchItemDao().update(
                                item.copy(
                                    status = WatchStatus.WATCHED,
                                    reminderEnabled = false,
                                    watchedAt = now,
                                    updatedAt = now,
                                )
                            )
                        }
                        WidgetUpdater.notifyUpdate(context)
                    }

                    Notifications.ACTION_SNOOZE -> {
                        db.watchItemDao().clearReminded(itemId)
                    }
                }
                // 操作后把这条通知收起
                runCatching {
                    context.getSystemService(NotificationManager::class.java)?.cancel(notificationId)
                }
            } catch (_: Throwable) {
                // 忽略，避免影响通知栏
            } finally {
                pendingResult.finish()
            }
        }
    }
}
package com.example.yingshizhuizong.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.yingshizhuizong.data.AppDatabase
import com.example.yingshizhuizong.settings.SettingsRepository
import com.example.yingshizhuizong.widget.WidgetUpdater
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** 周期任务：检查即将上映的影片并发送提醒通知 */
class ReleaseReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val db = AppDatabase.getInstance(applicationContext)
        val daysBefore = SettingsRepository(applicationContext).reminderDays()

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val horizon = todayStart + (daysBefore.toLong() + 1) * 24 * 60 * 60 * 1000L - 1L

        val candidates = db.watchItemDao().getReminderCandidates(todayStart, horizon)
        val formatter = DateTimeFormatter.ofPattern("yyyy年M月d日")

        candidates.forEach { item ->
            val release = item.releaseDate ?: return@forEach
            val date = Instant.ofEpochMilli(release).atZone(zone).toLocalDate()
            val daysLeft = ChronoUnit.DAYS.between(today, date)
            val message = when {
                daysLeft <= 0L -> "《${item.title}》今天上映啦！"
                daysLeft == 1L -> "《${item.title}》明天上映，记得观看～"
                else -> "《${item.title}》还有 ${daysLeft} 天上映（${formatter.format(date)}）"
            }
            val sent = Notifications.showReleaseReminder(
                applicationContext,
                item.id.toInt(),
                "上映提醒",
                message,
                itemId = item.id,
                itemTitle = item.title,
            )
            // 只有通知真正发出才标记「已提醒」；没权限/被拦截时下次还会再试
            if (sent) {
                db.watchItemDao().markReminded(item.id, release)
            }
        }
        // 顺带刷新桌面小组件，让「M月d日 · N天后」保持最新
        WidgetUpdater.notifyUpdate(applicationContext)
        return Result.success()
    }
}

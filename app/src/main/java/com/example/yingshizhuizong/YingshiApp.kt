package com.example.yingshizhuizong

import android.app.Application
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.yingshizhuizong.data.AppDatabase
import com.example.yingshizhuizong.data.Repository
import com.example.yingshizhuizong.data.SeedData
import com.example.yingshizhuizong.reminder.Notifications
import com.example.yingshizhuizong.reminder.ReleaseReminderWorker
import com.example.yingshizhuizong.widget.WidgetRefreshWorker
import com.example.yingshizhuizong.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class YingshiApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: Repository by lazy { Repository(this, database) }

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        scheduleReminderWorker()
        scheduleWidgetRotation()
        seedIfNeeded()
    }

    /** 每次启动：填充示例影片（若空），并补抓缺失的海报 */
    private fun seedIfNeeded() {
        appScope.launch {
            SeedData.seedIfEmpty(database)
            SeedData.enrichMissingCategories(database)
            SeedData.enrichMissingPosters(database)
            // 启动时顺便刷新一次桌面小组件（日期变「还有 N 天」后保持准确）
            WidgetUpdater.notifyUpdate(this@YingshiApp)
        }
    }

    private fun scheduleReminderWorker() {
        val request = PeriodicWorkRequestBuilder<ReleaseReminderWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "release_reminder_worker",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    /** 小组件轮换：每天换一批影片展示（候选满 5 部后才会有变化） */
    private fun scheduleWidgetRotation() {
        val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(24, TimeUnit.HOURS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "widget_rotation_worker",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}

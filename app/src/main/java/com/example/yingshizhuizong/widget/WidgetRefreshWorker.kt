package com.example.yingshizhuizong.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * 定时轮换小组件内容：每次运行把显示批次往后推一位，并刷新所有小组件实例，
 * 这样桌面上的「即将上映」会轮流展示不同的影片。
 */
class WidgetRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val manager = AppWidgetManager.getInstance(applicationContext)
        val ids = manager.getAppWidgetIds(
            ComponentName(applicationContext, WatchlistWidgetProvider::class.java)
        )
        if (ids.isEmpty()) return Result.success()

        WidgetRotation.advance(applicationContext)
        WatchlistWidgetProvider.refreshNow(applicationContext)
        return Result.success()
    }
}
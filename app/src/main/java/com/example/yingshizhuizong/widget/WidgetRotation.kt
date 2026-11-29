package com.example.yingshizhuizong.widget

import android.content.Context

/**
 * 小组件轮换：记录当前显示到第几批，每次定时刷新往后推一批，
 * 让桌面每次看到的都是不同的影片。
 */
object WidgetRotation {

    private const val PREFS = "widget_rotation"
    private const val KEY_OFFSET = "offset"

    fun currentOffset(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_OFFSET, 0)

    /** 推到下一批，返回新的偏移量 */
    fun advance(context: Context): Int {
        val next = currentOffset(context) + 1
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_OFFSET, next)
            .apply()
        return next
    }

    /**
     * 从全部候选里按偏移量取出一批（首尾相接循环）。
     * 候选数量不超过一批时直接全返回。
     */
    fun <T> pickBatch(all: List<T>, offset: Int, batchSize: Int): List<T> {
        if (all.isEmpty()) return emptyList()
        if (all.size <= batchSize) return all
        val start = ((offset % all.size) + all.size) % all.size
        return (0 until batchSize).map { all[(start + it) % all.size] }
    }
}
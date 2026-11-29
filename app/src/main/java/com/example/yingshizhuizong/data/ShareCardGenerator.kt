package com.example.yingshizhuizong.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.example.yingshizhuizong.data.entity.WatchItem
import com.example.yingshizhuizong.ui.components.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 生成一部影片的分享卡片（1080×1440 PNG）。
 *
 * 内容：海报大图 + 渐变遮罩 + 片名/原名 + 分类/类型/评分 + 短评 + 状态角标 + 底部水印。
 * 海报下载失败时用纯色底 + 占位，不影响分享。
 */
object ShareCardGenerator {

    private const val W = 1080
    private const val H = 1440

    suspend fun generate(context: Context, item: WatchItem): File = withContext(Dispatchers.IO) {
        val poster = loadPoster(item.posterUrl)
        val bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 背景：海报铺满，画不下就裁切
        paint.color = Color.parseColor("#1C1B1F")
        canvas.drawRect(0f, 0f, W.toFloat(), H.toFloat(), paint)
        if (poster != null) {
            val src = Rect(0, 0, poster.width, poster.height)
            val scale = maxOf(W.toFloat() / poster.width, H.toFloat() / poster.height)
            val dw = (poster.width * scale).toInt()
            val dh = (poster.height * scale).toInt()
            val left = (W - dw) / 2
            val top = (H - dh) / 2
            canvas.drawBitmap(poster, src, Rect(left, top, left + dw, top + dh), paint)
        }

        // 底部渐变，保证文字可读
        paint.shader = LinearGradient(
            0f, H * 0.45f, 0f, H.toFloat(),
            intArrayOf(Color.TRANSPARENT, Color.parseColor("#E6000000"), Color.parseColor("#F2000000")),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, H * 0.45f, W.toFloat(), H.toFloat(), paint)
        paint.shader = null

        // 片名（按宽度自动缩字号，避免长片名溢出）
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 68f
            isFakeBoldText = true
        }
        // 留 8% 余量，避免中文粗体测量与实际渲染的细微差异导致溢出
        val maxTitleWidth = (W - 128f) * 0.92f
        var titleSize = 68f
        while (titlePaint.measureText(item.title) > maxTitleWidth && titleSize > 30f) {
            titleSize -= 2f
            titlePaint.textSize = titleSize
        }
        canvas.drawText(item.title, 64f, H - 330f, titlePaint)

        // 原名
        if (item.originalTitle.isNotBlank()) {
            val originalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#B3FFFFFF")
                textSize = 40f
            }
            canvas.drawText(item.originalTitle, 64f, H - 262f, originalPaint)
        }

        // 分类 · 类型 · 年份
        val meta = buildList {
            add(item.category.label)
            add(item.type.label())
            item.releaseDate?.let {
                add(SimpleDateFormat("yyyy", Locale.CHINA).format(Date(it)))
            }
        }.joinToString("  ·  ")
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CCFFFFFF")
            textSize = 38f
        }
        canvas.drawText(meta, 64f, H - 196f, metaPaint)

        // 评分
        if (item.rating > 0f) {
            val ratingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FFD54F")
                textSize = 44f
                isFakeBoldText = true
            }
            canvas.drawText("★ %.1f".format(item.rating), 64f, H - 120f, ratingPaint)
        } else {
            val ratingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#99FFFFFF")
                textSize = 38f
            }
            canvas.drawText("尚未评分", 64f, H - 126f, ratingPaint)
        }

        // 状态角标（右上角）
        val statusText = item.status.label()
        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 34f
        }
        val statusWidth = statusPaint.measureText(statusText) + 48f
        val badge = RectF(W - 64f - statusWidth, 64f, W - 64f, 128f)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B3000000")
        }
        canvas.drawRoundRect(badge, 32f, 32f, badgePaint)
        paint.color = statusColor(item.status.name)
        canvas.drawRoundRect(
            RectF(badge.left + 12f, badge.top + 16f, badge.left + 28f, badge.bottom - 16f),
            8f, 8f, paint
        )
        canvas.drawText(statusText, badge.left + 40f, badge.top + 43f, statusPaint)

        // 短评（最多两行，放在评分上方）
        if (item.comment.isNotBlank()) {
            val commentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E6FFFFFF")
                textSize = 36f
            }
            val lines = wrapText(item.comment, commentPaint, W - 128f).take(2)
            lines.forEachIndexed { index, line ->
                canvas.drawText(line, 64f, H - 560f + index * 46f, commentPaint)
            }
        }

        // 底部水印
        val watermark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#66FFFFFF")
            textSize = 30f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("影视追踪 · 我的看单", W - 64f, H - 40f, watermark)

        val dir = File(context.cacheDir, "share")
        if (!dir.exists()) dir.mkdirs()
        val safeTitle = item.title
            .replace(Regex("[\\\\/:*?\"<>|\\s：；，。、（）【】《》]"), "_")
            .take(20)
            .ifBlank { "film" }
        val file = File(dir, "share_$safeTitle.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        file
    }

    private fun loadPoster(url: String): Bitmap? {
        if (url.isBlank()) return null
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
            }
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        var line = StringBuilder()
        for (ch in text) {
            val candidate = line.toString() + ch
            if (paint.measureText(candidate) > maxWidth && line.isNotEmpty()) {
                result += line.toString()
                line = StringBuilder().append(ch)
            } else {
                line.append(ch)
            }
        }
        if (line.isNotEmpty()) result += line.toString()
        return result
    }

    private fun statusColor(name: String): Int = when (name) {
        "WATCHING" -> Color.parseColor("#0061A4")
        "WATCHED" -> Color.parseColor("#2E7D32")
        "DROPPED" -> Color.parseColor("#757575")
        else -> Color.parseColor("#6750A4")
    }
}
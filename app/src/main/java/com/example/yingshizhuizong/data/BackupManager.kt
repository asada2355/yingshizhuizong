package com.example.yingshizhuizong.data

import android.content.Context
import android.net.Uri
import com.example.yingshizhuizong.data.entity.Note
import com.example.yingshizhuizong.data.entity.WatchCategory
import com.example.yingshizhuizong.data.entity.WatchItem
import com.example.yingshizhuizong.data.entity.WatchStatus
import com.example.yingshizhuizong.data.entity.WatchType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 备份结果 */
data class BackupResult(val file: File, val itemCount: Int, val noteCount: Int)

/** 恢复结果 */
data class RestoreResult(val itemCount: Int, val noteCount: Int)

/**
 * 看单备份 / 恢复。
 *
 * 格式是 JSON，包含全部看单字段和观影笔记；导入时按「标题 + 类型」判重，
 * 已存在的条目会合并（保留用户状态/评分/分类，只补空字段），不会重复插入。
 */
object BackupManager {

    private const val VERSION = 1

    /** 导出到缓存目录，返回可分享的文件（需要 FileProvider 授权） */
    suspend fun export(context: Context): BackupResult = withContext(Dispatchers.IO) {
        val db = AppDatabase.getInstance(context)
        val items = db.watchItemDao().getAll()
        val notes = db.noteDao().getAll()

        val root = JSONObject()
        root.put("app", "影视追踪")
        root.put("version", VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val itemsArray = JSONArray()
        items.forEach { item ->
            itemsArray.put(item.toJson())
        }
        root.put("items", itemsArray)

        val notesArray = JSONArray()
        notes.forEach { note ->
            notesArray.put(
                JSONObject().apply {
                    put("watchItemId", note.watchItemId)
                    put("content", note.content)
                    put("episode", note.episode)
                    put("createdAt", note.createdAt)
                    put("updatedAt", note.updatedAt)
                }
            )
        }
        root.put("notes", notesArray)

        val dir = File(context.cacheDir, "backup")
        if (!dir.exists()) dir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
        val file = File(dir, "yingshi_backup_$stamp.json")
        file.writeText(root.toString(2))
        BackupResult(file, items.size, notes.size)
    }

    /** 从用户选择的 URI 导入；返回新增/合并的条目数 */
    suspend fun restore(context: Context, uri: Uri): RestoreResult = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: throw IllegalArgumentException("无法读取备份文件")
        val root = JSONObject(text)
        val itemsArray = root.optJSONArray("items") ?: JSONArray()
        val notesArray = root.optJSONArray("notes") ?: JSONArray()

        val db = AppDatabase.getInstance(context)
        var imported = 0
        val idMap = mutableMapOf<Long, Long>()

        for (i in 0 until itemsArray.length()) {
            val o = itemsArray.optJSONObject(i) ?: continue
            val item = o.toWatchItem()
            val existing = db.watchItemDao().findByTitleAndType(item.title, item.type)
            if (existing != null) {
                // 已存在：合并补全空字段，保留用户现有状态/评分/分类
                idMap[o.optLong("id")] = existing.id
                val merged = existing.copy(
                    posterUrl = existing.posterUrl.ifBlank { item.posterUrl },
                    releaseDate = existing.releaseDate ?: item.releaseDate,
                    comment = existing.comment.ifBlank { item.comment },
                    tmdbId = if (existing.tmdbId > 0) existing.tmdbId else item.tmdbId,
                    trailerKey = existing.trailerKey.ifBlank { item.trailerKey },
                    trailerName = existing.trailerName.ifBlank { item.trailerName },
                    trailerUrl = existing.trailerUrl.ifBlank { item.trailerUrl },
                    category = if (existing.category == WatchCategory.OTHER) item.category else existing.category,
                )
                db.watchItemDao().update(merged)
            } else {
                val newId = db.watchItemDao().insert(item.copy(id = 0))
                idMap[o.optLong("id")] = newId
                imported++
            }
        }

        var importedNotes = 0
        for (i in 0 until notesArray.length()) {
            val o = notesArray.optJSONObject(i) ?: continue
            val sourceItemId = o.optLong("watchItemId")
            val targetItemId = idMap[sourceItemId] ?: continue
            val content = o.optString("content")
            val episode = o.optString("episode")
            // 重复导入时跳过已存在的笔记，避免越导越多
            if (db.noteDao().countSameNote(targetItemId, content, episode) > 0) continue
            db.noteDao().insert(
                Note(
                    id = 0,
                    watchItemId = targetItemId,
                    content = content,
                    episode = episode,
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                )
            )
            importedNotes++
        }

        RestoreResult(imported, importedNotes)
    }

    private fun WatchItem.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("originalTitle", originalTitle)
        put("type", type.name)
        put("status", status.name)
        put("category", category.name)
        put("posterUrl", posterUrl)
        put("releaseDate", releaseDate ?: JSONObject.NULL)
        put("rating", rating.toDouble())
        put("comment", comment)
        put("reminderEnabled", reminderEnabled)
        put("notifiedForDate", notifiedForDate ?: JSONObject.NULL)
        put("watchedAt", watchedAt ?: JSONObject.NULL)
        put("seasonNumber", seasonNumber)
        put("episodeNumber", episodeNumber)
        put("tmdbId", tmdbId)
        put("trailerKey", trailerKey)
        put("trailerName", trailerName)
        put("trailerUrl", trailerUrl)
        put("createdAt", createdAt)
        put("updatedAt", updatedAt)
    }

    private fun JSONObject.toWatchItem(): WatchItem = WatchItem(
        title = optString("title").trim().ifBlank { "未命名影片" },
        originalTitle = optString("originalTitle"),
        type = runCatching { WatchType.valueOf(optString("type")) }.getOrDefault(WatchType.MOVIE),
        status = runCatching { WatchStatus.valueOf(optString("status")) }.getOrDefault(WatchStatus.WANT),
        category = runCatching { WatchCategory.valueOf(optString("category")) }.getOrDefault(WatchCategory.OTHER),
        posterUrl = optString("posterUrl"),
        releaseDate = optLongOrNull("releaseDate"),
        rating = optDouble("rating", 0.0).toFloat(),
        comment = optString("comment"),
        reminderEnabled = optBoolean("reminderEnabled", false),
        notifiedForDate = optLongOrNull("notifiedForDate"),
        watchedAt = optLongOrNull("watchedAt"),
        seasonNumber = optInt("seasonNumber", 0),
        episodeNumber = optInt("episodeNumber", 0),
        tmdbId = optInt("tmdbId", 0),
        trailerKey = optString("trailerKey"),
        trailerName = optString("trailerName"),
        trailerUrl = optString("trailerUrl"),
        createdAt = optLong("createdAt", System.currentTimeMillis()),
        updatedAt = optLong("updatedAt", System.currentTimeMillis()),
    )

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (isNull(key)) null else optLong(key)
}
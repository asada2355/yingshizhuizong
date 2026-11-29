package com.example.yingshizhuizong.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.yingshizhuizong.data.entity.Note
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: Note): Long

    @Update
    suspend fun update(note: Note)

    @Delete
    suspend fun delete(note: Note)

    @Query("SELECT * FROM notes WHERE watchItemId = :watchItemId ORDER BY createdAt DESC")
    fun observeForItem(watchItemId: Long): Flow<List<Note>>

    @Query("SELECT COUNT(*) FROM notes WHERE watchItemId = :watchItemId")
    fun observeCount(watchItemId: Long): Flow<Int>

    /** 备份导出用：一次性拿到全部笔记 */
    @Query("SELECT * FROM notes")
    suspend fun getAll(): List<Note>

    /** 备份恢复判重：同一部影片下内容相同的笔记是否已存在 */
    @Query("SELECT COUNT(*) FROM notes WHERE watchItemId = :watchItemId AND content = :content AND episode = :episode")
    suspend fun countSameNote(watchItemId: Long, content: String, episode: String): Int
}

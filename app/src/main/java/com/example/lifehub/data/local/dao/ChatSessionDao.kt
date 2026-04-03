package com.example.lifehub.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.lifehub.data.local.entity.ChatSessionEntity
import kotlinx.coroutines.flow.Flow

/**
 * AI会话DAO
 */
@Dao
interface ChatSessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(entity: ChatSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ChatSessionEntity>)

    @Query("SELECT * FROM chat_sessions WHERE user_id = :userId AND is_deleted = 0 ORDER BY updated_at DESC, created_at DESC, session_id DESC")
    suspend fun getByUserId(userId: Int): List<ChatSessionEntity>

    @Query("SELECT * FROM chat_sessions WHERE user_id = :userId AND is_deleted = 0 ORDER BY updated_at DESC, created_at DESC, session_id DESC")
    fun observeByUserId(userId: Int): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE session_id = :sessionId LIMIT 1")
    suspend fun getBySessionId(sessionId: Int): ChatSessionEntity?

    @Query("UPDATE chat_sessions SET title = :title, updated_at = :updatedAt, last_synced_at = :lastSyncedAt WHERE session_id = :sessionId")
    suspend fun updateTitle(
        sessionId: Int,
        title: String,
        updatedAt: String,
        lastSyncedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM chat_sessions WHERE session_id = :sessionId")
    suspend fun deleteBySessionId(sessionId: Int)

    @Query("DELETE FROM chat_sessions WHERE user_id = :userId")
    suspend fun deleteAllByUserId(userId: Int)
}

package com.example.lifehub.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.lifehub.data.local.entity.ChatMessageEntity
import kotlinx.coroutines.flow.Flow

/**
 * AI会话消息DAO
 */
@Dao
interface ChatMessageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entities: List<ChatMessageEntity>)

    @Query("SELECT * FROM chat_messages WHERE session_id = :sessionId ORDER BY COALESCE(created_at, ''), local_id")
    suspend fun getBySessionId(sessionId: Int): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE session_id = :sessionId ORDER BY COALESCE(created_at, ''), local_id")
    fun observeBySessionId(sessionId: Int): Flow<List<ChatMessageEntity>>

    @Query("DELETE FROM chat_messages WHERE session_id = :sessionId")
    suspend fun deleteBySessionId(sessionId: Int)
}

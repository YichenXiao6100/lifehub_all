package com.example.lifehub.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * AI会话本地缓存实体
 * sessionId 与后端会话ID一致；离线本地会话使用负数ID。
 */
@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey
    @ColumnInfo(name = "session_id")
    val sessionId: Int,
    @ColumnInfo(name = "user_id")
    val userId: Int,
    val title: String,
    @ColumnInfo(name = "assistant_type")
    val assistantType: String = "exercise",
    @ColumnInfo(name = "created_at")
    val createdAt: String? = null,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String? = null,
    @ColumnInfo(name = "is_deleted")
    val isDeleted: Boolean = false,
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Long = System.currentTimeMillis()
)

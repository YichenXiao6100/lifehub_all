package com.example.lifehub.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * AI会话消息本地缓存实体
 */
@Entity(
    tableName = "chat_messages",
    indices = [
        Index(value = ["session_id", "created_at"]),
        Index(value = ["session_id", "message_id"])
    ]
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "local_id")
    val localId: Long = 0,
    @ColumnInfo(name = "message_id")
    val messageId: Int? = null,
    @ColumnInfo(name = "session_id")
    val sessionId: Int,
    val role: String,
    val content: String,
    @ColumnInfo(name = "trip_id")
    val tripId: Int? = null,
    @ColumnInfo(name = "flow_type")
    val flowType: String? = null,
    @ColumnInfo(name = "trace_json")
    val traceJson: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: String? = null,
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Long = System.currentTimeMillis()
)

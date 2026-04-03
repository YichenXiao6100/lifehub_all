package com.example.lifehub.data.repository

import com.example.lifehub.data.ChatMessageCreateRequest
import com.example.lifehub.data.ChatMessageData
import com.example.lifehub.data.ChatSessionCreateRequest
import com.example.lifehub.data.ChatSessionData
import com.example.lifehub.data.local.EntityMapper
import com.example.lifehub.data.local.dao.ChatMessageDao
import com.example.lifehub.data.local.dao.ChatSessionDao
import com.example.lifehub.data.local.entity.ChatMessageEntity
import com.example.lifehub.data.local.entity.ChatSessionEntity
import com.example.lifehub.network.ApiService
import java.time.OffsetDateTime

/**
 * AI会话仓库
 * 策略：优先请求远端；失败时回退本地缓存。
 */
class ChatRepository(
    private val apiService: ApiService,
    private val chatSessionDao: ChatSessionDao,
    private val chatMessageDao: ChatMessageDao
) {

    suspend fun loadSessions(userId: Int): List<ChatSessionData> {
        return try {
            val localSessionMap = chatSessionDao.getByUserId(userId).associateBy { it.sessionId }
            val response = apiService.getChatSessions(userId)
            if (response.code == 200) {
                val sessions = response.data.map { remote ->
                    val local = localSessionMap[remote.id]
                    if (local != null && isDefaultSessionTitle(remote.title) && !isDefaultSessionTitle(local.title)) {
                        remote.copy(title = local.title)
                    } else {
                        remote
                    }
                }
                chatSessionDao.insertAll(sessions.map(EntityMapper::toChatSessionEntity))
                sessions
            } else {
                chatSessionDao.getByUserId(userId).map(EntityMapper::toChatSessionData)
            }
        } catch (_: Exception) {
            chatSessionDao.getByUserId(userId).map(EntityMapper::toChatSessionData)
        }
    }

    suspend fun loadMessages(sessionId: Int, userId: Int): List<ChatMessageData> {
        return try {
            val response = apiService.getChatSessionMessages(sessionId, userId)
            if (response.code == 200) {
                chatMessageDao.deleteBySessionId(sessionId)
                chatMessageDao.insertAll(response.data.map(EntityMapper::toChatMessageEntity))
                response.data
            } else {
                chatMessageDao.getBySessionId(sessionId).map(EntityMapper::toChatMessageData)
            }
        } catch (_: Exception) {
            chatMessageDao.getBySessionId(sessionId).map(EntityMapper::toChatMessageData)
        }
    }

    suspend fun createSession(
        userId: Int,
        title: String?,
        assistantType: String = "exercise"
    ): ChatSessionData {
        return try {
            val response = apiService.createChatSession(
                ChatSessionCreateRequest(
                    userId = userId,
                    title = title,
                    assistantType = assistantType
                )
            )
            val remote = response.data
            if (response.code == 200 && remote != null) {
                chatSessionDao.insertOrUpdate(EntityMapper.toChatSessionEntity(remote))
                remote
            } else {
                createLocalFallbackSession(userId, title, assistantType)
            }
        } catch (_: Exception) {
            createLocalFallbackSession(userId, title, assistantType)
        }
    }

    suspend fun deleteSession(sessionId: Int, userId: Int): Boolean {
        val remoteOk = try {
            apiService.deleteChatSession(sessionId, userId).code == 200
        } catch (_: Exception) {
            false
        }

        // 本地总是删除，保证UI一致
        chatMessageDao.deleteBySessionId(sessionId)
        chatSessionDao.deleteBySessionId(sessionId)
        return remoteOk
    }

    suspend fun saveUserMessage(sessionId: Int, content: String): ChatMessageData {
        applyFirstMessageTitleIfNeeded(sessionId, content)

        val localFallback = ChatMessageData(
            id = 0,
            sessionId = sessionId,
            role = "user",
            content = content,
            createdAt = null
        )

        return try {
            val response = apiService.saveChatMessage(
                sessionId = sessionId,
                request = ChatMessageCreateRequest(content = content, role = "user")
            )
            val saved = response.data ?: localFallback
            chatMessageDao.insert(EntityMapper.toChatMessageEntity(saved))
            saved
        } catch (_: Exception) {
            chatMessageDao.insert(
                ChatMessageEntity(
                    sessionId = sessionId,
                    role = "user",
                    content = content,
                    createdAt = null
                )
            )
            localFallback
        }
    }

    suspend fun saveAssistantMessage(
        sessionId: Int,
        content: String,
        tripId: Int? = null,
        flowType: String? = null
    ) {
        chatMessageDao.insert(
            ChatMessageEntity(
                sessionId = sessionId,
                role = "assistant",
                content = content,
                tripId = tripId,
                flowType = flowType,
                createdAt = null
            )
        )
    }

    private suspend fun createLocalFallbackSession(
        userId: Int,
        title: String?,
        assistantType: String
    ): ChatSessionData {
        val localId = -(System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        val entity = ChatSessionEntity(
            sessionId = localId,
            userId = userId,
            title = title?.takeIf { it.isNotBlank() } ?: "新对话",
            assistantType = assistantType,
            createdAt = null,
            updatedAt = null,
            isDeleted = false
        )
        chatSessionDao.insertOrUpdate(entity)
        return EntityMapper.toChatSessionData(entity)
    }

    private suspend fun applyFirstMessageTitleIfNeeded(sessionId: Int, content: String) {
        val session = chatSessionDao.getBySessionId(sessionId) ?: return
        if (!isDefaultSessionTitle(session.title)) return

        val normalized = content.trim().replace(Regex("\\s+"), " ")
        if (normalized.isBlank()) return

        val newTitle = normalized.take(20)
        chatSessionDao.updateTitle(
            sessionId = sessionId,
            title = newTitle,
            updatedAt = OffsetDateTime.now().toString()
        )
    }

    private fun isDefaultSessionTitle(title: String?): Boolean {
        val text = title?.trim().orEmpty()
        return text.isEmpty() || text == "新对话"
    }
}

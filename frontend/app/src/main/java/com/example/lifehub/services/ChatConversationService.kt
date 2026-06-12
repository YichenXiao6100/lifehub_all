package com.example.lifehub.services

import com.example.lifehub.data.ChatMessageData
import com.example.lifehub.data.ChatSessionData
import com.example.lifehub.data.repository.ChatRepository

/**
 * 会话服务层：提供页面所需的会话管理能力
 */
class ChatConversationService(
    private val chatRepository: ChatRepository
) {

    suspend fun loadSessions(userId: Int): List<ChatSessionData> {
        return chatRepository.loadSessions(userId)
    }

    suspend fun loadMessages(sessionId: Int, userId: Int): List<ChatMessageData> {
        return chatRepository.loadMessages(sessionId, userId)
    }

    suspend fun createSession(userId: Int, title: String?, assistantType: String = "exercise"): ChatSessionData {
        return chatRepository.createSession(userId, title, assistantType)
    }

    suspend fun deleteSession(sessionId: Int, userId: Int): Boolean {
        return chatRepository.deleteSession(sessionId, userId)
    }

    suspend fun saveUserMessage(sessionId: Int, content: String): ChatMessageData {
        return chatRepository.saveUserMessage(sessionId, content)
    }

    suspend fun saveAssistantMessage(sessionId: Int, content: String, tripId: Int? = null, flowType: String? = null) {
        chatRepository.saveAssistantMessage(sessionId, content, tripId, flowType)
    }
}

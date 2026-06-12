package com.example.lifehub.data

import com.google.gson.annotations.SerializedName

data class ChatSessionCreateRequest(
    @SerializedName("user_id") val userId: Int,
    @SerializedName("title") val title: String? = null,
    @SerializedName("assistant_type") val assistantType: String = "exercise"
)

data class ChatSessionData(
    @SerializedName("id") val id: Int,
    @SerializedName("user_id") val userId: Int,
    @SerializedName("title") val title: String,
    @SerializedName("assistant_type") val assistantType: String,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null,
    @SerializedName("is_deleted") val isDeleted: Boolean = false
)

data class ChatSessionResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: ChatSessionData? = null
)

data class ChatSessionListResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<ChatSessionData> = emptyList()
)

data class ChatMessageCreateRequest(
    @SerializedName("content") val content: String,
    @SerializedName("role") val role: String = "user"
)

data class ChatMessageData(
    @SerializedName("id") val id: Int,
    @SerializedName("session_id") val sessionId: Int,
    @SerializedName("role") val role: String,
    @SerializedName("content") val content: String,
    @SerializedName("trip_id") val tripId: Int? = null,
    @SerializedName("flow_type") val flowType: String? = null,
    @SerializedName("trace_json") val traceJson: List<AgentTraceStep>? = null,
    @SerializedName("created_at") val createdAt: String? = null
)

data class ChatMessageResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: ChatMessageData? = null
)

data class ChatMessageListResponse(
    @SerializedName("code") val code: Int,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<ChatMessageData> = emptyList()
)

sealed class ChatSessionsState {
    object Idle : ChatSessionsState()
    object Loading : ChatSessionsState()
    data class Success(val sessions: List<ChatSessionData>) : ChatSessionsState()
    data class Error(val message: String) : ChatSessionsState()
}

sealed class ChatMessagesState {
    object Idle : ChatMessagesState()
    object Loading : ChatMessagesState()
    data class Success(val messages: List<ChatMessageData>) : ChatMessagesState()
    data class Error(val message: String) : ChatMessagesState()
}
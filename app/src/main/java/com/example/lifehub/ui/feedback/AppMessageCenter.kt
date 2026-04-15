package com.example.lifehub.ui.feedback

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** 全局UI提示消息类型 */
enum class AppMessageType {
    SUCCESS,
    ERROR,
    INFO
}

/** 全局UI提示消息模型 */
data class AppMessage(
    val text: String,
    val type: AppMessageType = AppMessageType.INFO
)

/** 全局消息中心：ViewModel和页面均可发消息，导航层统一渲染。 */
object AppMessageCenter {
    private val _messages = MutableSharedFlow<AppMessage>(extraBufferCapacity = 64)
    val messages = _messages.asSharedFlow()

    fun success(text: String) {
        _messages.tryEmit(AppMessage(text = text, type = AppMessageType.SUCCESS))
    }

    fun error(text: String) {
        _messages.tryEmit(AppMessage(text = text, type = AppMessageType.ERROR))
    }

    fun info(text: String) {
        _messages.tryEmit(AppMessage(text = text, type = AppMessageType.INFO))
    }
}

/** 将底层异常文案映射为用户可读且统一的前端提示。 */
fun toFriendlyMessage(raw: String?, fallback: String): String {
    val value = raw?.trim().orEmpty()
    if (value.isBlank()) return fallback

    val lower = value.lowercase()
    return when {
        "unable to resolve host" in lower -> "无网络连接"
        "failed to connect" in lower -> "无网络连接"
        "timeout" in lower -> "网络请求超时"
        "network" in lower && "error" in lower -> "无网络连接"
        else -> value
    }
}

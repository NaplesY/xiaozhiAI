package com.example.xiaozhiai.pojo

import java.util.UUID

enum class MessageRole {
    USER, ASSISTANT, SYSTEM
}

data class MessageDTO(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isAudio: Boolean = false
)
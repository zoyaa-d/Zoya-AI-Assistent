package com.example.zoya.model

enum class ZoyaState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

data class ZoyaMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sender: Sender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
) {
    enum class Sender {
        USER, ZOYA, SYSTEM, TOOL
    }
}

data class ToolCallLog(
    val id: String = java.util.UUID.randomUUID().toString(),
    val toolName: String,
    val args: Map<String, String>,
    val resultMessage: String,
    val isSuccess: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

data class ContactInfo(
    val id: String,
    val name: String,
    val phoneNumber: String,
    val email: String? = null
)

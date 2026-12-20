package com.rpdevelopment.exchat.data.model

data class Message(
    val messageId: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val text: String = "",
    val type: String = "text",
    val audioUrl: String = "",
    val imageUrl: String = "",
    val durationMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val replyToMessageId: String = "",
    val replyToSenderId: String = "",
    val replyToText: String = "",
    val reactions: Map<String, String> = emptyMap(),
    val readBy: Map<String, Long> = emptyMap(),
)

package com.rpdevelopment.exchat.ui.chats

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.rpdevelopment.exchat.data.model.ChatItem
import com.rpdevelopment.exchat.data.model.Message
import com.rpdevelopment.exchat.ui.home.MessagesUiState
import com.rpdevelopment.exchat.ui.theme.EXChatTheme

@Preview(showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun ConversationPagePreview() {
    val now = System.currentTimeMillis()
    val chat = ChatItem(
        chatId = "preview-room",
        recipientUid = "alex",
        recipientName = "Alex Rivera",
    )
    EXChatTheme {
        ConversationPage(
            currentUserId = "me",
            currentUserName = "Taylor",
            chat = chat,
            messagesState = MessagesUiState.Content(
                listOf(
                    Message(
                        messageId = "incoming-1",
                        senderId = "alex",
                        receiverId = "me",
                        text = "Hey! Are we still meeting for coffee later?",
                        timestamp = now - 180_000,
                    ),
                    Message(
                        messageId = "outgoing-1",
                        senderId = "me",
                        receiverId = "alex",
                        text = "Yep, see you at 4!",
                        timestamp = now - 120_000,
                        replyToMessageId = "incoming-1",
                        replyToSenderId = "alex",
                        replyToText = "Hey! Are we still meeting for coffee later?",
                        readBy = mapOf("alex" to now - 110_000),
                    ),
                    Message(
                        messageId = "incoming-voice",
                        senderId = "alex",
                        receiverId = "me",
                        type = "voice",
                        audioUrl = "https://res.cloudinary.com/demo/video/upload/sample.m4a",
                        durationMs = 18_000,
                        timestamp = now - 60_000,
                        reactions = mapOf("me" to "❤️"),
                    ),
                ),
            ),
            typingLabel = null,
            onTyping = {},
            onSendMessage = { _, _ -> Result.success(Unit) },
            onSendVoiceMessage = { _, _, _ -> Result.success(Unit) },
            onSendImageMessage = { _, _, _ -> Result.success(Unit) },
            onToggleReaction = { _, _ -> },
        )
    }
}

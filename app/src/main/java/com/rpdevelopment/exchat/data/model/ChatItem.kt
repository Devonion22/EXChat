package com.rpdevelopment.exchat.data.model

data class ChatItem(
    val chatId: String = "",
    val recipientUid: String = "",
    val recipientName: String = "",
    val recipientEmail: String = "",
    val lastMessage: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageId: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val recipientPhotoUrl: String = "",
    val isGroup: Boolean = false,
    val adminUid: String = "",
    val groupPhotoUrl: String = "",
    val memberIds: Map<String, Boolean> = emptyMap(),
    val memberNames: Map<String, String> = emptyMap(),
    val memberPhotoUrls: Map<String, String> = emptyMap(),
)

internal fun ChatItem.withLatestProfilePhotos(photoUrls: Map<String, String>): ChatItem = copy(
    recipientPhotoUrl = photoUrls[recipientUid] ?: recipientPhotoUrl,
    memberPhotoUrls = (memberPhotoUrls.keys + memberIds.filterValues { it }.keys).associateWith { uid ->
        photoUrls[uid] ?: memberPhotoUrls[uid].orEmpty()
    },
)

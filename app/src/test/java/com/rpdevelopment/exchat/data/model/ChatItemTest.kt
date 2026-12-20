package com.rpdevelopment.exchat.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatItemTest {
    @Test
    fun withLatestProfilePhotosReplacesStaleDirectChatPhoto() {
        val chat = ChatItem(
            recipientUid = "friend",
            recipientPhotoUrl = "https://example.com/old.jpg",
        )

        val refreshed = chat.withLatestProfilePhotos(mapOf("friend" to "https://example.com/new.jpg"))

        assertEquals("https://example.com/new.jpg", refreshed.recipientPhotoUrl)
    }

    @Test
    fun withLatestProfilePhotosRefreshesGroupMembersAndKeepsUnavailableProfiles() {
        val chat = ChatItem(
            isGroup = true,
            memberPhotoUrls = mapOf(
                "friend" to "https://example.com/old.jpg",
                "offline" to "https://example.com/cached.jpg",
            ),
        )

        val refreshed = chat.withLatestProfilePhotos(mapOf("friend" to "https://example.com/new.jpg"))

        assertEquals("https://example.com/new.jpg", refreshed.memberPhotoUrls["friend"])
        assertEquals("https://example.com/cached.jpg", refreshed.memberPhotoUrls["offline"])
    }
}
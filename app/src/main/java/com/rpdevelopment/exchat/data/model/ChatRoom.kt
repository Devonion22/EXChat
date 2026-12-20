package com.rpdevelopment.exchat.data.model

data class ChatRoom(
    val participant1: String = "",
    val participant2: String = "",
    val type: String = "direct",
    val name: String = "",
    val creatorUid: String = "",
    val groupPhotoUrl: String = "",
    val members: Map<String, Boolean> = emptyMap(),
    val memberNames: Map<String, String> = emptyMap(),
    val memberPhotoUrls: Map<String, String> = emptyMap(),
)

package com.rpdevelopment.exchat.data.model

data class User(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val displayNameLowercase: String = "",
    val username: String = "",
    val usernameChangedAt: Long = 0L,
    val photoUrl: String = "",
)

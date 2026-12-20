package com.rpdevelopment.exchat.data.model

data class UserSearchResult(
    val user: User,
    val usernameDistance: Int? = null,
)

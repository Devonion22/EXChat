package com.rpdevelopment.exchat.ui.auth

import com.google.firebase.auth.FirebaseUser

sealed interface AuthUiState {
    data object Idle : AuthUiState
    data object Loading : AuthUiState
    data class ProfileSetup(
        val user: FirebaseUser,
        val isSaving: Boolean = false,
        val errorMessage: String? = null,
    ) : AuthUiState
    data class Success(
        val user: FirebaseUser,
        val displayName: String,
        val isFreshLogin: Boolean = false,
    ) : AuthUiState
    data class Error(val message: String) : AuthUiState
}
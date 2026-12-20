package com.rpdevelopment.exchat.ui.auth

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rpdevelopment.exchat.data.model.User
import com.rpdevelopment.exchat.data.repository.AuthRepository
import com.rpdevelopment.exchat.data.repository.UserRepository
import com.rpdevelopment.exchat.ui.AppLanguage
import com.rpdevelopment.exchat.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        authRepository.getCurrentUser()?.let { user ->
            _uiState.value = AuthUiState.Loading
            viewModelScope.launch { showSignedInState(user, isFreshLogin = false) }
        }
    }

    fun login(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _uiState.value = AuthUiState.Error(AppLanguage.getString(context, R.string.auth_email_password_required))
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            authRepository.login(email.trim(), password)
                .onSuccess { user -> showSignedInState(user, isFreshLogin = true) }
                .onFailure { exception ->
                    _uiState.value = AuthUiState.Error(exception.localizedMessage ?: AppLanguage.getString(context, R.string.auth_login_failed))
                }
        }
    }

    fun signUp(name: String, username: String, email: String, password: String) {
        if (name.isBlank() || username.isBlank() || email.isBlank() || password.isBlank()) {
            _uiState.value = AuthUiState.Error(AppLanguage.getString(context, R.string.auth_signup_fields_required))
            return
        }

        viewModelScope.launch {
            _uiState.value = AuthUiState.Loading
            val availability = userRepository.isUsernameAvailable(username)
            if (availability.isFailure) {
                _uiState.value = AuthUiState.Error(
                    availability.exceptionOrNull()?.localizedMessage
                        ?: AppLanguage.getString(context, R.string.auth_username_check_failed),
                )
                return@launch
            }
            if (availability.getOrDefault(false).not()) {
                _uiState.value = AuthUiState.Error(AppLanguage.getString(context, R.string.auth_username_taken))
                return@launch
            }

            authRepository.signUp(email.trim(), password)
                .onSuccess { user ->
                    val profile = User(
                        uid = user.uid,
                        email = user.email.orEmpty(),
                        displayName = name.trim(),
                        username = username.trim(),
                    )
                    userRepository.saveUser(profile)
                        .onSuccess {
                            _uiState.value = AuthUiState.Success(
                                user = user,
                                displayName = profile.displayName,
                                isFreshLogin = true,
                            )
                        }
                        .onFailure { exception ->
                            _uiState.value = AuthUiState.Error(
                                exception.localizedMessage ?: AppLanguage.getString(context, R.string.auth_profile_save_failed),
                            )
                        }
                }
                .onFailure { exception ->
                    _uiState.value = AuthUiState.Error(exception.localizedMessage ?: AppLanguage.getString(context, R.string.auth_signup_failed))
                }
        }
    }

    fun completeProfile(name: String, username: String) {
        val setupState = _uiState.value as? AuthUiState.ProfileSetup ?: return
        if (name.isBlank() || username.isBlank()) {
            _uiState.value = setupState.copy(errorMessage = AppLanguage.getString(context, R.string.auth_profile_fields_required))
            return
        }

        _uiState.value = setupState.copy(isSaving = true, errorMessage = null)
        viewModelScope.launch {
            userRepository.completeProfile(
                uid = setupState.user.uid,
                email = setupState.user.email.orEmpty(),
                displayName = name.trim(),
                requestedUsername = username.trim(),
            ).onSuccess { profile ->
                _uiState.value = AuthUiState.Success(
                    user = setupState.user,
                    displayName = profile.displayName,
                )
            }.onFailure { error ->
                _uiState.value = AuthUiState.ProfileSetup(
                    user = setupState.user,
                    errorMessage = error.localizedMessage ?: AppLanguage.getString(context, R.string.auth_profile_save_failed),
                )
            }
        }
    }

    private suspend fun showSignedInState(user: com.google.firebase.auth.FirebaseUser, isFreshLogin: Boolean) {
        val profile = userRepository.getUserProfile(user.uid)
        if (profile == null || profile.displayName.isBlank() || profile.username.isBlank()) {
            _uiState.value = AuthUiState.ProfileSetup(user)
            return
        }

        if (profile.displayNameLowercase.isBlank()) {
            userRepository.backfillDisplayNameIndex(user.uid, profile.displayName)
                .onFailure { error ->
                    Log.w("AuthViewModel", "Could not backfill the display-name search field", error)
                }
        }
        userRepository.ensurePublicProfile(profile)
            .onFailure { error -> Log.w("AuthViewModel", "Could not publish the searchable profile", error) }
        _uiState.value = AuthUiState.Success(
            user = user,
            displayName = profile.displayName,
            isFreshLogin = isFreshLogin,
        )
    }

    fun resetState() {
        _uiState.value = AuthUiState.Idle
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            _uiState.value = AuthUiState.Idle
        }
    }
}

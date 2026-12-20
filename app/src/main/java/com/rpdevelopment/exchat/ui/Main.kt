package com.rpdevelopment.exchat.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.rpdevelopment.exchat.R
import com.rpdevelopment.exchat.ui.auth.AuthPage
import com.rpdevelopment.exchat.ui.auth.AuthUiState
import com.rpdevelopment.exchat.ui.auth.AuthViewModel
import com.rpdevelopment.exchat.ui.auth.LoginBackground
import com.rpdevelopment.exchat.ui.auth.ProfileSetupPage
import com.rpdevelopment.exchat.ui.home.HomePage
import com.rpdevelopment.exchat.ui.theme.EXChatTheme
import kotlinx.coroutines.delay

@Composable
fun Main(
    viewModel: AuthViewModel? = if (LocalInspectionMode.current) null else hiltViewModel(),
    initialChatId: String = "",
) {
    if (viewModel == null) {
        MainContent(
            uiState = AuthUiState.Idle,
            onLoginSubmit = { _, _ -> },
            onSignUpSubmit = { _, _, _, _ -> },
            onLogout = {},
            initialChatId = initialChatId,
        )
    } else {
        val uiState by viewModel.uiState.collectAsState()
        MainContent(
            uiState = uiState,
            onLoginSubmit = viewModel::login,
            onSignUpSubmit = viewModel::signUp,
            onLogout = viewModel::logout,
            onProfileSetupSubmit = viewModel::completeProfile,
            initialChatId = initialChatId,
        )
    }
}

@Composable
fun MainContent(
    uiState: AuthUiState,
    onLoginSubmit: (String, String) -> Unit,
    onSignUpSubmit: (String, String, String, String) -> Unit,
    modifier: Modifier = Modifier,
    onLogout: () -> Unit = {},
    onProfileSetupSubmit: (String, String) -> Unit = { _, _ -> },
    initialChatId: String = "",
) {
    val fillModifier = modifier.fillMaxSize()
    EXChatTheme {
        when (uiState) {
            is AuthUiState.Success -> {
                var showHome by rememberSaveable(uiState.user.uid, uiState.isFreshLogin) {
                    mutableStateOf(value = !uiState.isFreshLogin)
                }

                LaunchedEffect(uiState.user.uid, uiState.isFreshLogin) {
                    if (uiState.isFreshLogin && !showHome) {
                        delay(2000L)
                        showHome = true
                    }
                }

                AnimatedContent(
                    targetState = showHome,
                    transitionSpec = {
                        (slideInVertically(
                            animationSpec = tween(durationMillis = 800),
                            initialOffsetY = { fullHeight -> fullHeight },
                        ) + fadeIn(animationSpec = tween(durationMillis = 800)))
                            .togetherWith(
                                slideOutVertically(
                                    animationSpec = tween(durationMillis = 800),
                                    targetOffsetY = { fullHeight -> -fullHeight },
                                ) + fadeOut(animationSpec = tween(durationMillis = 800)),
                            )
                    },
                    label = "LoginToHomeTransition",
                    modifier = fillModifier,
                ) { isHomeVisible ->
                    if (isHomeVisible) {
                        HomePage(
                            modifier = fillModifier,
                            userId = uiState.user.uid,
                            displayName = uiState.displayName,
                            userEmail = uiState.user.email,
                            initialChatId = initialChatId,
                            onLogout = onLogout,
                        )
                    } else {
                        LoginSuccessMessage(
                            email = uiState.user.email ?: "",
                            modifier = fillModifier,
                        )
                    }
                }
            }
            is AuthUiState.ProfileSetup -> {
                ProfileSetupPage(
                    email = uiState.user.email,
                    isSaving = uiState.isSaving,
                    errorMessage = uiState.errorMessage,
                    onSubmit = onProfileSetupSubmit,
                    modifier = fillModifier,
                )
            }
            else -> {
                val isLoading = uiState is AuthUiState.Loading
                val errorMessage = (uiState as? AuthUiState.Error)?.message

                AuthPage(
                    modifier = fillModifier,
                    isLoading = isLoading,
                    errorMessage = errorMessage,
                    onLoginSubmit = onLoginSubmit,
                    onSignUpSubmit = onSignUpSubmit,
                )
            }
        }
    }
}

@Composable
private fun LoginSuccessMessage(
    email: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        LoginBackground(modifier = Modifier.fillMaxSize())

        Card(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
            Column(
                modifier = Modifier
                    .padding(32.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(64.dp),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.logged_in_successfully),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                if (email.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun Preview() {
    EXChatTheme {
        Main()
    }
}

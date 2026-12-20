package com.rpdevelopment.exchat.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFB6C7FF),
    onPrimary = Color(0xFF17316B),
    primaryContainer = Color(0xFF294786),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFC0C8D9),
    onSecondary = Color(0xFF293246),
    secondaryContainer = Color(0xFF404B61),
    onSecondaryContainer = Color(0xFFE0E7F3),
    tertiary = Color(0xFFA3D0C9),
    onTertiary = Color(0xFF173A35),
    tertiaryContainer = Color(0xFF28514B),
    onTertiaryContainer = Color(0xFFD9EBE7),
    background = Color(0xFF11141B),
    onBackground = Color(0xFFE3E5ED),
    surface = Color(0xFF151922),
    onSurface = Color(0xFFE3E5ED),
    surfaceVariant = Color(0xFF3B414D),
    onSurfaceVariant = Color(0xFFC3C8D2),
    outline = Color(0xFF89909D),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColorScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = BrandBlueContainer,
    onPrimaryContainer = BrandBlueOnContainer,
    secondary = SlateBlue,
    onSecondary = Color.White,
    secondaryContainer = SlateBlueContainer,
    onSecondaryContainer = SlateBlueOnContainer,
    tertiary = MutedTeal,
    onTertiary = Color.White,
    tertiaryContainer = MutedTealContainer,
    onTertiaryContainer = MutedTealOnContainer,
    background = Color(0xFFF4F6FA),
    onBackground = Color(0xFF191C22),
    surface = Color(0xFFFCFCFF),
    onSurface = Color(0xFF191C22),
    surfaceVariant = Color(0xFFE9EDF5),
    onSurfaceVariant = Color(0xFF454B57),
    outline = Color(0xFF747B88),
    outlineVariant = Color(0xFFC5CAD4),
    error = Color(0xFFBA1A1A),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

@Composable
fun EXChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
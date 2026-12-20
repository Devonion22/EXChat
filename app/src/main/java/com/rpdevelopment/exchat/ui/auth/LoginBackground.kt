package com.rpdevelopment.exchat.ui.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.rpdevelopment.exchat.ui.theme.EXChatTheme

@Composable
fun LoginBackground(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                colors = listOf(colors.background, colors.surface),
            ),
        ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val primaryRadius = size.minDimension * 0.75f
            val secondaryRadius = size.minDimension * 0.8f
            val tertiaryRadius = size.minDimension * 0.5f

            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to colors.primary.copy(alpha = 0.16f),
                        0.55f to colors.primary.copy(alpha = 0.06f),
                        1f to Color.Transparent,
                    ),
                    center = Offset(size.width, 0f),
                    radius = primaryRadius,
                ),
                radius = primaryRadius,
                center = Offset(size.width, 0f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to colors.secondary.copy(alpha = 0.12f),
                        0.6f to colors.secondary.copy(alpha = 0.04f),
                        1f to Color.Transparent,
                    ),
                    center = Offset(0f, size.height),
                    radius = secondaryRadius,
                ),
                radius = secondaryRadius,
                center = Offset(0f, size.height),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to colors.tertiary.copy(alpha = 0.09f),
                        1f to Color.Transparent,
                    ),
                    center = Offset(size.width, size.height * 0.55f),
                    radius = tertiaryRadius,
                ),
                radius = tertiaryRadius,
                center = Offset(size.width, size.height * 0.55f),
            )
        }
    }
}

@Preview(name = "App background")
@Composable
private fun PreviewLoginBackGround() {
    EXChatTheme {
        LoginBackground(modifier = Modifier.fillMaxSize())
    }
}

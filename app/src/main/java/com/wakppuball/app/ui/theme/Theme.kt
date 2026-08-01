package com.wakppuball.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFCA58),
    onPrimary = Color(0xFF211A08),
    secondary = Color(0xFF9CCBFF),
    background = Color(0xFF090B14),
    surface = Color(0xFF151823),
    onBackground = Color(0xFFF7F2E8),
    onSurface = Color(0xFFF7F2E8),
)

@Composable
fun WakppuBallTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content,
    )
}


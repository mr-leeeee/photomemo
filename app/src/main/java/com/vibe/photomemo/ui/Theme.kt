package com.vibe.photomemo.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun PhotoMemoTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF9FCBFF))
    } else {
        lightColorScheme(primary = Color(0xFF1F6FB2))
    }
    MaterialTheme(colorScheme = colors, content = content)
}

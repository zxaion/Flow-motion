package com.zxaion.flowmotion.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val FlowColors = darkColorScheme(
    primary = Color(0xFF9B8CFF),
    secondary = Color(0xFF69C8D2),
    background = Color(0xFF101116),
    surface = Color(0xFF1A1C24)
)

@Composable
fun FlowMotionTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = FlowColors, content = content)
}

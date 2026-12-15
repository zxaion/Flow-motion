package com.zxaion.flowmotion.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val FlowColors = darkColorScheme(
    primary = Color(0xFF9865E8),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFFB995F5),
    onSecondary = Color(0xFF1A1028),
    tertiary = Color(0xFF8E6BB8),
    background = Color(0xFF100B19),
    onBackground = Color(0xFFF2EAFB),
    surface = Color(0xFF1B1328),
    onSurface = Color(0xFFF2EAFB),
    surfaceVariant = Color(0xFF291C3D),
    onSurfaceVariant = Color(0xFFAA9BBE)
)

@Composable
fun FlowMotionTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = FlowColors, content = content)
}

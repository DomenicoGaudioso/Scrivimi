package io.github.domenicogaudioso.mychat

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MyChatColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF07161E),
    background = Color(0xFF07161E),
    onBackground = Color(0xFFF0FDFA),
    surface = Color(0xFF102832),
    onSurface = Color(0xFFF0FDFA),
)

@Composable
fun MyChatTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MyChatColors, content = content)
}

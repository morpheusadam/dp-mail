package uk.co.drainageplumbing.mail.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object DP {
    val Navy = Color(0xFF1E2233)
    val NavyLight = Color(0xFF2A2F45)
    val Blue = Color(0xFF2F7BF5)
    val SwipeBlue = Color(0xFF2F6FEB)
    val SwipeGreen = Color(0xFF6FBF44)
    val Orange = Color(0xFFF2994A)
    val Checkatrade = Color(0xFFE8590C)
    val Important = Color(0xFFD93F4C)
    val Star = Color(0xFFF5A623)
    val Grey = Color(0xFF8A8F9C)
    val Divider = Color(0xFFE9EAEE)
    val Avatars = listOf(
        Color(0xFF4A90E2), Color(0xFFEF6B7B), Color(0xFF9AC53A), Color(0xFF3BA0B5),
        Color(0xFFF2994A), Color(0xFFA0613A), Color(0xFF8E6FD8), Color(0xFF2DB7A3),
    )
    fun avatarColor(key: String): Color = Avatars[(key.lowercase().hashCode() and 0x7fffffff) % Avatars.size]
}

@Composable
fun DPTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(
        primary = DP.Blue, onPrimary = Color.White,
        background = Color(0xFF15171F), surface = Color(0xFF15171F),
        onBackground = Color(0xFFE6E7EB), onSurface = Color(0xFFE6E7EB),
        surfaceVariant = Color(0xFF232634), onSurfaceVariant = Color(0xFF9EA3B0),
        outlineVariant = Color(0xFF2C2F3C),
    ) else lightColorScheme(
        primary = DP.Blue, onPrimary = Color.White,
        background = Color.White, surface = Color.White,
        onBackground = Color(0xFF1B1D24), onSurface = Color(0xFF1B1D24),
        surfaceVariant = Color(0xFFF2F3F6), onSurfaceVariant = Color(0xFF6B7080),
        outlineVariant = DP.Divider,
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

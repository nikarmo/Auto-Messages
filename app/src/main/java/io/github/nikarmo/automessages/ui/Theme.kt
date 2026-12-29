package io.github.nikarmo.automessages.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// The look of AutoTPMS.

/** Page in dark mode, after the One UI media widget: navy light from the top centre sinking into black. */
private object NightPage : ShaderBrush() {
    override fun createShader(size: Size): Shader = RadialGradientShader(
        center = Offset(size.width / 2, 0f),
        radius = (size.height * 0.62f).coerceAtLeast(1f),
        colors = listOf(Color(0xFF101A2C), Color(0xFF0A111D), Color.Black),
        colorStops = listOf(0f, 0.5f, 1f),
    )
}

private val dark: Boolean @Composable get() = MaterialTheme.colorScheme.background == Color.Black

@Composable
fun Modifier.nightPage(): Modifier = if (dark) background(NightPage) else this

/** Fill of buttons and pills: a veil over whatever is behind, instead of a grey of its own. */
val softFill: Color @Composable get() = if (dark) Color(0x1C9DB8E8) else Color(0x12203A66)

val okColor: Color @Composable get() = if (dark) Color(0xFF7ADBA7) else Color(0xFF146C43)
val warningColor: Color @Composable get() = if (dark) Color(0xFFF6B76B) else Color(0xFF9A4F0A)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF8AB4F8), onPrimary = Color(0xFF0B111C),
        background = Color.Black, onBackground = Color(0xFFF1F3F8),
        surface = Color.Black, onSurface = Color(0xFFF1F3F8), onSurfaceVariant = Color(0xFF9AA3B3),
        surfaceContainerHighest = Color(0xFF1C2638), outline = Color(0xFF5D6573), outlineVariant = Color(0xFF262B35),
    ) else lightColorScheme(
        primary = Color(0xFF1A66D0), onPrimary = Color.White,
        background = Color(0xFFF1F2F6), onBackground = Color(0xFF14171D),
        surface = Color(0xFFF1F2F6), onSurface = Color(0xFF14171D), onSurfaceVariant = Color(0xFF5D6573),
        surfaceContainerHighest = Color(0xFFE1E4EB), outline = Color(0xFF8A93A3), outlineVariant = Color(0xFFE4E7EE),
    )
    val d = Typography()
    MaterialTheme(
        colorScheme = scheme,
        typography = d.copy(
            headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 1.2.em, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
            titleMedium = d.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        ),
        content = content,
    )
}

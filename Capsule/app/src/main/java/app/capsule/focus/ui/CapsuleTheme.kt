package app.capsule.focus.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Ink = Color(0xFF101219)
val Panel = Color(0xFF191D27)
val Raised = Color(0xFF242A38)
val Peach = Color(0xFFFFA58D)
val Lime = Color(0xFFD7F890)
val Paper = Color(0xFFF6F0E7)
val Muted = Color(0xFFB9BDCD)
val Stroke = Color(0xFF434B61)

private val colors = darkColorScheme(
    primary = Peach, onPrimary = Color(0xFF2A130D), secondary = Lime, onSecondary = Ink,
    background = Ink, onBackground = Paper, surface = Panel, onSurface = Paper,
    surfaceVariant = Raised, onSurfaceVariant = Muted, outline = Stroke,
)

private val typography = Typography(
    displayLarge = TextStyle(fontSize = 57.sp, fontWeight = FontWeight.Black, lineHeight = 61.sp),
    headlineLarge = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Black, lineHeight = 39.sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun CapsuleTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}

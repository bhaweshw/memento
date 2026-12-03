package app.capsule.focus.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Capsule//Arena design tokens (mirrors tokens/tokens.json)
val ArenaBg = Color(0xFF0A0A0B)
val ArenaSurface = Color(0xFF121214)
val ArenaSurface2 = Color(0xFF1B1B1F)
val ArenaLine = Color(0xFF2A2A2E)
val ArenaLineStrong = Color(0xFF6E6E76)
val ArenaText = Color(0xFFF5F5F0)
val ArenaMuted = Color(0xFFA8A8AE)
val ArenaAttack = Color(0xFFFF3B28)
val ArenaVolt = Color(0xFFD7FF1F)
val ArenaWarn = Color(0xFFFFB020)
val ArenaInk = ArenaBg
val ArenaHatchDark = Color(0xFF1A1A1D)
val ArenaHatchLight = Color(0xFF26262A)

// Spacing scale (--ca-space-1 .. --ca-space-9)
val Space1 = 4.dp
val Space2 = 8.dp
val Space3 = 12.dp
val Space4 = 16.dp
val Space5 = 24.dp
val Space6 = 32.dp
val Space7 = 40.dp

private val ArenaColors = darkColorScheme(
    primary = ArenaAttack,
    onPrimary = ArenaInk,
    secondary = ArenaVolt,
    onSecondary = ArenaInk,
    tertiary = ArenaWarn,
    onTertiary = ArenaInk,
    background = ArenaBg,
    onBackground = ArenaText,
    surface = ArenaSurface,
    onSurface = ArenaText,
    surfaceVariant = ArenaSurface2,
    onSurfaceVariant = ArenaMuted,
    outline = ArenaLineStrong,
    outlineVariant = ArenaLine,
    error = ArenaAttack,
    onError = ArenaInk,
)

private val ArenaShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp),
)

val ArenaDisplayStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Black,
    fontStyle = FontStyle.Italic,
    letterSpacing = (-0.5).sp,
    fontFeatureSettings = "tnum",
)

private val ArenaTypography = Typography(
    displayLarge = ArenaDisplayStyle.copy(fontSize = 56.sp, lineHeight = 52.sp),
    headlineLarge = ArenaDisplayStyle.copy(fontSize = 38.sp, lineHeight = 36.sp),
    headlineMedium = ArenaDisplayStyle.copy(fontSize = 30.sp, lineHeight = 30.sp),
    headlineSmall = ArenaDisplayStyle.copy(fontSize = 24.sp, lineHeight = 25.sp),
    titleLarge = ArenaDisplayStyle.copy(fontSize = 22.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        color = ArenaText,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = ArenaText,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = ArenaMuted,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.6.sp,
    ),
)

@Composable
fun CapsuleTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ArenaColors,
        shapes = ArenaShapes,
        typography = ArenaTypography,
        content = content,
    )
}

package io.github.jonassjoh.kronaby.android.ui.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jonassjoh.kronaby.android.R

internal object CompanionStyle {
    val pageInset = 24.dp
    val sectionGap = 28.dp
    val rowHeight = 52.dp
}

private val BodyFont = FontFamily(Font(R.font.hanken_grotesk))
private val DisplayFont = FontFamily(Font(R.font.newsreader))

private val CompanionColors = lightColorScheme(
    primary = Color(0xFF1C1B1A),
    onPrimary = Color(0xFFFAF8F5),
    background = Color(0xFFFAF8F5),
    surface = Color(0xFFFAF8F5),
    onBackground = Color(0xFF1C1B1A),
    onSurface = Color(0xFF1C1B1A),
    onSurfaceVariant = Color(0xFF7A746B),
    surfaceContainerLow = Color(0xFFF5F3ED),
    surfaceContainer = Color(0xFFF0EEE8),
    surfaceContainerHigh = Color(0xFFEAE8E2),
    outline = Color(0xFF8A847B),
    outlineVariant = Color(0xFFE8E5DD),
    secondary = Color(0xFF675F37),
)

private val CompanionTypography = Typography(
    displayLarge = TextStyle(fontFamily = DisplayFont, fontSize = 52.sp, lineHeight = 58.sp),
    displaySmall = TextStyle(fontFamily = DisplayFont, fontSize = 32.sp, lineHeight = 38.sp),
    headlineLarge = TextStyle(fontFamily = DisplayFont, fontSize = 30.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = DisplayFont, fontSize = 28.sp, lineHeight = 34.sp),
    // Dialog titles use headlineSmall; keep them in the body font like the rest of the UI.
    headlineSmall = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleLarge = TextStyle(fontFamily = BodyFont, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = BodyFont, fontSize = 15.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = BodyFont, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = BodyFont, fontSize = 15.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = BodyFont, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = BodyFont, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = BodyFont, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(
        fontFamily = BodyFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 1.7.sp,
    ),
    labelSmall = TextStyle(fontFamily = BodyFont, fontSize = 11.sp, lineHeight = 16.sp),
)

@Composable
internal fun CompanionTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CompanionColors, typography = CompanionTypography, content = content)
}

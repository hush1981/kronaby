package io.github.jonassjoh.kronaby.android.ui.designsystem

import android.content.Context
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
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

/** The original light paper look of upstream Kronaby Unofficial. */
private val OriginalColors = lightColorScheme(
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

/**
 * Dark counterpart of the original palette, close to what Android's automatic dark theme makes of it (lightness
 * inverted, warm hue kept). Upstream has no dark mode; phones with "dark theme for more apps" darkened it this way.
 */
private val OriginalDarkColors = darkColorScheme(
    primary = Color(0xFFEDEAE4),
    onPrimary = Color(0xFF24211D),
    background = Color(0xFF24211D),
    surface = Color(0xFF24211D),
    onBackground = Color(0xFFEDEAE4),
    onSurface = Color(0xFFEDEAE4),
    onSurfaceVariant = Color(0xFFA9A297),
    surfaceContainerLow = Color(0xFF2A2722),
    surfaceContainer = Color(0xFF302C27),
    surfaceContainerHigh = Color(0xFF36322C),
    outline = Color(0xFF8F887E),
    outlineVariant = Color(0xFF3E3A33),
    secondary = Color(0xFFCFC59A),
)

/** Flat two-tone scheme: [ground] behind everything, [ink] for all text, icons and lines. No grey text. */
private fun monochrome(ground: Color, ink: Color, divider: Color, raised: Color) = (
    if (ground == Color.Black) darkColorScheme() else lightColorScheme()
    ).copy(
    primary = ink,
    onPrimary = ground,
    primaryContainer = ground,
    onPrimaryContainer = ink,
    secondary = ink,
    onSecondary = ground,
    secondaryContainer = raised,
    onSecondaryContainer = ink,
    tertiary = ink,
    onTertiary = ground,
    background = ground,
    onBackground = ink,
    surface = ground,
    onSurface = ink,
    surfaceVariant = ground,
    onSurfaceVariant = ink,
    surfaceTint = ground,
    inverseSurface = ink,
    inverseOnSurface = ground,
    surfaceBright = ground,
    surfaceDim = ground,
    surfaceContainerLowest = ground,
    surfaceContainerLow = ground,
    surfaceContainer = ground,
    surfaceContainerHigh = ground,
    surfaceContainerHighest = raised,
    outline = ink,
    outlineVariant = divider,
    scrim = Color.Black,
)

/** AMOLED: pure black regardless of the system light/dark mode, white text and icons. */
private val AmoledColors = monochrome(Color.Black, Color.White, Color(0xFF3A3A3A), Color(0xFF1A1A1A))

/** Pure white with black text and icons. */
private val WhiteColors = monochrome(Color.White, Color.Black, Color(0xFFD0D0D0), Color(0xFFEDEDED))

internal enum class AppDesign(val key: String, val dark: Boolean, val colors: ColorScheme) {
    // Follows the system light/dark setting.
    ORIGINAL("original", false, OriginalColors),
    AMOLED("amoled", true, AmoledColors),
    WHITE("white", false, WhiteColors),
    ;

    fun dark(systemDark: Boolean): Boolean = if (this == ORIGINAL) systemDark else dark

    fun colors(systemDark: Boolean): ColorScheme = if (this == ORIGINAL && systemDark) OriginalDarkColors else colors
}

/** The chosen design, persisted per install. Original is the default. */
internal object DesignPreference {
    private const val FILE = "appearance"
    private const val KEY = "design"
    private var loaded = false
    var current by mutableStateOf(AppDesign.ORIGINAL)
        private set

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val stored = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)
        current = AppDesign.entries.firstOrNull { it.key == stored } ?: AppDesign.ORIGINAL
    }

    fun set(context: Context, design: AppDesign) {
        current = design
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, design.key).apply()
    }
}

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
    val context = LocalContext.current
    DesignPreference.load(context)
    val design = DesignPreference.current
    val systemDark = isSystemInDarkTheme()
    val colors = design.colors(systemDark)
    val activity = context as? ComponentActivity
    SideEffect {
        if (activity != null) {
            val ground = colors.background.toArgb()
            activity.window.setBackgroundDrawable(ColorDrawable(ground))
            val bars = if (design.dark(systemDark)) {
                SystemBarStyle.dark(ground)
            } else {
                SystemBarStyle.light(ground, ground)
            }
            activity.enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        }
    }
    MaterialTheme(colorScheme = colors, typography = CompanionTypography, content = content)
}

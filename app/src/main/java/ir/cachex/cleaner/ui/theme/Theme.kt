package ir.cachex.cleaner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import ir.cachex.cleaner.data.model.ThemeMode

object CacheXColors {
    val ElectricBlue = Color(0xFF0099FF)
    val CyanGlow = Color(0xFF38BDF8)
    val DeepNavyBg = Color(0xFF050B16)
    val DeepNavySurface = Color(0xFF0C1629)
    val DeepNavyCard = Color(0xFF111F38)
    val DeepNavyBorder = Color(0xFF1E3256)

    val LightBg = Color(0xFFF3F7FC)
    val LightSurface = Color(0xFFFFFFFF)
    val LightCard = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFE7EFF9)

    val CacheDark = Color(0xFF38BDF8)
    val CacheLight = Color(0xFF0284C7)
    val DataDark = Color(0xFFA78BFA)
    val DataLight = Color(0xFF6D28D9)
    val SuccessDark = Color(0xFF34D399)
    val SuccessLight = Color(0xFF059669)
    val WarningDark = Color(0xFFFBBF24)
    val WarningLight = Color(0xFFD97706)
}

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF002438),
    primaryContainer = Color(0xFF0B3A5B),
    onPrimaryContainer = Color(0xFFC7EAFF),
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF001E3C),
    secondaryContainer = Color(0xFF162B4D),
    onSecondaryContainer = Color(0xFFD6E6FF),
    tertiary = Color(0xFFA78BFA),
    onTertiary = Color(0xFF211047),
    background = CacheXColors.DeepNavyBg,
    onBackground = Color(0xFFE6EEF9),
    surface = CacheXColors.DeepNavySurface,
    onSurface = Color(0xFFE6EEF9),
    surfaceVariant = CacheXColors.DeepNavyCard,
    onSurfaceVariant = Color(0xFF9FB2CE),
    outline = CacheXColors.DeepNavyBorder,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0077E6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8EEFF),
    onPrimaryContainer = Color(0xFF001E38),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2F1FC),
    onSecondaryContainer = Color(0xFF0A2E4B),
    tertiary = Color(0xFF6D28D9),
    onTertiary = Color(0xFFFFFFFF),
    background = CacheXColors.LightBg,
    onBackground = Color(0xFF0F172A),
    surface = CacheXColors.LightSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = CacheXColors.LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF)
)

private val CacheXTypography = Typography(
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 16.sp
    )
)

@Composable
fun CacheXTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme

    // Enforce full RTL Persian layout regardless of device system locale.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = CacheXTypography,
            content = content
        )
    }
}

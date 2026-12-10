package com.focusguard.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val CanvasBg: Color
    @Composable get() = MaterialTheme.colorScheme.background
val PanelBg: Color
    @Composable get() = MaterialTheme.colorScheme.surface
val ElevatedBg: Color
    @Composable get() = MaterialTheme.colorScheme.surfaceVariant
val HairlineBorder: Color
    @Composable get() = MaterialTheme.colorScheme.outlineVariant
val AccentCyan: Color
    @Composable get() = MaterialTheme.colorScheme.primary
val AccentEmerald: Color
    @Composable get() = MaterialTheme.colorScheme.secondary
val AccentAmber: Color
    @Composable get() = MaterialTheme.colorScheme.tertiary
val TextPrimary: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface
val TextMuted: Color
    @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

private val FocusGuardDarkScheme = darkColorScheme(
    primary = Color(0xFF62BCEB),
    onPrimary = Color(0xFF082433),
    primaryContainer = Color(0xFF173F54),
    onPrimaryContainer = Color(0xFFD8F2FF),
    secondary = Color(0xFF79C6A5),
    onSecondary = Color(0xFF0B2D24),
    secondaryContainer = Color(0xFF17493B),
    onSecondaryContainer = Color(0xFFCCF3E1),
    tertiary = Color(0xFFFFC66D),
    onTertiary = Color(0xFF3B2600),
    tertiaryContainer = Color(0xFF5C410E),
    onTertiaryContainer = Color(0xFFFFE8BC),
    background = Color(0xFF0B1118),
    onBackground = Color(0xFFE9EFF5),
    surface = Color(0xFF111B25),
    onSurface = Color(0xFFE9EFF5),
    surfaceVariant = Color(0xFF192633),
    onSurfaceVariant = Color(0xFFB3C0CC),
    outline = Color(0xFF536575),
    outlineVariant = Color(0xFF2C3B49),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF5C2621),
    onErrorContainer = Color(0xFFFFE1DE)
)

private val FocusGuardLightScheme = lightColorScheme(
    primary = Color(0xFF176A82),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EEF5),
    onPrimaryContainer = Color(0xFF123B49),
    secondary = Color(0xFF286A52),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9EFE5),
    onSecondaryContainer = Color(0xFF173D30),
    tertiary = Color(0xFF805900),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF4E8C9),
    onTertiaryContainer = Color(0xFF4A3505),
    background = Color(0xFFF5F7F9),
    onBackground = Color(0xFF1B2630),
    surface = Color.White,
    onSurface = Color(0xFF1B2630),
    surfaceVariant = Color(0xFFEDF1F4),
    onSurfaceVariant = Color(0xFF52616E),
    outline = Color(0xFF788692),
    outlineVariant = Color(0xFFD4DCE2),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

private val FocusGuardTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun FocusGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FocusGuardDarkScheme else FocusGuardLightScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = FocusGuardTypography,
        content = content
    )
}
